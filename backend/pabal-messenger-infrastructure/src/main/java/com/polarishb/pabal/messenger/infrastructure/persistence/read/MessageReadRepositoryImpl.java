package com.polarishb.pabal.messenger.infrastructure.persistence.read;

import com.polarishb.pabal.messenger.domain.model.vo.ImageToken;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.domain.model.type.MessageStatus;
import com.polarishb.pabal.messenger.domain.model.vo.SearchKeyword;
import com.polarishb.pabal.messenger.domain.policy.MentionToken;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageReadRepository;
import com.polarishb.pabal.messenger.infrastructure.persistence.jpa.entity.MessageEntity;
import com.polarishb.pabal.messenger.infrastructure.persistence.jpa.read.MessageReadJpaRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
public class MessageReadRepositoryImpl implements MessageReadRepository {

    private final MessageReadJpaRepository jpaRepository;
    private final EntityManager entityManager;

    @Override
    public Optional<MessageState> findByTenantIdAndId(UUID tenantId, UUID id) {
        return jpaRepository.findByTenantIdAndId(tenantId, id)
                .map(MessageEntity::toState);
    }

    @Override
    public Optional<MessageState> findByTenantIdAndChatRoomIdAndId(UUID tenantId, UUID chatRoomId, UUID id) {
        return jpaRepository.findByTenantIdAndChatRoomIdAndId(tenantId, chatRoomId, id)
                .map(MessageEntity::toState);
    }

    @Override
    public Optional<MessageState> findByTenantIdAndChatRoomIdAndSenderIdAndClientMessageId(
            UUID tenantId,
            UUID chatRoomId,
            UUID senderId,
            UUID clientMessageId
    ) {
        return jpaRepository
                .findByTenantIdAndChatRoomIdAndSenderIdAndClientMessageId(
                    tenantId,
                    chatRoomId,
                    senderId,
                    clientMessageId
                )
                .map(MessageEntity::toState);
    }

    @Override
    public List<MessageState> findByTenantIdAndChatRoomIdBeforeSequence(
            UUID tenantId,
            UUID chatRoomId,
            Long cursor,
            int limit
    ) {
        PageRequest pageable = PageRequest.of(
                0,
                limit,
                Sort.by(Sort.Direction.DESC, "sequence")
        );

        List<MessageEntity> messages = cursor == null
                ? jpaRepository.findByTenantIdAndChatRoomIdOrderBySequenceDesc(tenantId, chatRoomId, pageable)
                : jpaRepository.findByTenantIdAndChatRoomIdAndSequenceLessThan(
                tenantId,
                chatRoomId,
                cursor,
                pageable
        );

        return messages.stream()
                .map(MessageEntity::toState)
                .toList();
    }

    /**
     * 방마다 {@code idx_message_room_created}로 최신 메시지부터 읽다가 필요한 만큼 찾으면 멈춘다.
     * 두 글자 검색어에서는 {@code pg_trgm} index가 이 방식보다 느려서 쓰지 않는다.
     */
    @Override
    public List<MessageState> searchLatest(
            UUID tenantId,
            Collection<UUID> chatRoomIds,
            SearchKeyword keyword,
            MessageState before,
            int limit
    ) {
        if (chatRoomIds.isEmpty()) {
            return List.of();
        }

        Query query = entityManager.createNativeQuery("""
                SELECT found.*
                FROM unnest(CAST(:chatRoomIds AS uuid[])) AS room(id)
                CROSS JOIN LATERAL (
                    SELECT m.*
                    FROM message m
                    WHERE m.tenant_id = :tenantId
                      AND m.chat_room_id = room.id
                      AND m.status <> :deletedStatus
                      AND m.content ILIKE :pattern
                      AND regexp_replace(m.content, :tokenRegex, :tokenMask, 'g') ILIKE :pattern
                      %s
                    ORDER BY m.created_at DESC, m.id DESC
                    LIMIT :limit
                ) found
                ORDER BY found.created_at DESC, found.id DESC
                LIMIT :limit
                """.formatted(before == null ? "" : "AND (m.created_at, m.id) < (:beforeCreatedAt, :beforeId)"),
                MessageEntity.class
        );
        query.setParameter("chatRoomIds", chatRoomIds.toArray(UUID[]::new));
        query.setParameter("tenantId", tenantId);
        query.setParameter("deletedStatus", MessageStatus.DELETED.name());
        query.setParameter("pattern", "%" + escapeLikePattern(keyword.value()) + "%");
        query.setParameter("tokenRegex", MentionToken.REGEX + "|" + ImageToken.REGEX);
        query.setParameter("tokenMask", String.valueOf(MentionToken.MASK));
        query.setParameter("limit", limit);
        if (before != null) {
            query.setParameter("beforeCreatedAt", before.createdAt());
            query.setParameter("beforeId", before.id());
        }

        @SuppressWarnings("unchecked")
        List<MessageEntity> messages = query.getResultList();
        return messages.stream()
                .map(MessageEntity::toState)
                .toList();
    }

