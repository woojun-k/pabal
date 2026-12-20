package com.polarishb.pabal.messenger.infrastructure.persistence;

import com.polarishb.pabal.common.util.UuidV7;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageImageReadRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageImageRepository;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageImageData;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.domain.model.vo.MessageImage;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class MessageImageRepositoryImpl implements MessageImageRepository, MessageImageReadRepository {

    private final JdbcClient jdbcClient;

    @Override
    public UUID save(UUID tenantId, UUID uploaderId, MessageImage image, Instant createdAt) {
        UUID imageId = UuidV7.monotonic();
        jdbcClient.sql("""
                        INSERT INTO message_image (id, tenant_id, uploader_id, content_type, data, created_at)
                        VALUES (:id, :tenantId, :uploaderId, :contentType, :data, :createdAt)
                        """)
                .param("id", imageId)
                .param("tenantId", tenantId)
                .param("uploaderId", uploaderId)
                .param("contentType", image.type().getContentType())
                .param("data", image.data())
                .param("createdAt", createdAt.atOffset(ZoneOffset.UTC))
                .update();
        return imageId;
    }

    @Override
    public boolean attachAll(MessageState message, Set<UUID> imageIds) {
        if (imageIds.isEmpty()) {
            return true;
        }

        return jdbcClient.sql("""
                        UPDATE message_image
                           SET chat_room_id = :chatRoomId,
                               message_id = :messageId
                         WHERE id = ANY(:imageIds)
                           AND tenant_id = :tenantId
                           AND uploader_id = :senderId
                           AND (message_id IS NULL OR message_id = :messageId)
                        """)
                .param("chatRoomId", message.chatRoomId())
                .param("messageId", message.id())
                .param("imageIds", imageIds.toArray(UUID[]::new))
                .param("tenantId", message.tenantId())
                .param("senderId", message.senderId())
                .update() == imageIds.size();
    }

    @Override
    public void deleteAllExcept(MessageState message, Set<UUID> imageIds) {
        jdbcClient.sql("""
                        DELETE FROM message_image
                         WHERE tenant_id = :tenantId
                           AND message_id = :messageId
                           AND id <> ALL(:imageIds)
                        """)
                .param("tenantId", message.tenantId())
                .param("messageId", message.id())
                .param("imageIds", imageIds.toArray(UUID[]::new))
                .update();
    }

    @Override
    public int deleteUnsentBefore(Instant createdBefore) {
        return jdbcClient.sql("DELETE FROM message_image WHERE message_id IS NULL AND created_at < :createdBefore")
                .param("createdBefore", createdBefore.atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<MessageImageData> findData(UUID tenantId, UUID chatRoomId, UUID imageId) {
        return jdbcClient.sql("""
                        SELECT content_type, data
                          FROM message_image
                         WHERE id = :imageId
                           AND tenant_id = :tenantId
                           AND chat_room_id = :chatRoomId
                        """)
                .param("imageId", imageId)
                .param("tenantId", tenantId)
                .param("chatRoomId", chatRoomId)
                .query((row, index) -> new MessageImageData(row.getString("content_type"), row.getBytes("data")))
                .optional();
    }
}
