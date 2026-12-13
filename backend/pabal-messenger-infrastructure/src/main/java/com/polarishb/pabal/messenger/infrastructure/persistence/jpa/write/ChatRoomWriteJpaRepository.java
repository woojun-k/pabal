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
            SELECT id
              FROM chat_room
             WHERE status = 'PENDING_DELETION'
               AND scheduled_deletion_at <= :now
             ORDER BY scheduled_deletion_at
             LIMIT :limit
            """, nativeQuery = true)
    List<UUID> findIdsDueForDeletion(@Param("now") Instant now, @Param("limit") int limit);

    @Query(value = """
            SELECT *
              FROM chat_room
             WHERE id = :id
               AND status = 'PENDING_DELETION'
               AND scheduled_deletion_at <= :now
               FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<ChatRoomEntity> lockDueForDeletion(@Param("id") UUID id, @Param("now") Instant now);
}