    private static String escapeLikePattern(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    @Override
    public List<MessageState> findAllByTenantIdAndIds(UUID tenantId, Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }

        return jpaRepository.findAllByTenantIdAndIdIn(tenantId, ids).stream()
                .map(MessageEntity::toState)
                .toList();
    }

    @Override
    public Map<UUID, Long> countUnreadByRooms(
            UUID tenantId,
            UUID userId,
            Map<UUID, Long> lastReadSequenceByRoomId
    ) {
        if (lastReadSequenceByRoomId == null || lastReadSequenceByRoomId.isEmpty()) {
            return Map.of();
        }

        String thresholdTable = buildThresholdTable(lastReadSequenceByRoomId);

        String sql = """
                SELECT
                    m.chat_room_id AS chat_room_id,
                    COUNT(*) AS unread_count
                FROM message m
                JOIN (
                    %s
                ) threshold_table
                    ON threshold_table.chat_room_id = m.chat_room_id
                WHERE m.tenant_id = :tenantId
                  AND m.sequence > threshold_table.last_read_sequence
                  AND m.sender_id <> :userId
                  AND m.status <> :deletedStatus
                GROUP BY m.chat_room_id
                """.formatted(thresholdTable);

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("tenantId", tenantId);
        query.setParameter("userId", userId);
        query.setParameter("deletedStatus", MessageStatus.DELETED.name());

        bindThresholds(query, lastReadSequenceByRoomId);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();

        return rows.stream()
                .collect(Collectors.toMap(
                        row -> (UUID) row[0],
                        row -> ((Number) row[1]).longValue()
                ));
    }

    @Override
    public Set<UUID> findRoomIdsWithUnreadMention(
            UUID tenantId,
            UUID userId,
            Map<UUID, Long> lastReadSequenceByRoomId
    ) {
        if (lastReadSequenceByRoomId.isEmpty()) {
            return Set.of();
        }

        Query query = entityManager.createNativeQuery("""
                SELECT DISTINCT m.chat_room_id
                FROM message m
                JOIN (
                    %s
                ) threshold_table
                    ON threshold_table.chat_room_id = m.chat_room_id
                WHERE m.tenant_id = :tenantId
                  AND m.sequence > threshold_table.last_read_sequence
                  AND m.sender_id <> :userId
                  AND m.status <> :deletedStatus
                  AND position(:mentionToken in m.content) > 0
                """.formatted(buildThresholdTable(lastReadSequenceByRoomId)));
        query.setParameter("tenantId", tenantId);
        query.setParameter("userId", userId);
        query.setParameter("deletedStatus", MessageStatus.DELETED.name());
        query.setParameter("mentionToken", MentionToken.of(userId));
        bindThresholds(query, lastReadSequenceByRoomId);

        @SuppressWarnings("unchecked")
        List<UUID> roomIds = query.getResultList();
        return Set.copyOf(roomIds);
    }

    private void bindThresholds(Query query, Map<UUID, Long> lastReadSequenceByRoomId) {
        int index = 0;
        for (Map.Entry<UUID, Long> entry : lastReadSequenceByRoomId.entrySet()) {
            query.setParameter("roomId" + index, entry.getKey());
            query.setParameter("lastReadSequence" + index, entry.getValue());
            index++;
        }
    }

    private String buildThresholdTable(Map<UUID, Long> lastReadSequenceByRoomId) {
        StringBuilder builder = new StringBuilder();

        int index = 0;
        for (UUID ignored : lastReadSequenceByRoomId.keySet()) {
            if (index > 0) {
                builder.append("\nUNION ALL\n");
            }

            builder.append("""
                    SELECT
                        CAST(:roomId%d AS uuid) AS chat_room_id,
                        CAST(:lastReadSequence%d AS bigint) AS last_read_sequence
                    """.formatted(index, index));

            index++;
        }

        return builder.toString();
    }

    @Override
    public long countUnreadInRoom(UUID tenantId, UUID chatRoomId, UUID userId, long lastReadSequence) {
        return jpaRepository.countUnreadInRoom(
                tenantId,
                chatRoomId,
                userId,
                MessageStatus.DELETED,
                lastReadSequence
        );
    }
}
