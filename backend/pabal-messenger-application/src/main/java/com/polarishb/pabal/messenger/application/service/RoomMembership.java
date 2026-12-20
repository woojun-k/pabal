package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.common.event.DomainEventPublisher;
import com.polarishb.pabal.messenger.application.port.out.identity.RoomParticipantDirectoryPort;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberWriteRepository;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomState;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.ChatRoomMemberPersistenceMapper;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.PersistedChatRoomMember;
import com.polarishb.pabal.messenger.domain.event.MemberJoinedEvent;
import com.polarishb.pabal.messenger.domain.event.MemberLeftEvent;
import com.polarishb.pabal.messenger.domain.event.MembersAddedEvent;
import com.polarishb.pabal.messenger.domain.exception.MemberNotInRoomException;
import com.polarishb.pabal.messenger.domain.exception.RoomJoinForbiddenException;
import com.polarishb.pabal.messenger.domain.exception.RoomParticipantNotInvitableException;
import com.polarishb.pabal.messenger.domain.model.ChatRoomMember;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * 대화방에 참여하고 나가는 일을 저장하는 유일한 곳이다. 다른 곳에서 저장하면 {@code PabalArchitectureTest}가 실패한다.
 *
 * <p>어느 경로로 들어오든 다음을 지킨다.
 * <ul>
 *   <li>채널이면 workspace 멤버를 잠근 뒤 참여시킨다. 동시에 내보낸 사용자가 채널에 남지 않는다.
 *   <li>멤버 행을 잠근 뒤 읽는다. 같은 사용자의 읽음 처리나 나가기와 겹쳐도 충돌하지 않는다.
 *   <li>저장한 변경을 event로 알린다.
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class RoomMembership {

    private final ChatRoomMemberRepository memberRepository;
    private final ChatRoomMemberWriteRepository memberWriteRepository;
    private final RoomParticipantDirectoryPort participantDirectoryPort;
    private final DomainEventPublisher eventPublisher;
    private final ClockPort clockPort;

    /** 새로 만든 방에 첫 멤버를 넣는다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void addFirstMembers(ChatRoomState room, List<UUID> userIds) {
        Set<UUID> ineligibleIds = lockAndFindIneligible(room, userIds);
        if (!ineligibleIds.isEmpty()) {
            throw new RoomParticipantNotInvitableException(room.tenantId(), room.workspaceIdOrNull(), ineligibleIds);
        }

        memberRepository.appendAll(userIds.stream()
                .map(userId -> ChatRoomMemberPersistenceMapper.toDraft(ChatRoomMember.join(
                        room.tenantId(),
                        room.id(),
                        userId,
                        room.createdAt(),
                        room.lastMessageSequenceOrZero()
                )))
                .toList());
        eventPublisher.publish(new MembersAddedEvent(room.tenantId(), room.id(), userIds, room.createdAt()));
    }

    /** 처음 참여하거나, 나갔던 방에 다시 참여한다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void join(ChatRoomState room, UUID userId) {
        if (!lockAndFindIneligible(room, List.of(userId)).isEmpty()) {
            throw new RoomJoinForbiddenException(room.id(), room.type(), room.channelSettings().isPrivate());
        }

        PersistedChatRoomMember joined = lockAndFind(room, userId)
                .map(existing -> rejoin(room, existing))
                .orElseGet(() -> memberRepository.append(ChatRoomMemberPersistenceMapper.toDraft(ChatRoomMember.join(
                        room.tenantId(),
                        room.id(),
                        userId,
                        clockPort.now(),
                        room.lastMessageSequenceOrZero()
                ))));
        publishJoined(room, joined);
    }

    /**
     * 1:1 대화방의 멤버 행을 잠근다. 두 사용자가 동시에 보내도 교착 상태가 되지 않도록 모든 요청이 ID순으로 잠근다.
     * 전송은 전송자의 멤버 행을 공유 잠금으로 고정하므로, 잠근 뒤에는 같은 사용자의 진행 중인 전송이 없다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockDirectMembers(ChatRoomState room, UUID userId, UUID partnerId) {
        Stream.of(userId, partnerId)
                .sorted()
                .forEach(memberId -> memberWriteRepository.lockForUpdate(room.tenantId(), room.id(), memberId));
    }

    /**
     * 1:1 대화방은 직접 참여할 수 없으므로, 나간 사용자가 메시지를 보내거나 받을 때 돌아오게 한다.
     * 먼저 {@link #lockDirectMembers}로 잠가야 한다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void rejoinIfLeft(ChatRoomState room, UUID userId) {
        PersistedChatRoomMember member = find(room, userId)
                .orElseThrow(() -> new MemberNotInRoomException(userId));
        if (member.member().isActive()) {
            return;
        }

        PersistedChatRoomMember rejoined = rejoin(room, member);
        publishJoined(room, rejoined);
        eventPublisher.publish(new MembersAddedEvent(
                room.tenantId(),
                room.id(),
                List.of(userId),
                rejoined.state().joinedAt()
        ));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void leave(ChatRoomState room, UUID userId) {
        leave(room, lockAndFind(room, userId).orElseThrow(() -> new MemberNotInRoomException(userId)));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void leaveIfActive(ChatRoomState room, UUID userId) {
        lockAndFind(room, userId)
                .filter(member -> member.member().isActive())
                .ifPresent(member -> leave(room, member));
    }

    private void leave(ChatRoomState room, PersistedChatRoomMember member) {
        PersistedChatRoomMember left = memberRepository.update(
                member.withMember(member.member().leave(clockPort.now()))
        );
        eventPublisher.publish(new MemberLeftEvent(
                room.tenantId(),
                room.id(),
                left.state().userId(),
                room.lastMessageSequenceOrZero(),
                left.state().leftAt(),
                left.state().version()
        ));
    }

    private PersistedChatRoomMember rejoin(ChatRoomState room, PersistedChatRoomMember member) {
        return memberRepository.update(
                member.withMember(member.member().rejoin(clockPort.now(), room.lastMessageSequenceOrZero()))
        );
    }

    private void publishJoined(ChatRoomState room, PersistedChatRoomMember member) {
        eventPublisher.publish(new MemberJoinedEvent(
                room.tenantId(),
                room.id(),
                member.state().userId(),
                room.lastMessageSequenceOrZero(),
                member.state().joinedAt(),
                member.state().version()
        ));
    }

    private Set<UUID> lockAndFindIneligible(ChatRoomState room, List<UUID> userIds) {
        if (room.workspaceIdOrNull() == null) {
            return Set.of();
        }
        Set<UUID> ineligibleIds = new HashSet<>(userIds);
        ineligibleIds.removeAll(participantDirectoryPort.lockWorkspaceMembers(
                room.tenantId(),
                room.workspaceIdOrNull(),
                Set.copyOf(userIds)
        ));
        return ineligibleIds;
    }

    private Optional<PersistedChatRoomMember> lockAndFind(ChatRoomState room, UUID userId) {
        memberWriteRepository.lockForUpdate(room.tenantId(), room.id(), userId);
        return find(room, userId);
    }

    private Optional<PersistedChatRoomMember> find(ChatRoomState room, UUID userId) {
        return memberRepository.findByTenantIdAndChatRoomIdAndUserId(room.tenantId(), room.id(), userId);
    }
}
