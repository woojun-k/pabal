package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.common.event.DomainEventPublisher;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomPersistenceMapper;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.ChatRoomMemberPersistenceMapper;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.PersistedChatRoomMember;
import com.polarishb.pabal.messenger.domain.event.MembersAddedEvent;
import com.polarishb.pabal.messenger.domain.exception.DuplicateChannelNameException;
import com.polarishb.pabal.messenger.domain.model.ChatRoom;
import com.polarishb.pabal.messenger.domain.model.ChatRoomMember;
import com.polarishb.pabal.messenger.domain.model.vo.ChannelName;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

@Component
@RequiredArgsConstructor
public class ChatRoomCreationSupport {

    private final ChatRoomRepository chatRoomRepository;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final DomainEventPublisher eventPublisher;

    public void validateChannelNameUniqueness(UUID tenantId, UUID workspaceId, ChannelName channelName) {
        chatRoomRepository
                .findByTenantIdAndWorkspaceIdAndName(tenantId, workspaceId, channelName)
                .ifPresent(room -> {
                    throw new DuplicateChannelNameException(workspaceId, channelName);
                });
    }

    public PersistedChatRoom saveRoom(ChatRoom chatRoom) {
        return chatRoomRepository.append(ChatRoomPersistenceMapper.toDraft(chatRoom));
    }

    public void addMembers(
            UUID tenantId,
            UUID chatRoomId,
            UUID requesterId,
            List<UUID> participantIds,
            Instant joinedAt,
            long initialLastReadSequence
    ) {
        List<UUID> memberIds = Stream.concat(Stream.of(requesterId), participantIds.stream())
                .distinct()
                .toList();
        List<PersistedChatRoomMember> members = memberIds.stream()
                .map(memberId -> ChatRoomMemberPersistenceMapper.toDraft(ChatRoomMember.join(
                        tenantId,
                        chatRoomId,
                        memberId,
                        joinedAt,
                        initialLastReadSequence
                )))
                .toList();

        if (members.isEmpty()) {
            return;
        }

        chatRoomMemberRepository.appendAll(members);

        eventPublisher.publish(new MembersAddedEvent(tenantId, chatRoomId, memberIds, joinedAt));
    }
}
