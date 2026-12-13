package com.polarishb.pabal.messenger.contract.persistence.message;

import com.polarishb.pabal.messenger.domain.model.Message;

import java.util.Objects;

public record PersistedMessage(
    Message message,
    MessageState state
) {
    public PersistedMessage {
        Objects.requireNonNull(message);
        Objects.requireNonNull(state);
        if (!Objects.equals(message.getTenantId(), state.tenantId())) {
            throw new IllegalArgumentException("message tenantId must match persisted state tenantId");
        }
    }

    /**
     * state는 조회 당시 version을 담은 optimistic lock 기준점이므로 전이 후에도 바꾸지 않는다.
     */
    public PersistedMessage withMessage(Message next) {
        Objects.requireNonNull(next);
        if (!Objects.equals(next.getId(), state.id())) {
            throw new IllegalArgumentException("message id must match persisted state id");
        }
        if (!Objects.equals(next.getTenantId(), state.tenantId())) {
            throw new IllegalArgumentException("message tenantId must match persisted state tenantId");
        }
        if (!Objects.equals(next.getChatRoomId(), state.chatRoomId())) {
            throw new IllegalArgumentException("message chatRoomId must match persisted state chatRoomId");
        }
        return new PersistedMessage(next, state);
    }
}
