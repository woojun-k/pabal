package com.polarishb.pabal.messenger.infrastructure.persistence;

import com.polarishb.pabal.messenger.application.port.out.persistence.MessageReactionReadRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageReactionRepository;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageReactionState;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.domain.model.vo.ReactionEmoji;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class MessageReactionRepositoryImpl implements MessageReactionRepository, MessageReactionReadRepository {

    private final JdbcClient jdbcClient;

    @Override
    public boolean add(MessageState message, UUID userId, ReactionEmoji emoji, Instant createdAt) {
        return jdbcClient.sql("""
                        INSERT INTO message_reaction (tenant_id, chat_room_id, message_id, user_id, emoji, created_at)
                        VALUES (:tenantId, :chatRoomId, :messageId, :userId, :emoji, :createdAt)
                        ON CONFLICT DO NOTHING
                        """)
                .param("tenantId", message.tenantId())
                .param("chatRoomId", message.chatRoomId())
                .param("messageId", message.id())
                .param("userId", userId)
                .param("emoji", emoji.value())
                .param("createdAt", createdAt.atOffset(ZoneOffset.UTC))
                .update() > 0;
    }

    @Override
    public boolean remove(MessageState message, UUID userId, ReactionEmoji emoji) {
        return jdbcClient.sql("""
                        DELETE FROM message_reaction
                         WHERE tenant_id = :tenantId
                           AND message_id = :messageId
                           AND user_id = :userId
                           AND emoji = :emoji
                        """)
                .param("tenantId", message.tenantId())
                .param("messageId", message.id())
                .param("userId", userId)
                .param("emoji", emoji.value())
                .update() > 0;
    }

    @Override
    public List<MessageReactionState> findAllByTenantIdAndMessageIds(UUID tenantId, Collection<UUID> messageIds) {
        if (messageIds.isEmpty()) {
            return List.of();
        }

        return jdbcClient.sql("""
                        SELECT message_id, user_id, emoji
                          FROM message_reaction
                         WHERE tenant_id = :tenantId
                           AND message_id = ANY(:messageIds)
                         ORDER BY created_at, user_id
                        """)
                .param("tenantId", tenantId)
                .param("messageIds", messageIds.toArray(UUID[]::new))
                .query(MessageReactionState.class)
                .list();
    }
}
