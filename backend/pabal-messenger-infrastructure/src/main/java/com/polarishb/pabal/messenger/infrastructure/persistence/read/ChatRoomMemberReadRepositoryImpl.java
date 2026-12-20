package com.polarishb.pabal.messenger.infrastructure.persistence.read;

import com.polarishb.pabal.messenger.contract.persistence.chatroommember.ChatRoomMemberState;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberReadRepository;
import com.polarishb.pabal.messenger.infrastructure.persistence.jpa.entity.ChatRoomMemberEntity;
import com.polarishb.pabal.messenger.infrastructure.persistence.jpa.read.ChatRoomMemberReadJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class ChatRoomMemberReadRepositoryImpl implements ChatRoomMemberReadRepository {

    private final ChatRoomMemberReadJpaRepository jpaRepository;

    @Override
    public Optional<ChatRoomMemberState> findByTenantIdAndChatRoomIdAndUserId(UUID tenantId, UUID chatRoomId, UUID userId) {
        return jpaRepository.findByTenantIdAndChatRoomIdAndUserId(tenantId, chatRoomId, userId)
                .map(ChatRoomMemberEntity::toState);
    }

    @Override
    public List<ChatRoomMemberState> findAllActiveByTenantIdAndUserId(UUID tenantId, UUID userId) {
        return jpaRepository.findAllByTenantIdAndUserIdAndLeftAtIsNull(tenantId, userId).stream()
                .map(ChatRoomMemberEntity::toState)
                .toList();
    }

    @Override
    public List<ChatRoomMemberState> findAllByTenantIdAndChatRoomIds(UUID tenantId, Collection<UUID> chatRoomIds) {
        if (chatRoomIds.isEmpty()) {
            return List.of();
        }

        return jpaRepository.findAllByTenantIdAndChatRoomIdIn(tenantId, chatRoomIds).stream()
                .map(ChatRoomMemberEntity::toState)
                .toList();
    }

    @Override
    public List<UUID> findActiveChannelIds(UUID tenantId, UUID workspaceId, UUID userId) {
        return jpaRepository.findActiveChannelIds(tenantId, workspaceId, userId);
    }

    @Override
    public List<UUID> findActiveUserIds(UUID tenantId, UUID chatRoomId) {
        return jpaRepository.findActiveUserIds(tenantId, chatRoomId);
    }

    @Override
    public List<UUID> findLeftDirectUserIds(UUID tenantId, UUID chatRoomId) {
        return jpaRepository.findLeftDirectUserIds(tenantId, chatRoomId);
    }
}
