package com.polarishb.pabal.messenger.contract.persistence.chatroom;

import com.polarishb.pabal.messenger.domain.model.ChatRoom;

import java.util.Objects;

public record PersistedChatRoom(
    ChatRoom chatRoom,
    ChatRoomState state
) {
    public PersistedChatRoom {
        Objects.requireNonNull(chatRoom);
        Objects.requireNonNull(state);
        if (!Objects.equals(chatRoom.getTenantId(), state.tenantId())) {
            throw new IllegalArgumentException("chatRoom tenantId must match persisted state tenantId");
        }
    }

    /**
     * state는 조회 당시 version을 담은 optimistic lock 기준점이므로 전이 후에도 바꾸지 않는다.
     */
    public PersistedChatRoom withChatRoom(ChatRoom next) {
        Objects.requireNonNull(next);
        if (!Objects.equals(next.getId(), state.id())) {
            throw new IllegalArgumentException("chatRoom id must match persisted state id");
        }
        if (!Objects.equals(next.getTenantId(), state.tenantId())) {
            throw new IllegalArgumentException("chatRoom tenantId must match persisted state tenantId");
        }
        return new PersistedChatRoom(next, state);
    }
}
