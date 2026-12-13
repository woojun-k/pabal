package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.messenger.application.port.out.identity.RoomParticipantDirectoryPort;
import com.polarishb.pabal.messenger.application.service.context.ChatRoomAccess;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.PersistedChatRoomMember;
import com.polarishb.pabal.messenger.domain.exception.ChatRoomNotFoundException;
import com.polarishb.pabal.messenger.domain.exception.MemberNotActiveException;
import com.polarishb.pabal.messenger.domain.exception.MemberNotInRoomException;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomRepository;
import com.polarishb.pabal.messenger.domain.exception.RoomJoinForbiddenException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class ChatRoomAccessSupport {

    private final ChatRoomRepository chatRoomRepository;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final RoomParticipantDirectoryPort participantDirectoryPort;

    public ChatRoomAccess loadSendableActiveMember(UUID tenantId, UUID chatRoomId, UUID userId) {
        PersistedChatRoom room = loadSendableRoom(tenantId, chatRoomId);
        PersistedChatRoomMember member = loadActiveMember(tenantId, chatRoomId, userId);
        validateEligible(room, userId);
        return new ChatRoomAccess(room, member);
    }

    public ChatRoomAccess loadReadableActiveMember(UUID tenantId, UUID chatRoomId, UUID userId) {
        PersistedChatRoom room = loadReadableRoom(tenantId, chatRoomId);
        PersistedChatRoomMember member = loadActiveMember(tenantId, chatRoomId, userId);
        validateEligible(room, userId);
        return new ChatRoomAccess(room, member);
    }

    public PersistedChatRoom loadJoinableRoom(UUID tenantId, UUID chatRoomId, UUID userId) {
        PersistedChatRoom room = loadRoom(tenantId, chatRoomId);
        room.chatRoom().validateCanJoin();
        if (!isEligible(room, userId)) {
            throw new RoomJoinForbiddenException(
                    chatRoomId,
                    room.state().type(),
                    room.state().channelSettings().isPrivate()
            );
        }
        return room;
    }

    public ChatRoomAccess loadLeavableMember(UUID tenantId, UUID chatRoomId, UUID userId) {
        PersistedChatRoom room = loadRoom(tenantId, chatRoomId);
        PersistedChatRoomMember member = loadActiveMember(tenantId, chatRoomId, userId);
        validateActiveTenantMember(tenantId, userId);
        return new ChatRoomAccess(room, member);
    }

    private PersistedChatRoom loadSendableRoom(UUID tenantId, UUID chatRoomId) {
        PersistedChatRoom room = loadRoom(tenantId, chatRoomId);
        room.chatRoom().validateCanSend();
        return room;
    }

    private PersistedChatRoom loadReadableRoom(UUID tenantId, UUID chatRoomId) {
        PersistedChatRoom room = loadRoom(tenantId, chatRoomId);
        room.chatRoom().validateCanRead();
        return room;
    }

    private PersistedChatRoom loadRoom(UUID tenantId, UUID chatRoomId) {
        return chatRoomRepository.findByTenantIdAndId(tenantId, chatRoomId)
                .orElseThrow(() -> new ChatRoomNotFoundException(chatRoomId));
    }

    private PersistedChatRoomMember loadActiveMember(UUID tenantId, UUID chatRoomId, UUID userId) {
        PersistedChatRoomMember member = chatRoomMemberRepository.findByTenantIdAndChatRoomIdAndUserId(
                tenantId,
                chatRoomId,
                userId
        ).orElseThrow(() -> new MemberNotInRoomException(userId));

        member.member().validateActive();
        return member;
    }

    private void validateEligible(PersistedChatRoom room, UUID userId) {
        if (!isEligible(room, userId)) {
            throw new MemberNotActiveException(userId);
        }
    }

    private boolean isEligible(PersistedChatRoom room, UUID userId) {
        return participantDirectoryPort.isEligibleParticipant(
                room.state().tenantId(),
                room.state().workspaceIdOrNull(),
                userId
        );
    }

    private void validateActiveTenantMember(UUID tenantId, UUID userId) {
        if (!participantDirectoryPort.existsActiveTenantMember(tenantId, userId)) {
            throw new MemberNotActiveException(userId);
        }
    }
}
