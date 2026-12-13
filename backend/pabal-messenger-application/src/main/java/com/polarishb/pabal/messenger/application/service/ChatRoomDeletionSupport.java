package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.common.event.DomainEventPublisher;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomState;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import com.polarishb.pabal.messenger.domain.event.RoomDeletedEvent;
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
    private final DomainEventPublisher eventPublisher;
    private final int retentionDays;

    public ChatRoomDeletionSupport(
            ChatRoomRepository chatRoomRepository,
            ClockPort clockPort,
            ChatRoomAuthorizationService authorizationService,
            DomainEventPublisher eventPublisher,
            @Value("${pabal.messenger.channel-deletion.retention-days:30}") int retentionDays
    ) {
        if (retentionDays < 0) {
            throw new IllegalArgumentException("pabal.messenger.channel-deletion.retention-days must not be negative");
        }
        this.chatRoomRepository = chatRoomRepository;
        this.clockPort = clockPort;
        this.authorizationService = authorizationService;
        this.eventPublisher = eventPublisher;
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
        ChatRoomState saved = chatRoomRepository.update(persistedRoom.withChatRoom(deleted)).state();
        eventPublisher.publish(new RoomDeletedEvent(
                saved.tenantId(),
                saved.id(),
                saved.lastMessageSequenceOrZero(),
                saved.deletedAt(),
                saved.version()
        ));
    }
}
