package com.polarishb.pabal.messenger.infrastructure.persistence.jpa.write;

import com.polarishb.pabal.messenger.infrastructure.persistence.jpa.entity.ChatRoomMemberEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ChatRoomMemberWriteJpaRepository extends JpaRepository<ChatRoomMemberEntity, UUID> {

    Optional<ChatRoomMemberEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    @Query(value = """
            SELECT id
              FROM chat_room_member
             WHERE tenant_id = :tenantId
               AND chat_room_id = :chatRoomId
               AND user_id = :userId
               AND left_at IS NULL
               FOR SHARE
            """, nativeQuery = true)
    Optional<UUID> lockActiveMember(
            @Param("tenantId") UUID tenantId,
            @Param("chatRoomId") UUID chatRoomId,
            @Param("userId") UUID userId
    );

    @Query(value = """
            SELECT id
              FROM chat_room_member
             WHERE tenant_id = :tenantId
               AND chat_room_id = :chatRoomId
               AND user_id = :userId
               FOR NO KEY UPDATE
            """, nativeQuery = true)
    Optional<UUID> lockForUpdate(
            @Param("tenantId") UUID tenantId,
            @Param("chatRoomId") UUID chatRoomId,
            @Param("userId") UUID userId
    );
}
