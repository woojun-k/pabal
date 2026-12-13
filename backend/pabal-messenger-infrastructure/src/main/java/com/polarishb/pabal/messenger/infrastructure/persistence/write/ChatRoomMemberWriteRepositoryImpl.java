package com.polarishb.pabal.messenger.infrastructure.persistence.write;

import com.polarishb.pabal.messenger.contract.persistence.chatroommember.ChatRoomMemberPersistenceMapper;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.ChatRoomMemberState;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.PersistedChatRoomMember;
import com.polarishb.pabal.messenger.domain.model.ChatRoomMember;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberWriteRepository;
import com.polarishb.pabal.messenger.infrastructure.persistence.jpa.entity.ChatRoomMemberEntity;
import com.polarishb.pabal.messenger.infrastructure.persistence.jpa.write.ChatRoomMemberWriteJpaRepository;
import com.polarishb.pabal.persistence.jpa.OptimisticLocks;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class ChatRoomMemberWriteRepositoryImpl implements ChatRoomMemberWriteRepository {

    private final ChatRoomMemberWriteJpaRepository jpaRepository;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public PersistedChatRoomMember append(PersistedChatRoomMember persistedMember) {
        ChatRoomMemberState state = persistedMember.state();
        ChatRoomMemberEntity saved = jpaRepository.save(ChatRoomMemberEntity.fromNewState(state));
        return ChatRoomMemberPersistenceMapper.toPersisted(saved.toState());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<PersistedChatRoomMember> appendAll(List<PersistedChatRoomMember> members) {
        List<ChatRoomMemberEntity> entities = members.stream()
                .map(m -> ChatRoomMemberEntity.fromNewState(m.state()))
                .toList();

        List<ChatRoomMemberEntity> saved = jpaRepository.saveAll(entities);

        return saved.stream()
                .map(e -> ChatRoomMemberPersistenceMapper.toPersisted(e.toState()))
                .toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public PersistedChatRoomMember update(PersistedChatRoomMember persistedMember) {
        ChatRoomMemberState currentState = persistedMember.state();
        ChatRoomMember member = persistedMember.member();

        ChatRoomMemberEntity entity = jpaRepository.findByTenantIdAndId(
                currentState.tenantId(),
                currentState.id()
        )
                .orElseThrow(() -> new EntityNotFoundException("ChatRoomMember not found"));

        OptimisticLocks.requireVersion(ChatRoomMemberEntity.class, currentState.id(), entity.getVersion(), currentState.version());

        ChatRoomMemberState nextState = ChatRoomMemberPersistenceMapper.toState(
                member,
                currentState.version()
        );

        entity.apply(nextState);
        jpaRepository.flush();

        return ChatRoomMemberPersistenceMapper.toPersisted(entity.toState());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean lockActiveMember(UUID tenantId, UUID chatRoomId, UUID userId) {
        return jpaRepository.lockActiveMember(tenantId, chatRoomId, userId).isPresent();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockForUpdate(UUID tenantId, UUID chatRoomId, UUID userId) {
        jpaRepository.lockForUpdate(tenantId, chatRoomId, userId);
    }
}
