package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.common.event.DomainEventPublisher;
import com.polarishb.pabal.messenger.application.command.input.SetMessageReactionCommand;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageReactionRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageReadRepository;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.application.service.ChatRoomAccessSupport;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.domain.event.MessageReactionChangedEvent;
import com.polarishb.pabal.messenger.domain.exception.MessageAlreadyDeletedException;
import com.polarishb.pabal.messenger.domain.exception.MessageNotFoundException;
import com.polarishb.pabal.messenger.domain.model.type.MessageStatus;
import com.polarishb.pabal.messenger.domain.model.vo.ReactionEmoji;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
@RequiredArgsConstructor
public class SetMessageReactionCommandHandler implements CommandHandler<SetMessageReactionCommand, Void> {

    private final MessageReadRepository messageReadRepository;
    private final MessageReactionRepository messageReactionRepository;
    private final ChatRoomAccessSupport chatRoomAccessSupport;
    private final DomainEventPublisher eventPublisher;
    private final ClockPort clockPort;

    @Override
    @Transactional
    public Void handle(SetMessageReactionCommand command) {
        ReactionEmoji emoji = new ReactionEmoji(command.emoji());
        chatRoomAccessSupport.loadSendableActiveMember(command.tenantId(), command.chatRoomId(), command.userId());

        MessageState message = messageReadRepository.findByTenantIdAndChatRoomIdAndId(
                command.tenantId(),
                command.chatRoomId(),
                command.messageId()
        ).orElseThrow(() -> new MessageNotFoundException(command.messageId()));
        if (message.status() == MessageStatus.DELETED) {
            throw new MessageAlreadyDeletedException();
        }

        Instant now = clockPort.now();
        boolean changed = command.reacted()
                ? messageReactionRepository.add(message, command.userId(), emoji, now)
                : messageReactionRepository.remove(message, command.userId(), emoji);

        if (changed) {
            eventPublisher.publish(new MessageReactionChangedEvent(
                    command.tenantId(),
                    message.id(),
                    message.chatRoomId(),
                    message.sequence(),
                    command.userId(),
                    emoji.value(),
                    command.reacted(),
                    now,
                    message.version()
            ));
        }
        return null;
    }
}
