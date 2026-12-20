package com.polarishb.pabal.messenger.infrastructure.persistence;

import com.polarishb.pabal.common.util.UuidV7;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageFileReadRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageFileRepository;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageFileData;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageFileState;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.domain.model.vo.MessageFile;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.support.SqlBinaryValue;
import org.springframework.stereotype.Repository;

import java.io.InputStream;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class MessageFileRepositoryImpl implements MessageFileRepository, MessageFileReadRepository {

    private final JdbcClient jdbcClient;

    @Override
    public UUID save(UUID tenantId, UUID uploaderId, MessageFile file, InputStream data, Instant createdAt) {
        UUID fileId = UuidV7.monotonic();
        jdbcClient.sql("""
                        INSERT INTO message_file (id, tenant_id, uploader_id, name, content_type, size, data, created_at)
                        VALUES (:id, :tenantId, :uploaderId, :name, :contentType, :size, :data, :createdAt)
                        """)
                .param("id", fileId)
                .param("tenantId", tenantId)
                .param("uploaderId", uploaderId)
                .param("name", file.name())
                .param("contentType", file.contentType())
                .param("size", file.size())
                .param("data", new SqlBinaryValue(data, file.size()))
                .param("createdAt", createdAt.atOffset(ZoneOffset.UTC))
                .update();
        return fileId;
    }

    @Override
    public boolean attachAll(MessageState message, List<UUID> fileIds) {
        for (int position = 0; position < fileIds.size(); position++) {
            int updated = jdbcClient.sql("""
                            UPDATE message_file
                               SET chat_room_id = :chatRoomId,
                                   message_id = :messageId,
                                   position = :position
                             WHERE id = :fileId
                               AND tenant_id = :tenantId
                               AND uploader_id = :senderId
                               AND message_id IS NULL
                            """)
                    .param("chatRoomId", message.chatRoomId())
                    .param("messageId", message.id())
                    .param("position", position)
                    .param("fileId", fileIds.get(position))
                    .param("tenantId", message.tenantId())
                    .param("senderId", message.senderId())
                    .update();
            if (updated == 0) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void deleteAllByMessage(MessageState message) {
        jdbcClient.sql("DELETE FROM message_file WHERE tenant_id = :tenantId AND message_id = :messageId")
                .param("tenantId", message.tenantId())
                .param("messageId", message.id())
                .update();
    }

    @Override
    public int deleteUnsentBefore(Instant createdBefore) {
        return jdbcClient.sql("DELETE FROM message_file WHERE message_id IS NULL AND created_at < :createdBefore")
                .param("createdBefore", createdBefore.atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public List<MessageFileState> findAllByTenantIdAndMessageIds(UUID tenantId, Collection<UUID> messageIds) {
        if (messageIds.isEmpty()) {
            return List.of();
        }

        return jdbcClient.sql("""
                        SELECT id, message_id, name, content_type, size
                          FROM message_file
                         WHERE tenant_id = :tenantId
                           AND message_id = ANY(:messageIds)
                         ORDER BY message_id, position
                        """)
                .param("tenantId", tenantId)
                .param("messageIds", messageIds.toArray(UUID[]::new))
                .query(MessageFileState.class)
                .list();
    }

    @Override
    public Optional<MessageFileData> findData(UUID tenantId, UUID chatRoomId, UUID fileId) {
        return jdbcClient.sql("""
                        SELECT name, content_type, data
                          FROM message_file
                         WHERE id = :fileId
                           AND tenant_id = :tenantId
                           AND chat_room_id = :chatRoomId
                        """)
                .param("fileId", fileId)
                .param("tenantId", tenantId)
                .param("chatRoomId", chatRoomId)
                .query((row, index) -> new MessageFileData(
                        row.getString("name"), row.getString("content_type"), row.getBytes("data")
                ))
                .optional();
    }
}
