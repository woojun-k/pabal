package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.messenger.contract.persistence.message.MessageFileState;
import java.util.List;
import com.polarishb.pabal.common.event.DomainEventPublisher;
import com.polarishb.pabal.common.util.UuidV7;
import com.polarishb.pabal.messenger.application.command.SendableCommand;
import com.polarishb.pabal.messenger.application.command.output.SendMessageResult;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberWriteRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageReadRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageWriteRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomSequenceRepository;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import com.polarishb.pabal.messenger.contract.persistence.message.MessagePersistenceMapper;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.domain.event.MessageSentEvent;
import com.polarishb.pabal.messenger.domain.exception.InvalidReplyTargetException;
import com.polarishb.pabal.messenger.domain.exception.MemberNotActiveException;
import com.polarishb.pabal.messenger.domain.exception.MessageNotFoundException;
import com.polarishb.pabal.messenger.domain.model.Message;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class MessageSendSupport {

    private final MessageReadRepository messageReadRepository;
    private final MessageWriteRepository messageWriteRepository;
    private final MessageAttachmentSupport messageAttachmentSupport;
    private final ChatRoomSequenceRepository chatRoomSequenceRepository;
    private final ChatRoomMemberWriteRepository chatRoomMemberWriteRepository;
    private final DomainEventPublisher eventPublisher;

    public MessageState loadReplyTarget(UUID tenantId, UUID replyToMessageId) {
        return messageReadRepository.findByTenantIdAndId(tenantId, replyToMessageId)
                .orElseThrow(() -> new MessageNotFoundException(replyToMessageId));
    }

    public void validateReplyTarget(MessageState replyTarget, UUID chatRoomId) {
        if (!replyTarget.chatRoomId().equals(chatRoomId)) {
            throw new InvalidReplyTargetException(replyTarget.id(), chatRoomId);
        }
    }

    public Optional<MessageState> findDuplicate(SendableCommand command) {
        return messageReadRepository.findByTenantIdAndChatRoomIdAndSenderIdAndClientMessageId(
                command.tenantId(),
                command.chatRoomId(),
                command.senderId(),
                command.clientMessageId()
        );
    }

    @Transactional
    public MessageState send(PersistedChatRoom persistedChatRoom, Message message, List<UUID> fileIds) {
        if (!chatRoomMemberWriteRepository.lockActiveMember(
                message.getTenantId(),
                message.getChatRoomId(),
                message.getSenderId()
        )) {
            throw new MemberNotActiveException(message.getSenderId());
        }

        // 여기서 잠근 방 행은 커밋할 때 풀린다. 같은 방의 전송이 줄을 서는 구간이므로 이 뒤에는 쓰기만 둔다.
        Message identified = message.assignId(UuidV7.monotonic());
        long sequence = chatRoomSequenceRepository.appendMessageSequence(
                persistedChatRoom.state().tenantId(),
                persistedChatRoom.state().id(),
                identified.getId(),
                identified.getCreatedAt()
        );
        MessageState saved = messageWriteRepository.append(
                MessagePersistenceMapper.toDraft(identified.assignSequence(sequence))
        );

        messageAttachmentSupport.syncImages(saved);
        List<MessageFileState> files = messageAttachmentSupport.attachFiles(saved, fileIds);

        eventPublisher.publish(
                new MessageSentEvent(
                        saved.tenantId(),
                        saved.id(),
                        saved.chatRoomId(),
                        saved.senderId(),
                        saved.clientMessageId(),
                        saved.replyToMessageId(),
                        saved.sequence(),
                        saved.content(),
                        files.stream()
                                .map(file -> new MessageSentEvent.File(
                                        file.id(), file.name(), file.contentType(), file.size()
                                ))
                                .toList(),
                        saved.createdAt(),
                        saved.version()
                )
        );

        return saved;
    }

    public SendMessageResult toDuplicateResult(MessageState message) {
        return toResult(message, true);
    }

    public SendMessageResult toSentResult(MessageState message) {
        return toResult(message, false);
    }

    private SendMessageResult toResult(MessageState message, boolean duplicated) {
        return new SendMessageResult(
                message.chatRoomId(),
                message.id(),
                message.sequence(),
                message.clientMessageId(),
                message.createdAt(),
                duplicated
        );
    }
}
