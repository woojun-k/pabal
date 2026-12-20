package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.messenger.application.service.MessageAttachmentSupport;
import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.common.event.DomainEventPublisher;
import com.polarishb.pabal.messenger.application.command.input.DeleteMessageCommand;
import com.polarishb.pabal.messenger.application.command.output.DeleteMessageResult;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.application.service.ChatRoomAccessSupport;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.contract.persistence.message.PersistedMessage;
import com.polarishb.pabal.messenger.domain.event.MessageDeletedEvent;
import com.polarishb.pabal.messenger.domain.exception.MessageDeleteForbiddenException;
import com.polarishb.pabal.messenger.domain.exception.MessageNotFoundException;
import com.polarishb.pabal.messenger.domain.model.Message;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class DeleteMessageCommandHandler implements CommandHandler<DeleteMessageCommand, DeleteMessageResult> {

    private final MessageRepository messageRepository;
    private final MessageAttachmentSupport messageAttachmentSupport;
    private final DomainEventPublisher eventPublisher;
    private final ClockPort clockPort;
    private final ChatRoomAccessSupport chatRoomAccessSupport;

    @Override
    @Transactional
    public DeleteMessageResult handle(DeleteMessageCommand command) {

        PersistedMessage persisted = messageRepository
                .findByTenantIdAndChatRoomIdAndId(command.tenantId(), command.chatRoomId(), command.messageId())
                .orElseThrow(() -> new MessageNotFoundException(command.messageId()));

        Message message = persisted.message();

        if (!message.getSenderId().equals(command.requesterId())) {
            throw new MessageDeleteForbiddenException(
                    command.requesterId(),
                    message.getSenderId()
            );
        }

        chatRoomAccessSupport.loadSendableActiveMember(
                command.tenantId(),
                command.chatRoomId(),
                command.requesterId()
        );

        Message deleted = message.delete(clockPort.now());

        MessageState updated = messageRepository.update(persisted.withMessage(deleted));
        messageAttachmentSupport.deleteAll(updated);

        eventPublisher.publish(
                new MessageDeletedEvent(
                        command.tenantId(),
                        updated.id(),
                        updated.chatRoomId(),
                        updated.senderId(),
                        updated.sequence(),
                        updated.deletedAt(),
                        updated.version()
                )
        );

        return new DeleteMessageResult(
                updated.id(),
                updated.sequence(),
                updated.deletedAt()
        );
    }
}
