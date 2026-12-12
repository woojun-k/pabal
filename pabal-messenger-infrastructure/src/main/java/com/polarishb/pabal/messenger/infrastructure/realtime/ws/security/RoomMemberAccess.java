package com.polarishb.pabal.messenger.infrastructure.realtime.ws.security;

import com.polarishb.pabal.messenger.application.port.out.identity.RoomParticipantDirectoryPort;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberReadRepository;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomState;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class RoomMemberAccess {

    private final ChatRoomMemberReadRepository chatRoomMemberReadRepository;
    private final RoomParticipantDirectoryPort participantDirectoryPort;

    public boolean isActiveMember(ChatRoomState room, UUID userId) {
        return chatRoomMemberReadRepository
                .findByTenantIdAndChatRoomIdAndUserId(room.tenantId(), room.id(), userId)
                .filter(member -> member.leftAt() == null)
                .isPresent()
                && participantDirectoryPort.isEligibleParticipant(room.tenantId(), room.workspaceIdOrNull(), userId);
    }
}
