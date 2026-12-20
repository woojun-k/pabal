package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.messenger.domain.model.vo.MessageContent;
import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.messenger.application.command.input.SendMessageCommand;
import com.polarishb.pabal.messenger.application.command.output.SendMessageResult;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.application.service.MessageSender;
import com.polarishb.pabal.messenger.domain.model.Message;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SendMessageCommandHandler implements CommandHandler<SendMessageCommand, SendMessageResult> {

    private final MessageSender messageSender;
    private final ClockPort clockPort;

    @Override
    public SendMessageResult handle(SendMessageCommand command) {
        return messageSender.send(command, () -> Message.create(
                command.tenantId(),
                command.chatRoomId(),
                command.senderId(),
                command.clientMessageId(),
                MessageContent.written(command.content(), !command.fileIds().isEmpty()),
                clockPort.now()
        ));
    }
}
