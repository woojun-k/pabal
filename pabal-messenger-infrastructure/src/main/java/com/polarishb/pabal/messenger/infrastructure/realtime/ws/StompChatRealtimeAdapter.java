package com.polarishb.pabal.messenger.infrastructure.realtime.ws;

import com.polarishb.pabal.messenger.application.port.out.realtime.ChatRealtimePort;
import com.polarishb.pabal.messenger.contract.realtime.RoomSubscriptionRevokedRealtimePayload;
import com.polarishb.pabal.messenger.contract.realtime.RoomEventEnvelope;
import com.polarishb.pabal.messenger.contract.realtime.TypingEventPayload;
import com.polarishb.pabal.messenger.infrastructure.realtime.ws.destination.RoomTopic;
import com.polarishb.pabal.messenger.infrastructure.realtime.ws.security.RealtimePrincipal;
import com.polarishb.pabal.messenger.infrastructure.realtime.ws.security.RoomDeliveryAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class StompChatRealtimeAdapter implements ChatRealtimePort {

    private final SimpMessagingTemplate messagingTemplate;
    private final RoomDeliveryAccess roomDeliveryAccess;

    @Override
    public void publishRoomEvent(RoomEventEnvelope event) {
        messagingTemplate.convertAndSend(
                ChatRealtimeDestinations.roomEventsTopic(event.tenantId(), event.chatRoomId()),
                event
        );
    }

    @Override
    public void publishTyping(UUID tenantId, UUID chatRoomId, TypingEventPayload payload) {
        messagingTemplate.convertAndSend(ChatRealtimeDestinations.typingTopic(tenantId, chatRoomId), payload);
    }

    @Override
    public void publishSubscriptionRevocation(
            UUID tenantId,
            UUID userId,
            RoomSubscriptionRevokedRealtimePayload payload
    ) {
        roomDeliveryAccess.revoke(new RoomTopic(tenantId, payload.chatRoomId()), userId);
        messagingTemplate.convertAndSendToUser(
                RealtimePrincipal.destinationUserName(tenantId, userId),
                ChatRealtimeDestinations.userControlDestination(),
                payload
        );
    }
}
