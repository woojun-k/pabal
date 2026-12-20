package com.polarishb.pabal.messenger.application.query.handler;

import com.polarishb.pabal.messenger.application.port.out.identity.RoomParticipantDirectoryPort;
import com.polarishb.pabal.messenger.application.query.input.ListRoomsQuery;
import com.polarishb.pabal.messenger.application.query.output.RoomDto;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomState;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.ChatRoomMemberState;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.domain.model.type.MessageStatus;
import com.polarishb.pabal.messenger.domain.model.type.MessageType;
import com.polarishb.pabal.messenger.domain.model.type.RoomStatus;
import com.polarishb.pabal.messenger.domain.model.type.RoomType;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberReadRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomReadRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageReadRepository;
import com.polarishb.pabal.messenger.application.service.ChatRoomReadAccessSupport;
import com.polarishb.pabal.messenger.application.service.LastMessagePreviewSupport;
import com.polarishb.pabal.messenger.application.service.MentionNameSupport;
import com.polarishb.pabal.messenger.application.service.RoomDisplayIdentitySupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ListRoomsHandlerTest {

    @Mock
    private ChatRoomMemberReadRepository chatRoomMemberReadRepository;

    @Mock
    private ChatRoomReadRepository chatRoomReadRepository;

    @Mock
    private MessageReadRepository messageReadRepository;

    @Mock
    private RoomParticipantDirectoryPort participantDirectoryPort;

    private ListRoomsHandler listRoomsHandler;

    @BeforeEach
    void setUp() {
        listRoomsHandler = new ListRoomsHandler(
                new ChatRoomReadAccessSupport(
                        chatRoomReadRepository,
                        chatRoomMemberReadRepository,
                        participantDirectoryPort
                ),
                messageReadRepository,
                new RoomDisplayIdentitySupport(chatRoomMemberReadRepository, participantDirectoryPort),
                new LastMessagePreviewSupport(
                        messageReadRepository,
                        new MentionNameSupport(participantDirectoryPort)
                )
        );
    }

    @Test
    void handle_returns_rooms_sorted_by_last_message_time() {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID newerRoomId = UUID.randomUUID();
        UUID olderRoomId = UUID.randomUUID();
        Instant base = Instant.parse("2026-04-02T12:00:00Z");

        ChatRoomMemberState newerMembership = membership(tenantId, newerRoomId, userId, base);
        ChatRoomMemberState olderMembership = membership(tenantId, olderRoomId, userId, base.minusSeconds(60));

        ChatRoomState newerRoom = room(tenantId, newerRoomId, "newer", 11L, base.plusSeconds(30));
        ChatRoomState olderRoom = room(tenantId, olderRoomId, "older", 9L, base.minusSeconds(30));

        when(participantDirectoryPort.existsActiveTenantMember(tenantId, userId)).thenReturn(true);
        when(chatRoomMemberReadRepository.findAllActiveByTenantIdAndUserId(tenantId, userId))
                .thenReturn(List.of(olderMembership, newerMembership));
        when(chatRoomReadRepository.findAllByTenantIdAndIds(tenantId, List.of(olderRoomId, newerRoomId)))
                .thenReturn(List.of(olderRoom, newerRoom));
        when(messageReadRepository.countUnreadByRooms(
                tenantId,
                userId,
                Map.of(
                        olderRoomId, 0L,
                        newerRoomId, 0L
                )
        )).thenReturn(Map.of(
                olderRoomId, 1L,
                newerRoomId, 3L
        ));

        List<RoomDto> result = listRoomsHandler.handle(new ListRoomsQuery(tenantId, userId));

        assertThat(result).hasSize(2);
        assertThat(result.getFirst().roomId()).isEqualTo(newerRoomId);
        assertThat(result.getFirst().unreadCount()).isEqualTo(3L);
        assertThat(result.get(1).roomId()).isEqualTo(olderRoomId);
    }

    @Test
    void handle_names_unnamed_rooms_after_other_members() {
        UUID tenantId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        UUID partnerId = UUID.randomUUID();
        UUID remainingId = UUID.randomUUID();
        UUID leftId = UUID.randomUUID();
        Instant base = Instant.parse("2026-04-02T12:00:00Z");
        ChatRoomState direct = room(tenantId, UUID.randomUUID(), RoomType.DIRECT, null, base);
        ChatRoomState unnamedGroup = room(tenantId, UUID.randomUUID(), RoomType.GROUP, null, base);
        ChatRoomState namedGroup = room(tenantId, UUID.randomUUID(), RoomType.GROUP, "team", base);
        givenRooms(tenantId, viewerId, base, List.of(direct, unnamedGroup, namedGroup));
        when(chatRoomMemberReadRepository.findAllByTenantIdAndChatRoomIds(
                tenantId,
                Set.of(direct.id(), unnamedGroup.id())
        )).thenReturn(List.of(
                membership(tenantId, direct.id(), viewerId, base),
                leftMembership(tenantId, direct.id(), partnerId, base),
                membership(tenantId, unnamedGroup.id(), viewerId, base),
                membership(tenantId, unnamedGroup.id(), partnerId, base),
                membership(tenantId, unnamedGroup.id(), remainingId, base),
                leftMembership(tenantId, unnamedGroup.id(), leftId, base)
        ));
        when(participantDirectoryPort.findDisplayNames(tenantId, Set.of(partnerId, remainingId)))
                .thenReturn(Map.of(partnerId, "나래", remainingId, "가온"));

        List<RoomDto> rooms = listRoomsHandler.handle(new ListRoomsQuery(tenantId, viewerId));
        Map<UUID, String> names = rooms.stream()
                .collect(Collectors.toMap(RoomDto::roomId, RoomDto::name));

        assertThat(names)
                .containsEntry(direct.id(), "나래")
                .containsEntry(unnamedGroup.id(), "가온, 나래")
                .containsEntry(namedGroup.id(), "team");
        assertThat(rooms).filteredOn(room -> room.directPartnerId() != null).singleElement()
                .satisfies(room -> {
                    assertThat(room.roomId()).isEqualTo(direct.id());
                    assertThat(room.directPartnerId()).isEqualTo(partnerId);
                });
    }

    @Test
    void handle_previews_last_message_without_splitting_characters_or_exposing_deleted_content() {
        UUID tenantId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        Instant base = Instant.parse("2026-04-02T12:00:00Z");
        ChatRoomState shortRoom = room(tenantId, UUID.randomUUID(), RoomType.GROUP, "short", base);
        ChatRoomState longRoom = room(tenantId, UUID.randomUUID(), RoomType.GROUP, "long", base);
        ChatRoomState deletedRoom = room(tenantId, UUID.randomUUID(), RoomType.GROUP, "deleted", base);
        givenRooms(tenantId, viewerId, base, List.of(shortRoom, longRoom, deletedRoom));
        when(messageReadRepository.findAllByTenantIdAndIds(
                tenantId,
                List.of(shortRoom.lastMessageId(), longRoom.lastMessageId(), deletedRoom.lastMessageId())
        )).thenReturn(List.of(
                lastMessage(shortRoom, "hello", MessageStatus.ACTIVE),
                lastMessage(longRoom, "😀".repeat(101), MessageStatus.EDITED),
                lastMessage(deletedRoom, "secret", MessageStatus.DELETED)
        ));

        Map<UUID, RoomDto> rooms = listRoomsHandler.handle(new ListRoomsQuery(tenantId, viewerId)).stream()
                .collect(Collectors.toMap(RoomDto::roomId, Function.identity()));

        assertThat(rooms.get(shortRoom.id()).lastMessagePreview()).isEqualTo("hello");
        assertThat(rooms.get(longRoom.id()).lastMessagePreview()).isEqualTo("😀".repeat(100));
        assertThat(rooms.get(deletedRoom.id()).lastMessageId()).isNotNull();
        assertThat(rooms.get(deletedRoom.id()).lastMessagePreview()).isNull();
    }

    @Test
    void handle_replaces_mentions_in_preview_with_names() {
        UUID tenantId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        UUID mentionedId = UUID.randomUUID();
        Instant base = Instant.parse("2026-04-02T12:00:00Z");
        ChatRoomState room = room(tenantId, UUID.randomUUID(), RoomType.GROUP, "team", base);
        givenRooms(tenantId, viewerId, base, List.of(room));
        when(messageReadRepository.findAllByTenantIdAndIds(tenantId, List.of(room.lastMessageId())))
                .thenReturn(List.of(lastMessage(room, "<@" + mentionedId + "> hello", MessageStatus.ACTIVE)));
        // 이름 없는 방이 없어도 빈 집합으로 조회하므로 멘션 조회만 골라 stub한다.
        lenient().when(participantDirectoryPort.findDisplayNames(tenantId, Set.of(mentionedId)))
                .thenReturn(Map.of(mentionedId, "나래"));

        List<RoomDto> rooms = listRoomsHandler.handle(new ListRoomsQuery(tenantId, viewerId));

        assertThat(rooms).singleElement()
                .extracting(RoomDto::lastMessagePreview)
                .isEqualTo("@나래 hello");
    }

    @Test
    void handle_keeps_direct_partner_id_when_partner_name_is_unknown() {
        UUID tenantId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        UUID partnerId = UUID.randomUUID();
        Instant base = Instant.parse("2026-04-02T12:00:00Z");
        ChatRoomState direct = room(tenantId, UUID.randomUUID(), RoomType.DIRECT, null, base);
        givenRooms(tenantId, viewerId, base, List.of(direct));
        when(chatRoomMemberReadRepository.findAllByTenantIdAndChatRoomIds(tenantId, Set.of(direct.id())))
                .thenReturn(List.of(membership(tenantId, direct.id(), partnerId, base)));
        when(participantDirectoryPort.findDisplayNames(tenantId, Set.of(partnerId))).thenReturn(Map.of());

        List<RoomDto> rooms = listRoomsHandler.handle(new ListRoomsQuery(tenantId, viewerId));

        assertThat(rooms).singleElement().satisfies(room -> {
            assertThat(room.name()).isNull();
            assertThat(room.directPartnerId()).isEqualTo(partnerId);
        });
    }

    @Test
    void handle_returns_early_without_rooms() {
        UUID tenantId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        when(participantDirectoryPort.existsActiveTenantMember(tenantId, viewerId)).thenReturn(true);
        when(chatRoomMemberReadRepository.findAllActiveByTenantIdAndUserId(tenantId, viewerId)).thenReturn(List.of());

        assertThat(listRoomsHandler.handle(new ListRoomsQuery(tenantId, viewerId))).isEmpty();

        verifyNoInteractions(messageReadRepository);
        verifyNoMoreInteractions(chatRoomMemberReadRepository, participantDirectoryPort);
    }

    private void givenRooms(UUID tenantId, UUID viewerId, Instant joinedAt, List<ChatRoomState> rooms) {
        List<UUID> roomIds = rooms.stream().map(ChatRoomState::id).toList();
        when(participantDirectoryPort.existsActiveTenantMember(tenantId, viewerId)).thenReturn(true);
        when(chatRoomMemberReadRepository.findAllActiveByTenantIdAndUserId(tenantId, viewerId))
                .thenReturn(roomIds.stream().map(id -> membership(tenantId, id, viewerId, joinedAt)).toList());
        when(chatRoomReadRepository.findAllByTenantIdAndIds(tenantId, roomIds)).thenReturn(rooms);
    }

    private static MessageState lastMessage(ChatRoomState room, String content, MessageStatus status) {
        return new MessageState(
                room.lastMessageId(),
                room.tenantId(),
                room.id(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                room.lastMessageSequence(),
                MessageType.USER,
                content,
                status,
                null,
                room.lastMessageAt(),
                room.lastMessageAt(),
                status == MessageStatus.DELETED ? room.lastMessageAt() : null,
                0L
        );
    }

    private static ChatRoomMemberState leftMembership(UUID tenantId, UUID roomId, UUID userId, Instant joinedAt) {
        return new ChatRoomMemberState(
                UUID.randomUUID(),
                tenantId,
                roomId,
                userId,
                null,
                0L,
                null,
                joinedAt,
                joinedAt.plusSeconds(1),
                joinedAt,
                joinedAt,
                0L
        );
    }

    private static ChatRoomMemberState membership(UUID tenantId, UUID roomId, UUID userId, Instant joinedAt) {
        return new ChatRoomMemberState(
                UUID.randomUUID(),
                tenantId,
                roomId,
                userId,
                null,
                0L,
                null,
                joinedAt,
                null,
                joinedAt,
                joinedAt,
                0L
        );
    }

    private static ChatRoomState room(UUID tenantId, UUID roomId, String name, long lastMessageSequence, Instant lastMessageAt) {
        return room(tenantId, roomId, RoomType.GROUP, name, lastMessageSequence, lastMessageAt);
    }

    private static ChatRoomState room(UUID tenantId, UUID roomId, RoomType type, String name, Instant lastMessageAt) {
        return room(tenantId, roomId, type, name, 1L, lastMessageAt);
    }

    private static ChatRoomState room(
            UUID tenantId,
            UUID roomId,
            RoomType type,
            String name,
            long lastMessageSequence,
            Instant lastMessageAt
    ) {
        return new ChatRoomState(
                roomId,
                type,
                name,
                UUID.randomUUID(),
                tenantId,
                null,
                RoomStatus.ACTIVE,
                null,
                UUID.randomUUID(),
                lastMessageSequence,
                lastMessageAt,
                lastMessageAt.minusSeconds(60),
                lastMessageAt,
                null,
                0L
        );
    }
}
