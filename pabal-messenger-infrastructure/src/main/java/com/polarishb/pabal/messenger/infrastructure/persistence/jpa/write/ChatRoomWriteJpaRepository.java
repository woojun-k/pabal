package com.polarishb.pabal.messenger.infrastructure.persistence.jpa.write;

import com.polarishb.pabal.messenger.infrastructure.persistence.jpa.entity.ChatRoomEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChatRoomWriteJpaRepository extends JpaRepository<ChatRoomEntity, UUID> {

    Optional<ChatRoomEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    @Query(value = """
            SELECT *
              FROM chat_room
             WHERE status = 'PENDING_DELETION'
               AND scheduled_deletion_at <= :now
             ORDER BY scheduled_deletion_at
             LIMIT :limit
               FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<ChatRoomEntity> lockDueForDeletion(@Param("now") Instant now, @Param("limit") int limit);
}
