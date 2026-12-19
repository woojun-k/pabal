package com.polarishb.pabal.messenger.application.query.input;

import com.polarishb.pabal.common.cqrs.Query;
import com.polarishb.pabal.messenger.domain.model.vo.SearchKeyword;

import java.util.UUID;

/**
 * @param chatRoomId 한 방에서만 찾을 때 지정한다. {@code null}이면 읽을 수 있는 모든 방에서 찾는다.
 * @param cursor 이전 page의 마지막 메시지. {@code null}이면 최신 메시지부터 찾는다.
 */
public record SearchMessagesQuery(
        UUID tenantId,
        UUID userId,
        UUID chatRoomId,
        SearchKeyword keyword,
        UUID cursor,
        int size
) implements Query {
}
