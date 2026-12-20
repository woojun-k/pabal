package com.polarishb.pabal.messenger.infrastructure.persistence.jpa.read;

import com.polarishb.pabal.messenger.infrastructure.persistence.jpa.entity.ChatRoomMemberEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChatRoomMemberReadJpaRepository extends JpaRepository<ChatRoomMemberEntity, UUID> {

    Optional<ChatRoomMemberEntity> findByTenantIdAndChatRoomIdAndUserId(UUID tenantId, UUID chatRoomId, UUID userId);
    List<ChatRoomMemberEntity> findAllByTenantIdAndUserIdAndLeftAtIsNull(UUID tenantId, UUID userId);
    List<ChatRoomMemberEntity> findAllByTenantIdAndChatRoomIdIn(UUID tenantId, Collection<UUID> chatRoomIds);

    @Query("""
            select member.userId
              from ChatRoomMemberEntity member
             where member.tenantId = :tenantId
               and member.chatRoomId = :chatRoomId
               and member.leftAt is null
            """)
    List<UUID> findActiveUserIds(@Param("tenantId") UUID tenantId, @Param("chatRoomId") UUID chatRoomId);

    @Query("""
            select member.userId
              from ChatRoomMemberEntity member
              join ChatRoomEntity room on room.id = member.chatRoomId and room.tenantId = member.tenantId
             where member.tenantId = :tenantId
               and member.chatRoomId = :chatRoomId
               and member.leftAt is not null
               and room.type = com.polarishb.pabal.messenger.domain.model.type.RoomType.DIRECT
            """)
    List<UUID> findLeftDirectUserIds(@Param("tenantId") UUID tenantId, @Param("chatRoomId") UUID chatRoomId);

    @Query("""
            select member.chatRoomId
              from ChatRoomMemberEntity member
              join ChatRoomEntity room on room.id = member.chatRoomId and room.tenantId = member.tenantId
             where member.tenantId = :tenantId
               and member.userId = :userId
               and member.leftAt is null
               and room.workspaceId = :workspaceId
               and room.deletedAt is null
             order by member.chatRoomId
            """)
    List<UUID> findActiveChannelIds(
            @Param("tenantId") UUID tenantId,
            @Param("workspaceId") UUID workspaceId,
            @Param("userId") UUID userId
    );
}
