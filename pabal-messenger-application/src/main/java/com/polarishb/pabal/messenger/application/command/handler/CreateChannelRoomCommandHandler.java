package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.messenger.application.command.input.CreateChannelRoomCommand;
import com.polarishb.pabal.messenger.application.command.output.CreateRoomResult;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.application.service.ChatRoomAuthorizationService;
import com.polarishb.pabal.messenger.application.service.ChatRoomCreationSupport;
import com.polarishb.pabal.messenger.application.service.RoomParticipantPolicy;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import com.polarishb.pabal.messenger.domain.model.ChatRoom;
import com.polarishb.pabal.messenger.domain.model.vo.ChannelName;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class CreateChannelRoomCommandHandler implements CommandHandler<CreateChannelRoomCommand, CreateRoomResult> {

    private final ChatRoomCreationSupport creationSupport;
    private final ClockPort clockPort;
    private final ChatRoomAuthorizationService authorizationService;
    private final RoomParticipantPolicy participantPolicy;

    @Override
    @Transactional
    public CreateRoomResult handle(CreateChannelRoomCommand command) {
        authorizationService.requireChannelCreation(
                command.tenantId(),
                command.requesterId(),
                command.workspaceId()
        );

        List<UUID> participantIds = participantPolicy.validateChannelParticipants(
                command.tenantId(),
                command.workspaceId(),
                command.requesterId(),
                command.participantIds()
        );

        Instant now = clockPort.now();

        creationSupport.validateChannelNameUniqueness(
                command.tenantId(),
                command.workspaceId(),
                new ChannelName(command.channelName())
        );

        ChatRoom chatRoom = ChatRoom.createChannel(
                command.channelName(),
                command.requesterId(),
                command.tenantId(),
                command.workspaceId(),
                command.isPrivate(),
                command.description(),
                now
        );

        PersistedChatRoom saved = creationSupport.saveRoom(chatRoom);

        creationSupport.addMembers(
                command.tenantId(),
                saved.state().id(),
                command.requesterId(),
                participantIds,
                now,
                saved.state().lastMessageSequence() != null ? saved.state().lastMessageSequence() : 0L
        );

        return new CreateRoomResult(saved.state().id(), saved.state().name());
    }
}
