package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import com.polarishb.pabal.messenger.domain.exception.ChatRoomNotFoundException;
import com.polarishb.pabal.messenger.domain.model.ChatRoom;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class ChatRoomDeletionSupport {

    private final ChatRoomRepository chatRoomRepository;
    private final ClockPort clockPort;
    private final ChatRoomAuthorizationService authorizationService;
    private final int retentionDays;

    public ChatRoomDeletionSupport(
            ChatRoomRepository chatRoomRepository,
            ClockPort clockPort,
            ChatRoomAuthorizationService authorizationService,
            @Value("${pabal.messenger.channel-deletion.retention-days:30}") int retentionDays
    ) {
        if (retentionDays < 0) {
            throw new IllegalArgumentException("pabal.messenger.channel-deletion.retention-days must not be negative");
        }
        this.chatRoomRepository = chatRoomRepository;
        this.clockPort = clockPort;
        this.authorizationService = authorizationService;
        this.retentionDays = retentionDays;
    }

    public PersistedChatRoom loadRoom(UUID tenantId, UUID roomId) {
        return chatRoomRepository.findByTenantIdAndId(tenantId, roomId)
                .orElseThrow(() -> new ChatRoomNotFoundException(roomId));
    }

    public void validateScheduleDeletionPermission(ChatRoom room, UUID requesterId) {
        authorizationService.validateCanScheduleRoomDeletion(room, requesterId);
    }

    public void validateImmediateDeletionPermission(ChatRoom room, UUID requesterId) {
        authorizationService.validateCanImmediatelyDeleteRoom(room, requesterId);
    }

    public void scheduleForDeletion(PersistedChatRoom persistedRoom) {
        ChatRoom room = persistedRoom.chatRoom();
        ChatRoom scheduled = room.scheduleForDeletion(clockPort.now(), retentionDays);
        chatRoomRepository.update(persistedRoom.withChatRoom(scheduled));
    }

    public void deleteImmediately(PersistedChatRoom persistedRoom) {
        ChatRoom room = persistedRoom.chatRoom();
        ChatRoom deleted = room.deleteImmediately(clockPort.now());
        chatRoomRepository.update(persistedRoom.withChatRoom(deleted));
    }
}
