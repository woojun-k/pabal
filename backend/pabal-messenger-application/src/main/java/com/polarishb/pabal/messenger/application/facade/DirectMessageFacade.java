package com.polarishb.pabal.messenger.application.facade;

import java.util.List;
import com.polarishb.pabal.messenger.application.command.handler.GetOrCreateDirectRoomCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.SendMessageCommandHandler;
import com.polarishb.pabal.messenger.application.command.input.GetOrCreateDirectRoomCommand;
import com.polarishb.pabal.messenger.application.command.input.SendMessageCommand;
import com.polarishb.pabal.messenger.application.command.output.SendMessageResult;
import com.polarishb.pabal.messenger.application.service.RetryingTransaction;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * 상대에게 메시지를 보내는 입력을 받아, 방을 여는 handler와 메시지를 보내는 handler를 transaction 하나로 엮는다.
 * 보내지 못하면 방도 남지 않으므로 상대에게 빈 방이 생기지 않는다.
 */
@Component
@RequiredArgsConstructor
public class DirectMessageFacade {

    private final GetOrCreateDirectRoomCommandHandler getOrCreateDirectRoom;
    private final SendMessageCommandHandler sendMessage;
    private final RetryingTransaction transaction;

    public SendMessageResult send(
            GetOrCreateDirectRoomCommand room,
            UUID clientMessageId,
            String content,
            List<UUID> fileIds
    ) {
        return transaction.execute(() -> sendMessage.handle(new SendMessageCommand(
                room.tenantId(),
                room.requesterId(),
                getOrCreateDirectRoom.handle(room).chatRoomId(),
                clientMessageId,
                content,
                fileIds
        )));
    }
}
