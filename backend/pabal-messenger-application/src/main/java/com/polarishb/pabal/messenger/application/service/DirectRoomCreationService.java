package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.common.event.DomainEventPublisher;
import com.polarishb.pabal.messenger.application.command.input.GetOrCreateDirectRoomCommand;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberWriteRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.DirectChatMappingRepository;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomPersistenceMapper;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.ChatRoomMemberPersistenceMapper;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.PersistedChatRoomMember;
import com.polarishb.pabal.messenger.contract.persistence.directchatmapping.DirectChatMappingPersistenceMapper;
import com.polarishb.pabal.messenger.domain.event.MemberJoinedEvent;
import com.polarishb.pabal.messenger.domain.event.MembersAddedEvent;
import com.polarishb.pabal.messenger.domain.exception.ChatRoomNotFoundException;
import com.polarishb.pabal.messenger.domain.exception.MemberNotInRoomException;
import com.polarishb.pabal.messenger.domain.model.ChatRoom;
import com.polarishb.pabal.messenger.domain.model.ChatRoomMember;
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
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final ChatRoomMemberWriteRepository chatRoomMemberWriteRepository;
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

    /**
     * 1:1 대화방은 직접 참여할 수 없고 같은 두 사용자가 새로 만들 수도 없으므로, 나간 사용자는 다시 열 때 돌아온다.
     */
    @Transactional
    public void rejoinIfLeft(UUID tenantId, UUID chatRoomId, UUID userId) {
        // 여러 탭에서 동시에 열어도 충돌하지 않도록, 참여 상태를 읽기 전에 잠근다.
        chatRoomMemberWriteRepository.lockForUpdate(tenantId, chatRoomId, userId);
        PersistedChatRoomMember member = chatRoomMemberRepository
                .findByTenantIdAndChatRoomIdAndUserId(tenantId, chatRoomId, userId)
                .orElseThrow(() -> new MemberNotInRoomException(userId));
        if (member.member().isActive()) {
            return;
        }

        Instant now = clockPort.now();
        long lastMessageSequence = chatRoomRepository.findByTenantIdAndId(tenantId, chatRoomId)
                .orElseThrow(() -> new ChatRoomNotFoundException(chatRoomId))
                .state()
                .lastMessageSequenceOrZero();
        PersistedChatRoomMember rejoined = chatRoomMemberRepository.update(
                member.withMember(member.member().rejoin(now, lastMessageSequence))
        );

        eventPublisher.publish(new MemberJoinedEvent(
                tenantId,
                chatRoomId,
                userId,
                lastMessageSequence,
                rejoined.state().joinedAt(),
                rejoined.state().version()
        ));
        eventPublisher.publish(new MembersAddedEvent(tenantId, chatRoomId, List.of(userId), now));
    }
}
