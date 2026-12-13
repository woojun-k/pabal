package com.polarishb.pabal.messenger.application.port.out.persistence;

import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface MessageReadRepository {
    Optional<MessageState> findByTenantIdAndId(UUID tenantId, UUID id);
    Optional<MessageState> findByTenantIdAndChatRoomIdAndId(UUID tenantId, UUID chatRoomId, UUID id);
    Optional<MessageState> findByTenantIdAndChatRoomIdAndSenderIdAndClientMessageId(
            UUID tenantId,
            UUID chatRoomId,
            UUID senderId,
            UUID clientMessageId
    );
    List<MessageState> findByTenantIdAndChatRoomIdBeforeSequence(
            UUID tenantId,
            UUID chatRoomId,
            Long cursor,
            int limit
    );
    List<MessageState> findAllByTenantIdAndIds(UUID tenantId, Collection<UUID> ids);
    Map<UUID, Long> countUnreadByRooms(
            UUID tenantId,
            UUID userId,
            Map<UUID, Long> lastReadSequenceByRoomId
    );
    /** 읽지 않은 메시지에서 사용자를 멘션한 방. 세는 범위는 {@link #countUnreadByRooms}와 같다. */
    Set<UUID> findRoomIdsWithUnreadMention(
            UUID tenantId,
            UUID userId,
            Map<UUID, Long> lastReadSequenceByRoomId
    );
    long countUnreadInRoom(
            UUID tenantId,
            UUID chatRoomId,
            UUID userId,
            long lastReadSequence
    );
}
