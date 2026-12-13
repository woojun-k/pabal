package com.polarishb.pabal.web.api;

import com.polarishb.pabal.common.exception.GlobalException;
import com.polarishb.pabal.common.exception.code.CommonErrorCode;
import com.polarishb.pabal.common.exception.code.ErrorCode;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String DEFAULT_FIELD = "request";
    private static final String DEFAULT_REASON = "Invalid value";

    @ExceptionHandler(GlobalException.class)
    public ResponseEntity<ApiError> handleGlobalException(GlobalException e, HttpServletRequest request) {
        HttpStatusCode statusCode = HttpStatusCode.valueOf(e.getErrorCode().getHttpStatus());
        ApiError apiError = ApiError.of(
                statusCode,
                e.getErrorCode().getCode(),
                e.getErrorCode().getMessage(),
                request.getRequestURI(),
                currentTraceId()
        );
        logApiError(e, apiError, e.getPayload());

        return ResponseEntity.status(statusCode).body(apiError);
    }

    @ExceptionHandler({BindException.class, ConstraintViolationException.class})
    public ResponseEntity<ApiError> handleValidationException(Exception e, HttpServletRequest request) {
        return respond(e, HttpStatus.BAD_REQUEST, request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDeniedException(AccessDeniedException e, HttpServletRequest request) {
        return respond(e, HttpStatus.FORBIDDEN, request);
    }

    @ExceptionHandler({ObjectOptimisticLockingFailureException.class, DataIntegrityViolationException.class})
    public ResponseEntity<ApiError> handleConflictException(Exception e, HttpServletRequest request) {
        return respond(e, HttpStatus.CONFLICT, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleException(Exception e, HttpServletRequest request) {
        HttpExceptionResponse response = resolveHttpExceptionResponse(e);
        if (response == null || response.statusCode().value() == HttpStatus.INTERNAL_SERVER_ERROR.value()) {
            return respond(e, HttpStatus.INTERNAL_SERVER_ERROR, request);
        }

        return ResponseEntity
                .status(response.statusCode())
                .headers(response.headers())
                .body(toLoggedApiError(e, response.statusCode(), request.getRequestURI(), validationDetails(e)));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        return handleExceptionInternal(ex, null, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        return handleExceptionInternal(ex, null, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex,
            Object body,
            HttpHeaders headers,
            HttpStatusCode statusCode,
            WebRequest request
    ) {
        return new ResponseEntity<>(
                toLoggedApiError(ex, statusCode, requestPath(request), validationDetails(ex)),
                headers,
                statusCode
        );
    }

    private HttpExceptionResponse resolveHttpExceptionResponse(Exception e) {
        if (e instanceof ErrorResponse errorResponse) {
            return new HttpExceptionResponse(errorResponse.getStatusCode(), errorResponse.getHeaders());
        }

        ResponseStatus responseStatus = AnnotatedElementUtils.findMergedAnnotation(e.getClass(), ResponseStatus.class);
        return responseStatus == null
                ? null
                : new HttpExceptionResponse(responseStatus.code(), HttpHeaders.EMPTY);
    }

    private ResponseEntity<ApiError> respond(Exception e, HttpStatus status, HttpServletRequest request) {
        return ResponseEntity
                .status(status)
                .body(toLoggedApiError(e, status, request.getRequestURI(), validationDetails(e)));
    }

    private ApiError toLoggedApiError(
            Exception e,
            HttpStatusCode statusCode,
            String path,
            List<ApiErrorDetail> details
    ) {
        ErrorDescriptor descriptor = resolveErrorDescriptor(statusCode);
        ApiError apiError = ApiError.of(
                statusCode,
                descriptor.code(),
                descriptor.message(),
                path,
                currentTraceId(),
                details
        );
        logApiError(e, apiError, Map.of());
        return apiError;
    }

    private ErrorDescriptor resolveErrorDescriptor(HttpStatusCode statusCode) {
        return switch (statusCode.value()) {
            case 400 -> ErrorDescriptor.of(CommonErrorCode.INVALID_INPUT);
            case 401 -> ErrorDescriptor.of(CommonErrorCode.UNAUTHORIZED);
            case 403 -> ErrorDescriptor.of(CommonErrorCode.FORBIDDEN);
            case 404 -> ErrorDescriptor.of(CommonErrorCode.NOT_FOUND);
            case 500 -> new ErrorDescriptor("CMN500001", "내부 서버 오류가 발생했습니다");
            default -> new ErrorDescriptor("HTTP" + statusCode.value(), resolveReasonPhrase(statusCode));
        };
    }

    private void logApiError(Exception e, ApiError apiError, Map<String, Object> detail) {
        withTraceId(apiError.traceId(), () -> {
            if (apiError.status() >= HttpStatus.INTERNAL_SERVER_ERROR.value()) {
                log.error(
                        "API internal error: status={}, code={}, path={}, traceId={}, publicMessage={}, publicDetails={}, exceptionType={}, internalMessage={}, detail={}",
                        apiError.status(),
                        apiError.code(),
                        apiError.path(),
                        apiError.traceId(),
                        apiError.message(),
                        apiError.details(),
                        e.getClass().getName(),
                        e.getMessage(),
                        detail,
                        e
                );
                return;
            }

            log.warn(
                    "API public error response: status={}, code={}, path={}, traceId={}, publicMessage={}, publicDetails={}, exceptionType={}, internalMessage={}, detail={}",
                    apiError.status(),
                    apiError.code(),
                    apiError.path(),
                    apiError.traceId(),
                    apiError.message(),
                    apiError.details(),
                    e.getClass().getName(),
                    e.getMessage(),
                    detail
            );
            log.debug(
                    "API internal error detail: status={}, code={}, path={}, traceId={}",
                    apiError.status(),
                    apiError.code(),
                    apiError.path(),
                    apiError.traceId(),
                    e
            );
        });
    }

    private List<ApiErrorDetail> validationDetails(Exception e) {
        return switch (e) {
            case BindException bindException -> bindException.getAllErrors().stream()
                    .map(this::toApiErrorDetail)
                    .toList();
            case ConstraintViolationException violationException -> violationException.getConstraintViolations().stream()
                    .map(this::toApiErrorDetail)
                    .toList();
            case HandlerMethodValidationException validationException ->
                    handlerMethodValidationDetails(validationException);
            default -> List.of();
        };
    }

    private List<ApiErrorDetail> handlerMethodValidationDetails(HandlerMethodValidationException e) {
        List<ApiErrorDetail> details = new ArrayList<>();

        for (ParameterErrors errors : e.getBeanResults()) {
            errors.getFieldErrors().forEach(error -> details.add(toApiErrorDetail(error)));
            errors.getGlobalErrors().forEach(error -> details.add(toApiErrorDetail(error)));
        }

        for (ParameterValidationResult result : e.getValueResults()) {
            String field = defaultIfBlank(result.getMethodParameter().getParameterName(), DEFAULT_FIELD);
            result.getResolvableErrors().forEach(error -> details.add(toApiErrorDetail(field, error)));
        }

        e.getCrossParameterValidationResults()
                .forEach(error -> details.add(toApiErrorDetail(DEFAULT_FIELD, error)));

        return details;
    }

    private ApiErrorDetail toApiErrorDetail(ObjectError error) {
        String field = error instanceof FieldError fieldError ? fieldError.getField() : error.getObjectName();
        return toApiErrorDetail(field, error);
    }

    private ApiErrorDetail toApiErrorDetail(String field, MessageSourceResolvable error) {
        return new ApiErrorDetail(field, defaultIfBlank(error.getDefaultMessage(), DEFAULT_REASON));
    }

    private ApiErrorDetail toApiErrorDetail(ConstraintViolation<?> violation) {
        return new ApiErrorDetail(
                resolveConstraintViolationField(violation),
                defaultIfBlank(violation.getMessage(), DEFAULT_REASON)
        );
    }

    private String resolveConstraintViolationField(ConstraintViolation<?> violation) {
        String path = defaultIfBlank(Objects.toString(violation.getPropertyPath(), null), DEFAULT_FIELD);
        int index = path.lastIndexOf('.');
        return index == path.length() - 1 ? path : path.substring(index + 1);
    }

    private String defaultIfBlank(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value;
    }

    private void withTraceId(String traceId, Runnable logging) {
        String previousTraceId = MDC.get("traceId");
        if (traceId != null && !traceId.isBlank()) {
            MDC.put("traceId", traceId);
        }

        try {
            logging.run();
        } finally {
            if (previousTraceId == null) {
                MDC.remove("traceId");
                return;
            }
            MDC.put("traceId", previousTraceId);
        }
    }

    private String currentTraceId() {
        SpanContext spanContext = Span.current().getSpanContext();
        if (spanContext.isValid()) {
            return spanContext.getTraceId();
        }
        return MDC.get("traceId");
    }

    private String requestPath(WebRequest request) {
        if (request instanceof ServletWebRequest servletWebRequest) {
            return servletWebRequest.getRequest().getRequestURI();
        }
        return null;
    }

    private String resolveReasonPhrase(HttpStatusCode statusCode) {
        HttpStatus status = HttpStatus.resolve(statusCode.value());
        if (status == null) {
            return "HTTP " + statusCode.value();
        }

        return status.getReasonPhrase();
    }

    private record ErrorDescriptor(
            String code,
            String message
    ) {
        static ErrorDescriptor of(ErrorCode errorCode) {
            return new ErrorDescriptor(errorCode.getCode(), errorCode.getMessage());
        }
    }

    private record HttpExceptionResponse(
            HttpStatusCode statusCode,
            HttpHeaders headers
    ) {
    }
}
