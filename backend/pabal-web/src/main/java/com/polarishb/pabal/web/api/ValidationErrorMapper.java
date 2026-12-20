package com.polarishb.pabal.web.api;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

final class ValidationErrorMapper {

    private static final String DEFAULT_FIELD = "request";
    private static final String DEFAULT_REASON = "Invalid value";

    private ValidationErrorMapper() {
    }

    static List<ApiErrorDetail> validationDetails(Exception e) {
        return switch (e) {
            case BindException bindException -> bindException.getAllErrors().stream()
                    .map(ValidationErrorMapper::toApiErrorDetail)
                    .toList();
            case ConstraintViolationException violationException -> violationException.getConstraintViolations().stream()
                    .map(ValidationErrorMapper::toApiErrorDetail)
                    .toList();
            case HandlerMethodValidationException validationException ->
                    handlerMethodValidationDetails(validationException);
            default -> List.of();
        };
    }

    private static List<ApiErrorDetail> handlerMethodValidationDetails(HandlerMethodValidationException e) {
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

    private static ApiErrorDetail toApiErrorDetail(ObjectError error) {
        String field = error instanceof FieldError fieldError ? fieldError.getField() : error.getObjectName();
        return toApiErrorDetail(field, error);
    }

    private static ApiErrorDetail toApiErrorDetail(String field, MessageSourceResolvable error) {
        return new ApiErrorDetail(field, defaultIfBlank(error.getDefaultMessage(), DEFAULT_REASON));
    }

    private static ApiErrorDetail toApiErrorDetail(ConstraintViolation<?> violation) {
        return new ApiErrorDetail(
                resolveConstraintViolationField(violation),
                defaultIfBlank(violation.getMessage(), DEFAULT_REASON)
        );
    }

    private static String resolveConstraintViolationField(ConstraintViolation<?> violation) {
        String path = defaultIfBlank(Objects.toString(violation.getPropertyPath(), null), DEFAULT_FIELD);
        int index = path.lastIndexOf('.');
        return index == path.length() - 1 ? path : path.substring(index + 1);
    }

    private static String defaultIfBlank(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
