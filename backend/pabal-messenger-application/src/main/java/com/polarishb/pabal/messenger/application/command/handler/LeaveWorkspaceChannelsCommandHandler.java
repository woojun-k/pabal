package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.common.event.DomainEventPublisher;
import com.polarishb.pabal.messenger.application.command.input.LeaveWorkspaceChannelsCommand;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberReadRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberWriteRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomReadRepository;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomState;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.PersistedChatRoomMember;
import com.polarishb.pabal.messenger.domain.event.MemberLeftEvent;
import com.polarishb.pabal.messenger.domain.exception.ChatRoomNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * workspace에서 나간 사용자를 그 workspace의 채널에서 내보낸다.
 * 참여 기록을 남겨 두면 다시 workspace에 들어왔을 때 비공개 채널까지 다시 열린다.
 */
@Component
@RequiredArgsConstructor
public class LeaveWorkspaceChannelsCommandHandler implements CommandHandler<LeaveWorkspaceChannelsCommand, Void> {

    private final ChatRoomMemberReadRepository chatRoomMemberReadRepository;
    private final ChatRoomMemberWriteRepository chatRoomMemberWriteRepository;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final ChatRoomReadRepository chatRoomReadRepository;
    private final DomainEventPublisher eventPublisher;
    private final ClockPort clockPort;

    @Override
    @Transactional
    public Void handle(LeaveWorkspaceChannelsCommand command) {
        Instant now = clockPort.now();
        chatRoomMemberReadRepository
                .findActiveChannelIds(command.tenantId(), command.workspaceId(), command.userId())
                .forEach(chatRoomId -> leave(command, chatRoomId, now));
        return null;
    }

    private void leave(LeaveWorkspaceChannelsCommand command, UUID chatRoomId, Instant now) {
        // 같은 시각의 읽음 처리와 충돌하지 않도록 멤버를 읽기 전에 잠근다.
        chatRoomMemberWriteRepository.lockForUpdate(command.tenantId(), chatRoomId, command.userId());
        chatRoomMemberRepository
                .findByTenantIdAndChatRoomIdAndUserId(command.tenantId(), chatRoomId, command.userId())
                .filter(persisted -> persisted.member().isActive())
                .ifPresent(persisted -> {
                    ChatRoomState room = chatRoomReadRepository.findByTenantIdAndId(command.tenantId(), chatRoomId)
                            .orElseThrow(() -> new ChatRoomNotFoundException(chatRoomId));
                    PersistedChatRoomMember left = chatRoomMemberRepository.update(
                            persisted.withMember(persisted.member().leave(now))
                    );
                    eventPublisher.publish(new MemberLeftEvent(
                            command.tenantId(),
                            chatRoomId,
                            command.userId(),
                            room.lastMessageSequenceOrZero(),
                            left.state().leftAt(),
                            left.state().version()
                    ));
                });
    }
}
