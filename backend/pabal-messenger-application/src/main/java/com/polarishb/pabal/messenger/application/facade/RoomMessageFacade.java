package com.polarishb.pabal.messenger.application.facade;

import com.polarishb.pabal.messenger.application.command.SendableCommand;
import com.polarishb.pabal.messenger.application.command.handler.ReturnDirectPartnerCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.SendMessageCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.SendReplyCommandHandler;
import com.polarishb.pabal.messenger.application.command.input.ReturnDirectPartnerCommand;
import com.polarishb.pabal.messenger.application.command.input.SendMessageCommand;
import com.polarishb.pabal.messenger.application.command.input.SendReplyCommand;
import com.polarishb.pabal.messenger.application.command.output.SendMessageResult;
import com.polarishb.pabal.messenger.application.service.RetryingTransaction;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

/**
 * 방에 메시지를 보내는 입력을 받아, 1:1 대화방에서 나간 상대를 다시 참여시키는 handler와
 * 메시지를 보내는 handler를 transaction 하나로 엮는다. 보내지 못하면 상대도 돌아오지 않는다.
 */
@Component
@RequiredArgsConstructor
public class RoomMessageFacade {

    private final ReturnDirectPartnerCommandHandler returnDirectPartner;
    private final SendMessageCommandHandler sendMessage;
    private final SendReplyCommandHandler sendReply;
    private final RetryingTransaction transaction;

    public SendMessageResult send(SendMessageCommand command) {
        return sendToPartner(command, () -> sendMessage.handle(command));
    }

    public SendMessageResult reply(SendReplyCommand command) {
        return sendToPartner(command, () -> sendReply.handle(command));
    }

    private SendMessageResult sendToPartner(SendableCommand command, Supplier<SendMessageResult> send) {
        return transaction.execute(() -> {
            returnDirectPartner.handle(new ReturnDirectPartnerCommand(
                    command.tenantId(),
                    command.chatRoomId(),
                    command.senderId(),
                    command.clientMessageId()
            ));
            return send.get();
        });
    }
}
