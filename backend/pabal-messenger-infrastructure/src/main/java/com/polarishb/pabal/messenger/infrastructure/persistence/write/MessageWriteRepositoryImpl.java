package com.polarishb.pabal.messenger.infrastructure.persistence.write;

import com.polarishb.pabal.messenger.contract.persistence.message.MessagePersistenceMapper;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.contract.persistence.message.PersistedMessage;
import com.polarishb.pabal.messenger.domain.exception.DuplicateMessageException;
import com.polarishb.pabal.messenger.domain.model.Message;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageWriteRepository;
import com.polarishb.pabal.messenger.infrastructure.persistence.jpa.entity.MessageEntity;
import com.polarishb.pabal.messenger.infrastructure.persistence.jpa.write.MessageWriteJpaRepository;
import com.polarishb.pabal.persistence.jpa.ConstraintViolations;
import com.polarishb.pabal.persistence.jpa.OptimisticLocks;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
public class MessageWriteRepositoryImpl implements MessageWriteRepository {

    private static final String CLIENT_MESSAGE_UNIQUE_CONSTRAINT = "uq_message_client_id";

    private final MessageWriteJpaRepository jpaRepository;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public MessageState append(PersistedMessage persistedMessage) {
        MessageState state = persistedMessage.state();
        try {
            MessageEntity saved = jpaRepository.saveAndFlush(MessageEntity.fromNewState(state));
            return saved.toState();
        } catch (DataIntegrityViolationException e) {
            throw translateAppendViolation(state, e);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public MessageState update(PersistedMessage persistedMessage) {
        MessageState currentState = persistedMessage.state();
        Message message = persistedMessage.message();

        MessageEntity entity = jpaRepository.findByTenantIdAndId(
                currentState.tenantId(),
                currentState.id()
        ).orElseThrow(() -> new EntityNotFoundException("Message not found"));

        OptimisticLocks.requireVersion(MessageEntity.class, currentState.id(), entity.getVersion(), currentState.version());

        MessageState nextState = MessagePersistenceMapper.toState(
                message,
                currentState.version()
        );

        entity.apply(nextState);
        jpaRepository.flush();

        return entity.toState();
    }

    private RuntimeException translateAppendViolation(MessageState state, DataIntegrityViolationException cause) {
        if (ConstraintViolations.isCausedBy(cause, CLIENT_MESSAGE_UNIQUE_CONSTRAINT)) {
            return new DuplicateMessageException(
                    state.chatRoomId(),
                    state.senderId(),
                    state.clientMessageId(),
                    cause
            );
        }
        return cause;
    }
}
