package com.polarishb.pabal.messenger.application.query.handler;

import com.polarishb.pabal.common.cqrs.QueryHandler;
import com.polarishb.pabal.messenger.application.port.out.identity.RoomParticipantDirectoryPort;
import com.polarishb.pabal.messenger.application.query.input.ListRoomsQuery;
import com.polarishb.pabal.messenger.application.query.output.RoomDto;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomState;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.ChatRoomMemberState;
import com.polarishb.pabal.messenger.domain.exception.ChatRoomNotFoundException;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberReadRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomReadRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageReadRepository;
import com.polarishb.pabal.messenger.domain.exception.MemberNotActiveException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class ListRoomsHandler implements QueryHandler<ListRoomsQuery, List<RoomDto>> {

    private final ChatRoomMemberReadRepository chatRoomMemberReadRepository;
    private final ChatRoomReadRepository chatRoomReadRepository;
    private final MessageReadRepository messageReadRepository;
    private final RoomParticipantDirectoryPort participantDirectoryPort;

    @Override
    @Transactional(readOnly = true)
    public List<RoomDto> handle(ListRoomsQuery query) {
        if (!participantDirectoryPort.existsActiveTenantMember(query.tenantId(), query.userId())) {
            throw new MemberNotActiveException(query.userId());
        }

        List<ChatRoomMemberState> memberships = chatRoomMemberReadRepository.findAllActiveByTenantIdAndUserId(
                query.tenantId(),
                query.userId()
        );

        if (memberships.isEmpty()) {
            return List.of();
        }

        List<UUID> roomIds = memberships.stream()
                .map(ChatRoomMemberState::chatRoomId)
                .distinct()
                .toList();

        Map<UUID, ChatRoomState> roomsById = chatRoomReadRepository.findAllByTenantIdAndIds(
                query.tenantId(),
                roomIds
        ).stream().collect(
                Collectors.toMap(
                        ChatRoomState::id,
                        Function.identity()
                )
        );

        List<ChatRoomMemberState> visibleMemberships = excludeInaccessibleChannels(memberships, roomsById);

        Map<UUID, Long> lastReadSequenceByRoomId = visibleMemberships.stream()
                .collect(Collectors.toMap(
                        ChatRoomMemberState::chatRoomId,
                        ChatRoomMemberState::lastReadSequenceOrZero,
                        Math::max
                ));

        Map<UUID, Long> unreadCountsByRoomId =
                messageReadRepository.countUnreadByRooms(
                        query.tenantId(),
                        query.userId(),
                        lastReadSequenceByRoomId
                );

        return visibleMemberships.stream()
                .map(member -> toRoomDto(member, roomsById, unreadCountsByRoomId))
                .sorted(Comparator
                        .comparing(RoomDto::lastMessageAt, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(RoomDto::joinedAt, Comparator.reverseOrder()))
                .toList();
    }

    private List<ChatRoomMemberState> excludeInaccessibleChannels(
            List<ChatRoomMemberState> memberships,
            Map<UUID, ChatRoomState> roomsById
    ) {
        Map<UUID, Boolean> workspaceMembership = new HashMap<>();
        return memberships.stream()
                .filter(member -> {
                    ChatRoomState room = roomsById.get(member.chatRoomId());
                    return room == null
                            || room.workspaceIdOrNull() == null
                            || workspaceMembership.computeIfAbsent(
                                    room.workspaceIdOrNull(),
                                    workspaceId -> participantDirectoryPort.isEligibleParticipant(
                                            member.tenantId(),
                                            workspaceId,
                                            member.userId()
                                    )
                            );
                })
                .toList();
    }

    private RoomDto toRoomDto(
            ChatRoomMemberState member,
            Map<UUID, ChatRoomState> roomsById,
            Map<UUID, Long> unreadCountsByRoomId
    ) {
        UUID chatRoomId = member.chatRoomId();

        ChatRoomState room = roomsById.get(chatRoomId);
        if (room == null) {
            throw new ChatRoomNotFoundException(chatRoomId);
        }

        long unreadCount = unreadCountsByRoomId.getOrDefault(chatRoomId, 0L);

        return new RoomDto(
                room.id(),
                room.name(),
                room.type().name(),
                room.status().name(),
                room.lastMessageId(),
                room.lastMessageAt(),
                unreadCount,
                member.joinedAt()
        );
    }
}
