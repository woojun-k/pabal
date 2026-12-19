package com.polarishb.pabal.messenger.infrastructure.persistence.write;

import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomPersistenceMapper;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomState;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import com.polarishb.pabal.messenger.domain.exception.DuplicateChannelNameException;
import com.polarishb.pabal.messenger.domain.model.ChatRoom;
import com.polarishb.pabal.messenger.domain.model.type.RoomType;
import com.polarishb.pabal.messenger.domain.model.vo.ChannelName;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomWriteRepository;
import com.polarishb.pabal.messenger.infrastructure.persistence.jpa.entity.ChatRoomEntity;
import com.polarishb.pabal.messenger.infrastructure.persistence.jpa.write.ChatRoomWriteJpaRepository;
import com.polarishb.pabal.persistence.jpa.ConstraintViolations;
import com.polarishb.pabal.persistence.jpa.OptimisticLocks;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class ChatRoomWriteRepositoryImpl implements ChatRoomWriteRepository {

    private static final String CHANNEL_NAME_UNIQUE_CONSTRAINT = "uq_chat_room_channel_name_alive";

    private final ChatRoomWriteJpaRepository jpaRepository;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public PersistedChatRoom append(PersistedChatRoom persistedChatRoom) {
        ChatRoomState state = persistedChatRoom.state();
        try {
            ChatRoomEntity saved = jpaRepository.saveAndFlush(ChatRoomEntity.fromNewState(state));
            return ChatRoomPersistenceMapper.toPersisted(saved.toState());
        } catch (DataIntegrityViolationException e) {
            throw translateAppendViolation(state, e);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public PersistedChatRoom update(PersistedChatRoom persistedChatRoom) {
        ChatRoomState currentState = persistedChatRoom.state();
        ChatRoom chatRoom = persistedChatRoom.chatRoom();

        ChatRoomEntity entity = jpaRepository.findByTenantIdAndId(
                currentState.tenantId(),
                currentState.id()
        )
                .orElseThrow(() -> new EntityNotFoundException("ChatRoom not found"));

        OptimisticLocks.requireVersion(ChatRoomEntity.class, currentState.id(), entity.getVersion(), currentState.version());

        ChatRoomState nextState = ChatRoomPersistenceMapper.toState(
                chatRoom,
                currentState.version()
        );

        entity.apply(nextState);
        jpaRepository.flush();

        return ChatRoomPersistenceMapper.toPersisted(entity.toState());
    }

    @Override
    public List<UUID> findIdsDueForDeletion(Instant now, int limit) {
        return jpaRepository.findIdsDueForDeletion(now, limit);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<PersistedChatRoom> lockDueForDeletion(UUID id, Instant now) {
        return jpaRepository.lockDueForDeletion(id, now)
                .map(ChatRoomEntity::toState)
                .map(ChatRoomPersistenceMapper::toPersisted);
    }

    private RuntimeException translateAppendViolation(ChatRoomState state, DataIntegrityViolationException cause) {
        if (state.type() == RoomType.CHANNEL && ConstraintViolations.isCausedBy(cause, CHANNEL_NAME_UNIQUE_CONSTRAINT)) {
            return new DuplicateChannelNameException(
                    state.channelSettings() == null ? null : state.channelSettings().workspaceId(),
                    state.name() == null ? null : new ChannelName(state.name())
            );
        }
        return cause;
    }
}
