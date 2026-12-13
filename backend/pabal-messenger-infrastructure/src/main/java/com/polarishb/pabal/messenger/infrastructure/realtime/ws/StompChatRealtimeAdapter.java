package com.polarishb.pabal.messenger.infrastructure.realtime.ws;

import com.polarishb.pabal.messenger.application.port.out.realtime.ChatRealtimePort;
import com.polarishb.pabal.messenger.contract.realtime.RoomSubscriptionGrantedRealtimePayload;
import com.polarishb.pabal.messenger.contract.realtime.RoomSubscriptionRevokedRealtimePayload;
import com.polarishb.pabal.messenger.contract.realtime.RoomEventEnvelope;
import com.polarishb.pabal.messenger.contract.realtime.TypingEventPayload;
import com.polarishb.pabal.messenger.infrastructure.realtime.ws.destination.RoomTopic;
import com.polarishb.pabal.messenger.infrastructure.realtime.ws.security.RealtimePrincipal;
import com.polarishb.pabal.messenger.infrastructure.realtime.ws.security.RoomDeliveryAccess;
import com.polarishb.pabal.messenger.infrastructure.realtime.outbox.RealtimeOutboxWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class StompChatRealtimeAdapter implements ChatRealtimePort {

    private final SimpMessagingTemplate messagingTemplate;
    private final RealtimeOutboxWriter outboxWriter;
    private final RoomDeliveryAccess roomDeliveryAccess;

    @Override
    public void publishRoomEvent(RoomEventEnvelope event) {
        outboxWriter.write(
                List.of(ChatRealtimeDestinations.roomEventsTopic(event.tenantId(), event.chatRoomId())),
                event
        );
    }

    @Override
    public void publishTyping(UUID tenantId, UUID chatRoomId, TypingEventPayload payload) {
        messagingTemplate.convertAndSend(ChatRealtimeDestinations.typingTopic(tenantId, chatRoomId), payload);
    }

    @Override
    public void publishSubscriptionGrants(
            UUID tenantId,
            Collection<UUID> userIds,
            RoomSubscriptionGrantedRealtimePayload payload
    ) {
        outboxWriter.write(userControlDestinations(tenantId, userIds), payload);
    }

    @Override
    public void publishSubscriptionRevocations(
            UUID tenantId,
            Collection<UUID> userIds,
            RoomSubscriptionRevokedRealtimePayload payload
    ) {
        outboxWriter.write(userControlDestinations(tenantId, userIds), payload);
        RoomTopic room = new RoomTopic(tenantId, payload.chatRoomId());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                userIds.forEach(userId -> roomDeliveryAccess.revoke(room, userId));
            }
        });
    }

    private static List<String> userControlDestinations(UUID tenantId, Collection<UUID> userIds) {
        return userIds.stream()
                .map(userId -> ChatRealtimeDestinations.userControlDestination(
                        RealtimePrincipal.destinationUserName(tenantId, userId)
                ))
                .toList();
    }
}
