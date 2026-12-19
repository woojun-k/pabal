package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.messenger.application.command.input.LeaveRoomCommand;
import com.polarishb.pabal.messenger.application.service.ChatRoomAccessSupport;
import com.polarishb.pabal.messenger.application.service.RoomMembership;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class LeaveRoomCommandHandler implements CommandHandler<LeaveRoomCommand, Void> {

    private final ChatRoomAccessSupport chatRoomAccessSupport;
    private final RoomMembership roomMembership;

    @Override
    @Transactional
    public Void handle(LeaveRoomCommand command) {

        PersistedChatRoom room = chatRoomAccessSupport.loadLeavableRoom(
                command.tenantId(),
                command.chatRoomId(),
                command.userId()
        );
        roomMembership.leave(room.state(), command.userId());
        return null;
    }
}
