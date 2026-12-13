package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.messenger.application.command.input.CreateGroupRoomCommand;
import com.polarishb.pabal.messenger.application.command.output.CreateRoomResult;
import com.polarishb.pabal.messenger.application.port.out.identity.RoomParticipantDirectoryPort;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.application.service.ChatRoomCreationSupport;
import com.polarishb.pabal.messenger.application.service.RoomParticipantPolicy;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomState;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import com.polarishb.pabal.messenger.domain.exception.RoomParticipantNotInvitableException;
import com.polarishb.pabal.messenger.domain.model.ChatRoom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreateGroupRoomCommandHandlerTest {

    @Mock
    private ChatRoomCreationSupport creationSupport;

    @Mock
    private ClockPort clockPort;

    @Mock
    private RoomParticipantPolicy participantPolicy;

    @Mock
    private RoomParticipantDirectoryPort participantDirectoryPort;

    @InjectMocks
    private CreateGroupRoomCommandHandler handler;

    @Test
    void handle_leaves_room_unnamed_and_returns_member_names_when_room_name_is_omitted() {
        UUID tenantId = uuid(100);
        UUID requesterId = uuid(1);
        List<UUID> participantIds = List.of(uuid(2), uuid(3));
        UUID chatRoomId = uuid(200);
        Instant now = Instant.parse("2026-04-02T12:00:00Z");

        when(participantPolicy.validateGroupParticipants(tenantId, requesterId, participantIds))
                .thenReturn(participantIds);
        when(clockPort.now()).thenReturn(now);
        when(creationSupport.saveRoom(any(ChatRoom.class)))
                .thenAnswer(invocation -> persistedRoom(invocation.getArgument(0), chatRoomId));

        when(participantDirectoryPort.findDisplayNames(tenantId, Set.copyOf(participantIds)))
                .thenReturn(Map.of(uuid(2), "나래", uuid(3), "가온"));

        CreateRoomResult result = handler.handle(new CreateGroupRoomCommand(
                tenantId,
                requesterId,
                participantIds,
                null
        ));

        assertThat(result.roomName()).isEqualTo("가온, 나래");

        ArgumentCaptor<ChatRoom> roomCaptor = ArgumentCaptor.forClass(ChatRoom.class);
        verify(creationSupport).saveRoom(roomCaptor.capture());
        assertThat(roomCaptor.getValue().getName().valueOrNull()).isNull();

        verify(creationSupport).addMembers(
                tenantId,
                chatRoomId,
                requesterId,
                participantIds,
                now,
                0L
        );
    }

    @Test
    void handle_rejects_uninvitable_participant_before_creating_room() {
        UUID tenantId = uuid(100);
        UUID requesterId = uuid(1);
        List<UUID> participantIds = List.of(uuid(2));
        CreateGroupRoomCommand command = new CreateGroupRoomCommand(
                tenantId,
                requesterId,
                participantIds,
                null
        );

        doThrow(new RoomParticipantNotInvitableException(tenantId, null, Set.copyOf(participantIds)))
                .when(participantPolicy)
                .validateGroupParticipants(tenantId, requesterId, participantIds);

        assertThatThrownBy(() -> handler.handle(command))
                .isInstanceOf(RoomParticipantNotInvitableException.class);

        verify(participantPolicy).validateGroupParticipants(tenantId, requesterId, participantIds);
        verifyNoInteractions(clockPort, creationSupport);
    }

    private PersistedChatRoom persistedRoom(ChatRoom room, UUID chatRoomId) {
        ChatRoomState state = new ChatRoomState(
                chatRoomId,
                room.getType(),
                room.getName().valueOrNull(),
                room.getCreatedBy(),
                room.getTenantId(),
                room.getChannelSettings(),
                room.getStatus(),
                room.getScheduledDeletionAt(),
                room.getLastMessageId(),
                room.getLastMessageSequence(),
                room.getLastMessageAt(),
                room.getCreatedAt(),
                room.getUpdatedAt(),
                null,
                0L
        );
        return new PersistedChatRoom(room, state);
    }

    private UUID uuid(int value) {
        return UUID.fromString("%08d-0000-0000-0000-000000000000".formatted(value));
    }
}
