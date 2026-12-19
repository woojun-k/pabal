package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.messenger.application.port.out.identity.RoomParticipantDirectoryPort;
import com.polarishb.pabal.messenger.application.service.context.ChatRoomReadAccess;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomState;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.ChatRoomMemberState;
import com.polarishb.pabal.messenger.domain.exception.ChatRoomNotFoundException;
import com.polarishb.pabal.messenger.domain.exception.MemberNotActiveException;
import com.polarishb.pabal.messenger.domain.exception.MemberNotInRoomException;
import com.polarishb.pabal.messenger.domain.exception.RoomOperationNotAllowedException;
import com.polarishb.pabal.messenger.domain.model.type.RoomAccessOperation;
import com.polarishb.pabal.messenger.domain.model.type.RoomStatus;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberReadRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomReadRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class ChatRoomReadAccessSupport {

    private final ChatRoomReadRepository chatRoomReadRepository;
    private final ChatRoomMemberReadRepository chatRoomMemberReadRepository;
    private final RoomParticipantDirectoryPort participantDirectoryPort;

    @Transactional(readOnly = true)
    public ChatRoomReadAccess loadReadableActiveMember(
            UUID tenantId,
            UUID chatRoomId,
            UUID userId
    ) {
        ChatRoomState room = chatRoomReadRepository.findByTenantIdAndId(tenantId, chatRoomId)
                .orElseThrow(() -> new ChatRoomNotFoundException(chatRoomId));

        if (!isReadable(room)) {
            throw new RoomOperationNotAllowedException(room.id(), room.status(), RoomAccessOperation.READ);
        }

        ChatRoomMemberState member = chatRoomMemberReadRepository.findByTenantIdAndChatRoomIdAndUserId(
                tenantId,
                chatRoomId,
                userId
        ).orElseThrow(() -> new MemberNotInRoomException(userId));

        if (member.leftAt() != null) {
            throw new MemberNotActiveException(userId);
        }
        if (!participantDirectoryPort.isEligibleParticipant(tenantId, room.workspaceIdOrNull(), userId)) {
            throw new MemberNotActiveException(userId);
        }

        return new ChatRoomReadAccess(room, member);
    }

    /** {@link #loadReadableActiveMember}를 통과하는 모든 방. */
    @Transactional(readOnly = true)
    public Set<UUID> findReadableRoomIds(UUID tenantId, UUID userId) {
        return findJoinedRooms(tenantId, userId).stream()
                .map(ChatRoomReadAccess::room)
                .filter(ChatRoomReadAccessSupport::isReadable)
                .map(ChatRoomState::id)
                .collect(Collectors.toSet());
    }

    /**
     * 참여 중이고 참여 자격이 있는 방. 메시지를 읽을 수 없는 삭제 예정 방도 포함한다.
     * 삭제된 채널에도 멤버 행은 남으므로 상태로 걸러 낸다.
     */
    @Transactional(readOnly = true)
    public List<ChatRoomReadAccess> findJoinedRooms(UUID tenantId, UUID userId) {
        if (!participantDirectoryPort.existsActiveTenantMember(tenantId, userId)) {
            throw new MemberNotActiveException(userId);
        }

        List<ChatRoomMemberState> memberships =
                chatRoomMemberReadRepository.findAllActiveByTenantIdAndUserId(tenantId, userId);
        if (memberships.isEmpty()) {
            return List.of();
        }

        Map<UUID, ChatRoomState> roomsById = chatRoomReadRepository.findAllByTenantIdAndIds(
                tenantId,
                memberships.stream().map(ChatRoomMemberState::chatRoomId).toList()
        ).stream().collect(Collectors.toMap(ChatRoomState::id, Function.identity()));

        Map<UUID, Boolean> workspaceEligibility = new HashMap<>();
        return memberships.stream()
                .map(member -> {
                    ChatRoomState room = roomsById.get(member.chatRoomId());
                    if (room == null) {
                        throw new ChatRoomNotFoundException(member.chatRoomId());
                    }
                    return new ChatRoomReadAccess(room, member);
                })
                .filter(joined -> joined.room().status() != RoomStatus.DELETED)
                .filter(joined -> joined.room().workspaceIdOrNull() == null
                        || workspaceEligibility.computeIfAbsent(
                                joined.room().workspaceIdOrNull(),
                                workspaceId -> participantDirectoryPort.isEligibleParticipant(tenantId, workspaceId, userId)
                        ))
                .toList();
    }

    private static boolean isReadable(ChatRoomState room) {
        return room.status() == RoomStatus.ACTIVE;
    }
}
