package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.messenger.application.port.out.identity.RoomParticipantDirectoryPort;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberReadRepository;
import com.polarishb.pabal.messenger.application.service.context.RoomDisplayIdentity;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomState;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.ChatRoomMemberState;
import com.polarishb.pabal.messenger.domain.model.type.RoomType;
import com.polarishb.pabal.messenger.domain.policy.RoomNameFormatter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 이름이 없는 방은 조회하는 사용자를 뺀 멤버 이름으로 부른다.
 * 1:1 대화방은 상대가 나가도 상대 이름을 유지하고, 그룹은 남아 있는 멤버만 쓴다.
 */
@Component
@RequiredArgsConstructor
public class RoomDisplayIdentitySupport {

    private final ChatRoomMemberReadRepository chatRoomMemberReadRepository;
    private final RoomParticipantDirectoryPort participantDirectoryPort;

    /** 넘겨받은 모든 방이 결과에 있다. */
    public Map<UUID, RoomDisplayIdentity> findIdentities(UUID tenantId, UUID viewerId, List<ChatRoomState> rooms) {
        Map<UUID, List<UUID>> otherMemberIdsByRoomId = findOtherMemberIdsOfUnnamedRooms(tenantId, viewerId, rooms);
        Map<UUID, String> displayNames = participantDirectoryPort.findDisplayNames(
                tenantId,
                otherMemberIdsByRoomId.values().stream().flatMap(List::stream).collect(Collectors.toSet())
        );

        return rooms.stream().collect(Collectors.toMap(
                ChatRoomState::id,
                room -> toIdentity(room, otherMemberIdsByRoomId.getOrDefault(room.id(), List.of()), displayNames)
        ));
    }

    private Map<UUID, List<UUID>> findOtherMemberIdsOfUnnamedRooms(
            UUID tenantId,
            UUID viewerId,
            List<ChatRoomState> rooms
    ) {
        Map<UUID, ChatRoomState> unnamedRoomsById = rooms.stream()
                .filter(room -> room.name() == null)
                .collect(Collectors.toMap(ChatRoomState::id, Function.identity()));

        return chatRoomMemberReadRepository
                .findAllByTenantIdAndChatRoomIds(tenantId, unnamedRoomsById.keySet()).stream()
                .filter(member -> !member.userId().equals(viewerId))
                .filter(member -> member.leftAt() == null
                        || unnamedRoomsById.get(member.chatRoomId()).type() == RoomType.DIRECT)
                .collect(Collectors.groupingBy(
                        ChatRoomMemberState::chatRoomId,
                        Collectors.mapping(ChatRoomMemberState::userId, Collectors.toList())
                ));
    }

    private static RoomDisplayIdentity toIdentity(
            ChatRoomState room,
            List<UUID> otherMemberIds,
            Map<UUID, String> displayNames
    ) {
        return new RoomDisplayIdentity(
                room.name() != null ? room.name() : formatMemberNames(otherMemberIds, displayNames),
                room.type() == RoomType.DIRECT ? otherMemberIds.stream().findFirst().orElse(null) : null
        );
    }

    private static String formatMemberNames(List<UUID> memberIds, Map<UUID, String> displayNames) {
        List<String> names = memberIds.stream()
                .map(displayNames::get)
                .filter(Objects::nonNull)
                .toList();
        return names.isEmpty() ? null : RoomNameFormatter.formatMemberNames(names);
    }
}
