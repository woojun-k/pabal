package com.polarishb.pabal.messenger.infrastructure.persistence.write;

import com.polarishb.pabal.messenger.contract.persistence.directchatmapping.DirectChatMappingPersistenceMapper;
import com.polarishb.pabal.messenger.contract.persistence.directchatmapping.DirectChatMappingState;
import com.polarishb.pabal.messenger.contract.persistence.directchatmapping.PersistedDirectChatMapping;
import com.polarishb.pabal.messenger.domain.exception.DuplicateDirectChatMappingException;
import com.polarishb.pabal.messenger.domain.model.DirectChatMapping;
import com.polarishb.pabal.messenger.application.port.out.persistence.DirectChatMappingWriteRepository;
import com.polarishb.pabal.messenger.infrastructure.persistence.jpa.entity.DirectChatMappingEntity;
import com.polarishb.pabal.messenger.infrastructure.persistence.jpa.write.DirectChatMappingWriteJpaRepository;
import com.polarishb.pabal.persistence.jpa.OptimisticLocks;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
public class DirectChatMappingWriteRepositoryImpl implements DirectChatMappingWriteRepository {

    private final DirectChatMappingWriteJpaRepository jpaRepository;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public PersistedDirectChatMapping append(PersistedDirectChatMapping persistedMapping) {
        DirectChatMappingState state = persistedMapping.state();
        try {
            DirectChatMappingEntity saved = jpaRepository.save(DirectChatMappingEntity.fromNewState(state));
            return DirectChatMappingPersistenceMapper.toPersisted(saved.toState());
        } catch (DataIntegrityViolationException e) {
            throw duplicateDirectMapping(e);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public PersistedDirectChatMapping update(PersistedDirectChatMapping persistedMapping) {
        DirectChatMappingState currentState = persistedMapping.state();
        DirectChatMapping mapping = persistedMapping.mapping();

        DirectChatMappingEntity entity = jpaRepository.findByTenantIdAndId(
                currentState.tenantId(),
                currentState.id()
        )
                .orElseThrow(() -> new EntityNotFoundException("DirectChatMapping not found"));

        OptimisticLocks.requireVersion(DirectChatMappingEntity.class, currentState.id(), entity.getVersion(), currentState.version());

        DirectChatMappingState nextState = DirectChatMappingPersistenceMapper.toState(
                mapping,
                currentState.version()
        );

        entity.apply(nextState);
        jpaRepository.flush();

        return DirectChatMappingPersistenceMapper.toPersisted(entity.toState());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void flush() {
        try {
            jpaRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw duplicateDirectMapping(e);
        }
    }

    private DuplicateDirectChatMappingException duplicateDirectMapping(DataIntegrityViolationException cause) {
        return new DuplicateDirectChatMappingException(cause.getMessage(), cause);
    }
}
