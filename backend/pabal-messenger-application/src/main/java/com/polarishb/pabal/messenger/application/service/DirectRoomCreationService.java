package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.messenger.application.command.input.GetOrCreateDirectRoomCommand;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.DirectChatMappingRepository;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomState;
import com.polarishb.pabal.messenger.contract.persistence.directchatmapping.DirectChatMappingPersistenceMapper;
import com.polarishb.pabal.messenger.domain.exception.ChatRoomNotFoundException;
import com.polarishb.pabal.messenger.domain.exception.DuplicateDirectChatMappingException;
import com.polarishb.pabal.messenger.domain.model.ChatRoom;
import com.polarishb.pabal.messenger.domain.model.DirectChatMapping;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class DirectRoomCreationService {

    private final DirectChatMappingRepository directChatMappingRepository;
    private final ChatRoomRepository chatRoomRepository;
    private final ChatRoomCreationSupport creationSupport;
    private final RoomMembership roomMembership;
    private final ClockPort clockPort;
    private final RoomParticipantPolicy participantPolicy;

    /**
     * 두 사용자의 방을 찾고, 없으면 만든다. 나간 사용자는 둘 다 다시 참여시킨다.
     *
     * @throws DuplicateDirectChatMappingException 동시에 온 요청이 먼저 만들었을 때. 새 transaction에서 다시 부르면 그 방을 찾는다
     */
    @Transactional
    public UUID open(GetOrCreateDirectRoomCommand command) {
        return directChatMappingRepository
                .findByTenantIdAndUserIds(command.tenantId(), command.requesterId(), command.participantId())
                .map(existing -> {
                    UUID chatRoomId = existing.mapping().getChatRoomId();
                    rejoinIfLeft(command, chatRoomId);
                    return chatRoomId;
                })
                .orElseGet(() -> create(command.tenantId(), command.requesterId(), command.participantId()));
    }

    private UUID create(UUID tenantId, UUID requesterId, UUID participantId) {
        participantPolicy.validateDirectParticipant(tenantId, requesterId, participantId);

        Instant now = clockPort.now();

        ChatRoom chatRoom = ChatRoom.createDirect(
                requesterId,
                tenantId,
                now
        );
        UUID chatRoomId = creationSupport.create(chatRoom, List.of(participantId)).state().id();

        DirectChatMapping mapping = DirectChatMapping.create(
                tenantId,
                chatRoomId,
                requesterId,
                participantId,
                now
        );

        directChatMappingRepository.append(DirectChatMappingPersistenceMapper.toDraft(mapping));
        directChatMappingRepository.flush();

        return chatRoomId;
    }

    private void rejoinIfLeft(GetOrCreateDirectRoomCommand command, UUID chatRoomId) {
        ChatRoomState room = chatRoomRepository.findByTenantIdAndId(command.tenantId(), chatRoomId)
                .orElseThrow(() -> new ChatRoomNotFoundException(chatRoomId))
                .state();
        Set<UUID> participantIds = Set.of(command.requesterId(), command.participantId());
        roomMembership.rejoinIfLeft(room, participantIds, participantIds);
    }
}
