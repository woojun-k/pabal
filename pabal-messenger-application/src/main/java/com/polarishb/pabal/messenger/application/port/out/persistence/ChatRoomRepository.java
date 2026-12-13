package com.polarishb.pabal.messenger.application.port.out.persistence;

import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import com.polarishb.pabal.messenger.domain.model.vo.RoomName;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChatRoomRepository {
    PersistedChatRoom append(PersistedChatRoom chatRoom);
    PersistedChatRoom update(PersistedChatRoom chatRoom);
    List<UUID> findIdsDueForDeletion(Instant now, int limit);
    Optional<PersistedChatRoom> lockDueForDeletion(UUID id, Instant now);

    Optional<PersistedChatRoom> findByTenantIdAndId(UUID tenantId, UUID id);
    Optional<PersistedChatRoom> findByTenantIdAndWorkspaceIdAndName(UUID tenantId, UUID workspaceId, RoomName name);
}
