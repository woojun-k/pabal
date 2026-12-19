package com.polarishb.pabal.messenger.application.query.handler;

import com.polarishb.pabal.common.cqrs.QueryHandler;
import com.polarishb.pabal.messenger.application.port.out.identity.RoomParticipantDirectoryPort;
import com.polarishb.pabal.messenger.application.query.input.ListRoomsQuery;
import com.polarishb.pabal.messenger.application.query.output.RoomDto;
import com.polarishb.pabal.messenger.application.service.ChatRoomReadAccessSupport;
import com.polarishb.pabal.messenger.application.service.MentionNameSupport;
import com.polarishb.pabal.messenger.application.service.context.ChatRoomReadAccess;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomState;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.ChatRoomMemberState;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberReadRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageReadRepository;
import com.polarishb.pabal.messenger.domain.model.type.MessageStatus;
import com.polarishb.pabal.messenger.domain.model.type.RoomType;
import com.polarishb.pabal.messenger.domain.policy.MentionToken;
import com.polarishb.pabal.messenger.domain.policy.RoomNameFormatter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class ListRoomsHandler implements QueryHandler<ListRoomsQuery, List<RoomDto>> {

    private static final int MAX_PREVIEW_LENGTH = 100;

    private final ChatRoomReadAccessSupport chatRoomReadAccessSupport;
    private final ChatRoomMemberReadRepository chatRoomMemberReadRepository;
    private final MessageReadRepository messageReadRepository;
    private final RoomParticipantDirectoryPort participantDirectoryPort;
    private final MentionNameSupport mentionNameSupport;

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
        Map<UUID, List<UUID>> otherMemberIdsByRoomId = findOtherMemberIdsOfUnnamedRooms(query, visibleRooms);
        Map<UUID, String> memberBasedNames = findMemberBasedNames(query.tenantId(), otherMemberIdsByRoomId);
        Map<UUID, String> lastMessagePreviews = findLastMessagePreviews(query.tenantId(), visibleRooms);

        return joinedRooms.stream()
                .map(joined -> toRoomDto(
                        joined.member(),
                        joined.room(),
                        unreadCountsByRoomId,
                        roomIdsWithUnreadMention,
                        otherMemberIdsByRoomId,
                        memberBasedNames,
                        lastMessagePreviews
                ))
                .sorted(Comparator
                        .comparing(RoomDto::lastMessageAt, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(RoomDto::joinedAt, Comparator.reverseOrder()))
                .toList();
    }

    /**
     * 이름이 없는 방은 조회하는 사용자를 뺀 멤버 이름으로 부른다.
     * 1:1 대화방은 상대가 나가도 상대 이름을 유지하고, 그룹은 남아 있는 멤버만 쓴다.
     */
    private Map<UUID, List<UUID>> findOtherMemberIdsOfUnnamedRooms(ListRoomsQuery query, List<ChatRoomState> rooms) {
        Map<UUID, ChatRoomState> unnamedRoomsById = rooms.stream()
                .filter(room -> room.name() == null)
                .collect(Collectors.toMap(ChatRoomState::id, Function.identity()));

        return chatRoomMemberReadRepository
                .findAllByTenantIdAndChatRoomIds(query.tenantId(), unnamedRoomsById.keySet()).stream()
                .filter(member -> !member.userId().equals(query.userId()))
                .filter(member -> member.leftAt() == null
                        || unnamedRoomsById.get(member.chatRoomId()).type() == RoomType.DIRECT)
                .collect(Collectors.groupingBy(
                        ChatRoomMemberState::chatRoomId,
                        Collectors.mapping(ChatRoomMemberState::userId, Collectors.toList())
                ));
    }

    private Map<UUID, String> findMemberBasedNames(UUID tenantId, Map<UUID, List<UUID>> otherMemberIdsByRoomId) {
        Map<UUID, String> displayNames = participantDirectoryPort.findDisplayNames(
                tenantId,
                otherMemberIdsByRoomId.values().stream().flatMap(List::stream).collect(Collectors.toSet())
        );

        Map<UUID, String> namesByRoomId = new HashMap<>();
        otherMemberIdsByRoomId.forEach((roomId, memberIds) -> {
            List<String> names = memberIds.stream()
                    .map(displayNames::get)
                    .filter(Objects::nonNull)
                    .toList();
            if (!names.isEmpty()) {
                namesByRoomId.put(roomId, RoomNameFormatter.formatMemberNames(names));
            }
        });
        return namesByRoomId;
    }

    private Map<UUID, String> findLastMessagePreviews(UUID tenantId, List<ChatRoomState> rooms) {
        List<UUID> lastMessageIds = rooms.stream()
                .map(ChatRoomState::lastMessageId)
                .filter(Objects::nonNull)
                .toList();

        List<MessageState> lastMessages = messageReadRepository.findAllByTenantIdAndIds(tenantId, lastMessageIds).stream()
                .filter(message -> message.status() != MessageStatus.DELETED)
                .toList();
        Map<UUID, String> mentionedNames = mentionNameSupport.findNames(
                tenantId,
                lastMessages.stream().map(MessageState::content).toList()
        );

        return lastMessages.stream().collect(Collectors.toMap(
                MessageState::chatRoomId,
                message -> toPreview(MentionToken.replaceWithNames(message.content(), mentionedNames))
        ));
    }

    private static String toPreview(String content) {
        if (content.codePointCount(0, content.length()) <= MAX_PREVIEW_LENGTH) {
            return content;
        }
        return content.substring(0, content.offsetByCodePoints(0, MAX_PREVIEW_LENGTH));
    }

    private RoomDto toRoomDto(
            ChatRoomMemberState member,
            ChatRoomState room,
            Map<UUID, Long> unreadCountsByRoomId,
            Set<UUID> roomIdsWithUnreadMention,
            Map<UUID, List<UUID>> otherMemberIdsByRoomId,
            Map<UUID, String> memberBasedNames,
            Map<UUID, String> lastMessagePreviews
    ) {
        UUID chatRoomId = room.id();
        long unreadCount = unreadCountsByRoomId.getOrDefault(chatRoomId, 0L);

        UUID directPartnerId = room.type() == RoomType.DIRECT
                ? otherMemberIdsByRoomId.getOrDefault(chatRoomId, List.of()).stream().findFirst().orElse(null)
                : null;

        return new RoomDto(
                room.id(),
                room.name() != null ? room.name() : memberBasedNames.get(chatRoomId),
                room.type().name(),
                directPartnerId,
                room.status().name(),
                room.lastMessageId(),
                room.lastMessageSequenceOrZero(),
                room.lastMessageAt(),
                lastMessagePreviews.get(chatRoomId),
                unreadCount,
                roomIdsWithUnreadMention.contains(chatRoomId),
                member.joinedAt()
        );
    }
}
