package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.messenger.application.command.input.JoinRoomCommand;
import com.polarishb.pabal.messenger.application.service.ChatRoomAccessSupport;
import com.polarishb.pabal.messenger.application.service.RoomMembership;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class JoinRoomCommandHandler implements CommandHandler<JoinRoomCommand, Void> {

    private final ChatRoomAccessSupport chatRoomAccessSupport;
    private final RoomMembership roomMembership;

    @Override
    @Transactional
    public Void handle(JoinRoomCommand command) {
        PersistedChatRoom persistedChatRoom = chatRoomAccessSupport.loadJoinableRoom(
                command.tenantId(),
                command.chatRoomId(),
                command.userId()
        );
        roomMembership.join(persistedChatRoom.state(), command.userId());
        return null;
    }
}
