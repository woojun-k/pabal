package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.messenger.application.command.input.DeleteDueRoomsCommand;
import com.polarishb.pabal.messenger.application.command.output.DeleteDueRoomsResult;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomRepository;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.application.service.ChatRoomDeletionSupport;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * 채널마다 별도 transaction으로 삭제한다. 한 채널이 실패해도 나머지는 계속 처리하고, 실패한 채널은 다음 주기에 다시 시도한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DeleteDueRoomsCommandHandler implements CommandHandler<DeleteDueRoomsCommand, DeleteDueRoomsResult> {

    private final ChatRoomRepository chatRoomRepository;
    private final ChatRoomDeletionSupport chatRoomDeletionSupport;
    private final ClockPort clockPort;
    private final TransactionOperations transactions;

    @Override
    public DeleteDueRoomsResult handle(DeleteDueRoomsCommand command) {
        Instant now = clockPort.now();
        int deletedCount = 0;
        int failedCount = 0;
        for (UUID roomId : chatRoomRepository.findIdsDueForDeletion(now, command.limit())) {
            try {
                if (Boolean.TRUE.equals(transactions.execute(status -> deleteIfDue(roomId, now)))) {
                    deletedCount++;
                }
            } catch (RuntimeException ex) {
                failedCount++;
                log.error("Failed to delete due channel: chatRoomId={}", roomId, ex);
            }
        }
        return new DeleteDueRoomsResult(deletedCount, failedCount);
    }

    private boolean deleteIfDue(UUID roomId, Instant now) {
        Optional<PersistedChatRoom> room = chatRoomRepository.lockDueForDeletion(roomId, now);
        room.ifPresent(chatRoomDeletionSupport::deleteImmediately);
        return room.isPresent();
    }
}
