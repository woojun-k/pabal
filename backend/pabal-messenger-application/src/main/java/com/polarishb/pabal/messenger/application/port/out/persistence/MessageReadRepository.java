package com.polarishb.pabal.messenger.application.port.out.persistence;

import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.domain.model.vo.SearchKeyword;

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
    /**
     * 본문에 검색어가 있는 메시지를 최신순으로 찾는다. 대소문자는 구분하지 않고, 삭제된 메시지와 멘션 표기 안의 글자는 뺀다.
     *
     * @param before 이 메시지보다 오래된 것만 찾는다. {@code null}이면 최신 메시지부터 찾는다.
     */
    List<MessageState> searchLatest(
            UUID tenantId,
            Collection<UUID> chatRoomIds,
            SearchKeyword keyword,
            MessageState before,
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
