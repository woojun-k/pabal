package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomPersistenceMapper;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import com.polarishb.pabal.messenger.domain.exception.DuplicateChannelNameException;
import com.polarishb.pabal.messenger.domain.model.ChatRoom;
import com.polarishb.pabal.messenger.domain.model.vo.ChannelName;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

@Component
@RequiredArgsConstructor
public class ChatRoomCreationSupport {

    private final ChatRoomRepository chatRoomRepository;
    private final RoomMembership roomMembership;

    public void validateChannelNameUniqueness(UUID tenantId, UUID workspaceId, ChannelName channelName) {
        chatRoomRepository
                .findByTenantIdAndWorkspaceIdAndName(tenantId, workspaceId, channelName)
                .ifPresent(room -> {
                    throw new DuplicateChannelNameException(workspaceId, channelName);
                });
    }

    /** 방을 만들고 만든 사용자와 {@code participantIds}를 참여시킨다. */
    public PersistedChatRoom create(ChatRoom chatRoom, List<UUID> participantIds) {
        PersistedChatRoom saved = chatRoomRepository.append(ChatRoomPersistenceMapper.toDraft(chatRoom));
        roomMembership.addFirstMembers(
                saved.state(),
                Stream.concat(Stream.of(chatRoom.getCreatedBy()), participantIds.stream()).distinct().toList()
        );
        return saved;
    }
}
