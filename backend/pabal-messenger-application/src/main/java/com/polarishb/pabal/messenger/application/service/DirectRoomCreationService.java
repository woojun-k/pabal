package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.common.event.DomainEventPublisher;
import com.polarishb.pabal.messenger.application.command.input.GetOrCreateDirectRoomCommand;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomPersistenceMapper;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.ChatRoomMemberPersistenceMapper;
import com.polarishb.pabal.messenger.contract.persistence.directchatmapping.DirectChatMappingPersistenceMapper;
import com.polarishb.pabal.messenger.domain.event.MembersAddedEvent;
import com.polarishb.pabal.messenger.domain.model.ChatRoom;
import com.polarishb.pabal.messenger.domain.model.ChatRoomMember;
import com.polarishb.pabal.messenger.domain.model.DirectChatMapping;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.DirectChatMappingRepository;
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
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final ClockPort clockPort;
    private final RoomParticipantPolicy participantPolicy;
    private final DomainEventPublisher eventPublisher;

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
        PersistedChatRoom savedRoom = chatRoomRepository.append(ChatRoomPersistenceMapper.toDraft(chatRoom));

        UUID chatRoomId = savedRoom.state().id();
        long initialLastReadSequence = savedRoom.state().lastMessageSequenceOrZero();

        ChatRoomMember member1 = ChatRoomMember.join(
                command.tenantId(),
                chatRoomId,
                command.requesterId(),
                now,
                initialLastReadSequence
        );
        ChatRoomMember member2 = ChatRoomMember.join(
                command.tenantId(),
                chatRoomId,
                participantId,
                now,
                initialLastReadSequence
        );

        chatRoomMemberRepository.append(ChatRoomMemberPersistenceMapper.toDraft(member1));
        chatRoomMemberRepository.append(ChatRoomMemberPersistenceMapper.toDraft(member2));

        DirectChatMapping mapping = DirectChatMapping.create(
                command.tenantId(),
                chatRoomId,
                command.requesterId(),
                participantId,
                now
        );

        directChatMappingRepository.append(DirectChatMappingPersistenceMapper.toDraft(mapping));
        directChatMappingRepository.flush();

        eventPublisher.publish(new MembersAddedEvent(
                command.tenantId(),
                chatRoomId,
                List.of(command.requesterId(), participantId),
                now
        ));

        return chatRoomId;
    }
}
