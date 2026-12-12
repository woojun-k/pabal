package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.messenger.application.command.input.DeleteDueRoomsCommand;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomRepository;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.application.service.ChatRoomDeletionSupport;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
@RequiredArgsConstructor
public class DeleteDueRoomsCommandHandler implements CommandHandler<DeleteDueRoomsCommand, Integer> {

    private final ChatRoomRepository chatRoomRepository;
    private final ChatRoomDeletionSupport chatRoomDeletionSupport;
    private final ClockPort clockPort;

    @Override
    @Transactional
    public Integer handle(DeleteDueRoomsCommand command) {
        List<PersistedChatRoom> dueRooms = chatRoomRepository.lockDueForDeletion(clockPort.now(), command.limit());
        dueRooms.forEach(chatRoomDeletionSupport::deleteImmediately);
        return dueRooms.size();
    }
}
