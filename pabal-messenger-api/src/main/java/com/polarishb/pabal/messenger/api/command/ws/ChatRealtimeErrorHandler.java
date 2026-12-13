package com.polarishb.pabal.messenger.api.command.ws;

import com.polarishb.pabal.common.exception.GlobalException;
import com.polarishb.pabal.common.exception.code.CommonErrorCode;
import com.polarishb.pabal.common.exception.code.ErrorCode;
import com.polarishb.pabal.messenger.api.command.ws.response.CommandErrorWsResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.messaging.converter.MessageConversionException;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.support.MethodArgumentNotValidException;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ControllerAdvice;

import java.time.Instant;

/**
 * 실패한 STOMP 명령의 이유를 명령을 보낸 session에만 알린다. 오류 코드는 HTTP API와 같다.
 */
@Slf4j
@ControllerAdvice(assignableTypes = ChatRealtimeCommandController.class)
public class ChatRealtimeErrorHandler {

    private static final String ERROR_DESTINATION = "/queue/chat.errors";
    private static final String REQUEST_ID_HEADER = "X-Request-ID";

    @MessageExceptionHandler
    @SendToUser(destinations = ERROR_DESTINATION, broadcast = false)
    public CommandErrorWsResponse handleGlobalException(GlobalException ex, SimpMessageHeaderAccessor headers) {
        return reject(ex, headers, ex.getErrorCode());
    }

    @MessageExceptionHandler({MethodArgumentNotValidException.class, MessageConversionException.class})
    @SendToUser(destinations = ERROR_DESTINATION, broadcast = false)
    public CommandErrorWsResponse handleInvalidInput(Exception ex, SimpMessageHeaderAccessor headers) {
        return reject(ex, headers, CommonErrorCode.INVALID_INPUT);
    }

    @MessageExceptionHandler
    @SendToUser(destinations = ERROR_DESTINATION, broadcast = false)
    public CommandErrorWsResponse handleAccessDenied(AccessDeniedException ex, SimpMessageHeaderAccessor headers) {
        return reject(ex, headers, CommonErrorCode.FORBIDDEN);
    }

    @MessageExceptionHandler({ConcurrencyFailureException.class, DataIntegrityViolationException.class})
    @SendToUser(destinations = ERROR_DESTINATION, broadcast = false)
    public CommandErrorWsResponse handleConflict(Exception ex, SimpMessageHeaderAccessor headers) {
        log.warn("STOMP command conflict: destination={}, exceptionType={}",
                headers.getDestination(), ex.getClass().getName());
        return response(headers, "HTTP409", "Conflict");
    }

    @MessageExceptionHandler
    @SendToUser(destinations = ERROR_DESTINATION, broadcast = false)
    public CommandErrorWsResponse handleException(Exception ex, SimpMessageHeaderAccessor headers) {
        log.error("STOMP command failed: destination={}", headers.getDestination(), ex);
        return response(headers, "CMN500001", CommonErrorCode.INTERNAL_SERVER_ERROR.getMessage());
    }

    private CommandErrorWsResponse reject(Exception ex, SimpMessageHeaderAccessor headers, ErrorCode errorCode) {
        log.warn("STOMP command rejected: destination={}, code={}, exceptionType={}, message={}",
                headers.getDestination(), errorCode.getCode(), ex.getClass().getName(), ex.getMessage());
        return response(headers, errorCode.getCode(), errorCode.getMessage());
    }

    private CommandErrorWsResponse response(SimpMessageHeaderAccessor headers, String code, String message) {
        return new CommandErrorWsResponse(
                headers.getFirstNativeHeader(REQUEST_ID_HEADER),
                headers.getDestination(),
                code,
                message,
                Instant.now()
        );
    }
}
