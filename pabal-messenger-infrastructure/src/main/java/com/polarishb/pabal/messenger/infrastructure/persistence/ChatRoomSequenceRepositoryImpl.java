package com.polarishb.pabal.messenger.infrastructure.persistence;

import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomSequenceRepository;
import com.polarishb.pabal.messenger.domain.exception.RoomOperationNotAllowedException;
import com.polarishb.pabal.messenger.domain.model.type.RoomAccessOperation;
import com.polarishb.pabal.messenger.domain.model.type.RoomStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class ChatRoomSequenceRepositoryImpl implements ChatRoomSequenceRepository {

    private static final String ALLOCATE_NEXT_SEQUENCE_SQL = """
            update chat_room
               set last_message_sequence = coalesce(last_message_sequence, 0) + 1
             where tenant_id = :tenantId
               and id = :chatRoomId
         returning last_message_sequence, status
        """;

    private static final String UPDATE_LAST_MESSAGE_SNAPSHOT_SQL = """
            update chat_room
               set last_message_id = :messageId,
                   last_message_at = :messageAt,
                   updated_at = :messageAt
             where tenant_id = :tenantId
               and id = :chatRoomId
               and last_message_sequence = :messageSequence
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public long allocateNextMessageSequence(UUID tenantId, UUID chatRoomId) {
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("tenantId", tenantId)
                .addValue("chatRoomId", chatRoomId);

        AllocatedSequence allocated = jdbcTemplate.query(
                ALLOCATE_NEXT_SEQUENCE_SQL,
                parameters,
                rs -> rs.next()
                        ? new AllocatedSequence(
                                rs.getLong("last_message_sequence"),
                                RoomStatus.valueOf(rs.getString("status"))
                        )
                        : null
        );

        if (allocated == null) {
            throw new IllegalStateException("Failed to allocate message sequence for room: " + chatRoomId);
        }
        if (allocated.roomStatus() != RoomStatus.ACTIVE) {
            throw new RoomOperationNotAllowedException(chatRoomId, allocated.roomStatus(), RoomAccessOperation.SEND);
        }

        return allocated.value();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void updateLastMessageSnapshot(
            UUID tenantId,
            UUID chatRoomId,
            UUID messageId,
            long messageSequence,
            Instant messageAt
    ) {
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("tenantId", tenantId)
                .addValue("chatRoomId", chatRoomId)
                .addValue("messageId", messageId)
                .addValue("messageSequence", messageSequence)
                .addValue("messageAt", messageAt.atOffset(ZoneOffset.UTC));

        jdbcTemplate.update(UPDATE_LAST_MESSAGE_SNAPSHOT_SQL, parameters);
    }

    private record AllocatedSequence(long value, RoomStatus roomStatus) {
    }

}
