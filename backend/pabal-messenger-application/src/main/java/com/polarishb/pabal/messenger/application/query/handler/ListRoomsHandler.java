package com.polarishb.pabal.messenger.application.query.handler;

import com.polarishb.pabal.common.cqrs.QueryHandler;
import com.polarishb.pabal.messenger.application.query.input.ListRoomsQuery;
import com.polarishb.pabal.messenger.application.query.output.RoomDto;
import com.polarishb.pabal.messenger.application.service.ChatRoomReadAccessSupport;
import com.polarishb.pabal.messenger.application.service.LastMessagePreviewSupport;
import com.polarishb.pabal.messenger.application.service.RoomDisplayIdentitySupport;
import com.polarishb.pabal.messenger.application.service.context.ChatRoomReadAccess;
import com.polarishb.pabal.messenger.application.service.context.RoomDisplayIdentity;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomState;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageReadRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class ListRoomsHandler implements QueryHandler<ListRoomsQuery, List<RoomDto>> {

    private final ChatRoomReadAccessSupport chatRoomReadAccessSupport;
    private final MessageReadRepository messageReadRepository;
    private final RoomDisplayIdentitySupport roomDisplayIdentitySupport;
    private final LastMessagePreviewSupport lastMessagePreviewSupport;

    @Override
    @Transactional(readOnly = true)
    public List<RoomDto> handle(ListRoomsQuery query) {
        List<ChatRoomReadAccess> joinedRooms = chatRoomReadAccessSupport.findJoinedRooms(
                query.tenantId(),
                query.userId()
        );

        if (joinedRooms.isEmpty()) {
            return List.of();
        }

        Map<UUID, Long> lastReadSequenceByRoomId = joinedRooms.stream()
                .collect(Collectors.toMap(
                        joined -> joined.room().id(),
                        joined -> joined.member().lastReadSequenceOrZero()
                ));

        Map<UUID, Long> unreadCountsByRoomId =
                messageReadRepository.countUnreadByRooms(
                        query.tenantId(),
                        query.userId(),
                        lastReadSequenceByRoomId
                );

        Set<UUID> roomIdsWithUnreadMention = messageReadRepository.findRoomIdsWithUnreadMention(
                query.tenantId(),
                query.userId(),
                lastReadSequenceByRoomId.entrySet().stream()
                        .filter(entry -> unreadCountsByRoomId.getOrDefault(entry.getKey(), 0L) > 0)
                        .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue))
        );

        List<ChatRoomState> visibleRooms = joinedRooms.stream()
                .map(ChatRoomReadAccess::room)
                .toList();
        Map<UUID, RoomDisplayIdentity> identitiesByRoomId =
                roomDisplayIdentitySupport.findIdentities(query.tenantId(), query.userId(), visibleRooms);
        Map<UUID, String> lastMessagePreviews =
                lastMessagePreviewSupport.findPreviews(query.tenantId(), visibleRooms);

        return joinedRooms.stream()
                .map(joined -> {
                    UUID roomId = joined.room().id();
                    return toRoomDto(
                            joined,
                            identitiesByRoomId.get(roomId),
                            lastMessagePreviews.get(roomId),
                            unreadCountsByRoomId.getOrDefault(roomId, 0L),
                            roomIdsWithUnreadMention.contains(roomId)
                    );
                })
                .sorted(Comparator
                        .comparing(RoomDto::lastMessageAt, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(RoomDto::joinedAt, Comparator.reverseOrder()))
                .toList();
    }

    private static RoomDto toRoomDto(
            ChatRoomReadAccess joined,
            RoomDisplayIdentity identity,
            String lastMessagePreview,
            long unreadCount,
            boolean hasUnreadMention
    ) {
        ChatRoomState room = joined.room();

        return new RoomDto(
                room.id(),
                identity.name(),
                room.type().name(),
                identity.directPartnerId(),
                room.status().name(),
                room.lastMessageId(),
                room.lastMessageSequenceOrZero(),
                room.lastMessageAt(),
                lastMessagePreview,
                unreadCount,
                hasUnreadMention,
                joined.member().joinedAt()
        );
    }
}
