package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.messenger.domain.model.vo.MessageContent;
import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.messenger.application.command.input.SendReplyCommand;
import com.polarishb.pabal.messenger.application.command.output.SendMessageResult;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.application.service.MessageSendSupport;
import com.polarishb.pabal.messenger.application.service.MessageSender;
import com.polarishb.pabal.messenger.domain.model.Message;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SendReplyCommandHandler implements CommandHandler<SendReplyCommand, SendMessageResult> {

    private final MessageSender messageSender;
    private final MessageSendSupport messageSendSupport;
    private final ClockPort clockPort;

    @Override
    public SendMessageResult handle(SendReplyCommand command) {
        return messageSender.send(command, () -> newReply(command));
    }

    private Message newReply(SendReplyCommand command) {
        messageSendSupport.validateReplyTarget(
                messageSendSupport.loadReplyTarget(command.tenantId(), command.replyToMessageId()),
                command.chatRoomId()
        );
        return Message.createReply(
                command.tenantId(),
                command.chatRoomId(),
                command.senderId(),
                command.clientMessageId(),
                command.replyToMessageId(),
                MessageContent.written(command.content(), !command.fileIds().isEmpty()),
                clockPort.now()
        );
    }
}
