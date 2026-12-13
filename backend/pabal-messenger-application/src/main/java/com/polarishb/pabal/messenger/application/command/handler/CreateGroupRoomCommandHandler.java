package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.messenger.application.command.input.CreateGroupRoomCommand;
import com.polarishb.pabal.messenger.application.command.output.CreateRoomResult;
import com.polarishb.pabal.messenger.application.port.out.identity.RoomParticipantDirectoryPort;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.application.service.ChatRoomCreationSupport;
import com.polarishb.pabal.messenger.application.service.RoomParticipantPolicy;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import com.polarishb.pabal.messenger.domain.model.ChatRoom;
import com.polarishb.pabal.messenger.domain.policy.RoomNameFormatter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class CreateGroupRoomCommandHandler implements CommandHandler<CreateGroupRoomCommand, CreateRoomResult> {

    private final ChatRoomCreationSupport creationSupport;
    private final ClockPort clockPort;
    private final RoomParticipantPolicy participantPolicy;
    private final RoomParticipantDirectoryPort participantDirectoryPort;

    @Override
    @Transactional
    public CreateRoomResult handle(CreateGroupRoomCommand command) {
        List<UUID> participantIds = participantPolicy.validateGroupParticipants(
                command.tenantId(),
                command.requesterId(),
                command.participantIds()
        );

        Instant now = clockPort.now();

        ChatRoom chatRoom = ChatRoom.createGroup(
                command.roomName(),
                command.requesterId(),
                command.tenantId(),
                now
        );

        PersistedChatRoom saved = creationSupport.saveRoom(chatRoom);

        creationSupport.addMembers(
                command.tenantId(),
                saved.state().id(),
                command.requesterId(),
                participantIds,
                now,
                saved.state().lastMessageSequenceOrZero()
        );

        String roomName = saved.state().name() != null
                ? saved.state().name()
                : RoomNameFormatter.formatMemberNames(
                        participantDirectoryPort.findDisplayNames(command.tenantId(), Set.copyOf(participantIds)).values()
                );

        return new CreateRoomResult(saved.state().id(), roomName);
    }
}
