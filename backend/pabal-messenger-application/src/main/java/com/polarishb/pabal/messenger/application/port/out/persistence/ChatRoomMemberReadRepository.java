package com.polarishb.pabal.messenger.application.port.out.persistence;

import com.polarishb.pabal.messenger.contract.persistence.chatroommember.ChatRoomMemberState;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChatRoomMemberReadRepository {
    Optional<ChatRoomMemberState> findByTenantIdAndChatRoomIdAndUserId(UUID tenantId, UUID chatRoomId, UUID userId);
    List<ChatRoomMemberState> findAllActiveByTenantIdAndUserId(UUID tenantId, UUID userId);

    /** 방을 나간 멤버도 포함한다. */
    List<ChatRoomMemberState> findAllByTenantIdAndChatRoomIds(UUID tenantId, Collection<UUID> chatRoomIds);
    /** 사용자가 참여 중인, 삭제되지 않은 workspace 채널. 모든 요청이 같은 순서로 잠그도록 ID순으로 반환한다. */
    List<UUID> findActiveChannelIds(UUID tenantId, UUID workspaceId, UUID userId);
    List<UUID> findActiveUserIds(UUID tenantId, UUID chatRoomId);
    /** 1:1 대화방에서 나간 사용자. 다른 방이면 비어 있다. */
    List<UUID> findLeftDirectUserIds(UUID tenantId, UUID chatRoomId);
}
