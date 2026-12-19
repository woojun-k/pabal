package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.messenger.application.command.input.GetOrCreateDirectRoomCommand;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.DirectChatMappingRepository;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomState;
import com.polarishb.pabal.messenger.contract.persistence.directchatmapping.DirectChatMappingPersistenceMapper;
import com.polarishb.pabal.messenger.domain.exception.ChatRoomNotFoundException;
import com.polarishb.pabal.messenger.domain.model.ChatRoom;
import com.polarishb.pabal.messenger.domain.model.DirectChatMapping;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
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

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public UUID create(GetOrCreateDirectRoomCommand command) {
        UUID participantId = participantPolicy.validateDirectParticipant(
                command.tenantId(),
                command.requesterId(),
                command.participantId()
        );

        Instant now = clockPort.now();

        ChatRoom chatRoom = ChatRoom.createDirect(
                command.requesterId(),
                command.tenantId(),
                now
        );
        UUID chatRoomId = creationSupport.create(chatRoom, List.of(participantId)).state().id();

        DirectChatMapping mapping = DirectChatMapping.create(
                command.tenantId(),
                chatRoomId,
                command.requesterId(),
                participantId,
                now
        );

        directChatMappingRepository.append(DirectChatMappingPersistenceMapper.toDraft(mapping));
        directChatMappingRepository.flush();

        return chatRoomId;
    }

    @Transactional
    public void rejoinIfLeft(UUID tenantId, UUID chatRoomId, UUID userId) {
        ChatRoomState room = chatRoomRepository.findByTenantIdAndId(tenantId, chatRoomId)
                .orElseThrow(() -> new ChatRoomNotFoundException(chatRoomId))
                .state();
        roomMembership.rejoinIfLeft(room, userId);
    }
}
