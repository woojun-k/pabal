package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.common.event.DomainEventPublisher;
import com.polarishb.pabal.messenger.application.command.input.JoinRoomCommand;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.application.service.ChatRoomAccessSupport;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.ChatRoomMemberPersistenceMapper;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.PersistedChatRoomMember;
import com.polarishb.pabal.messenger.domain.event.MemberJoinedEvent;
import com.polarishb.pabal.messenger.domain.model.ChatRoomMember;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
@RequiredArgsConstructor
public class JoinRoomCommandHandler implements CommandHandler<JoinRoomCommand, Void> {

    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final ChatRoomAccessSupport chatRoomAccessSupport;
    private final DomainEventPublisher eventPublisher;
    private final ClockPort clockPort;

    @Override
    @Transactional
    public Void handle(JoinRoomCommand command) {
        PersistedChatRoom persistedChatRoom = chatRoomAccessSupport.loadJoinableRoom(
                command.tenantId(),
                command.chatRoomId(),
                command.userId()
        );
        Instant now = clockPort.now();

        long baselineSequence = persistedChatRoom.state().lastMessageSequenceOrZero();

        PersistedChatRoomMember persistedMember = chatRoomMemberRepository
                .findByTenantIdAndChatRoomIdAndUserId(command.tenantId(), command.chatRoomId(), command.userId())
                .map(existing -> chatRoomMemberRepository.update(
                        existing.withMember(existing.member().rejoin(now, baselineSequence))
                ))
                .orElseGet(() -> chatRoomMemberRepository.append(
                        ChatRoomMemberPersistenceMapper.toDraft(ChatRoomMember.join(
                                command.tenantId(),
                                command.chatRoomId(),
                                command.userId(),
                                now,
                                baselineSequence
                        ))
                ));

        eventPublisher.publishAfterCommit(
            new MemberJoinedEvent(
                command.tenantId(),
                command.chatRoomId(),
                command.userId(),
                baselineSequence,
                persistedMember.state().joinedAt(),
                persistedMember.state().version()
            )
        );

        return null;
    }
}
