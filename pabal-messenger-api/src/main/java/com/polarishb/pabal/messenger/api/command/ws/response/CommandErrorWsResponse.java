package com.polarishb.pabal.messenger.api.command.ws.response;

import java.time.Instant;

/**
 * @param requestId 실패한 SEND frame의 X-Request-ID header. 보내지 않았으면 {@code null}이다.
 */
public record CommandErrorWsResponse(
        String requestId,
        String destination,
        String code,
        String message,
        Instant occurredAt
) {
}
