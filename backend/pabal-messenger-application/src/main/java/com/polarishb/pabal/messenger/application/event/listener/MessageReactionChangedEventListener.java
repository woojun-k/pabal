package com.polarishb.pabal.messenger.application.event.listener;

import com.polarishb.pabal.messenger.application.port.out.realtime.ChatRealtimePort;
import com.polarishb.pabal.messenger.contract.realtime.MessageReactionChangedRealtimePayload;
import com.polarishb.pabal.messenger.contract.realtime.RoomEventEnvelope;
import com.polarishb.pabal.messenger.contract.realtime.RoomEventType;
import com.polarishb.pabal.messenger.domain.event.MessageReactionChangedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MessageReactionChangedEventListener {

    private final ChatRealtimePort chatRealtimePort;

    @EventListener
    public void handle(MessageReactionChangedEvent event) {
        MessageReactionChangedRealtimePayload payload = new MessageReactionChangedRealtimePayload(
                event.messageId(),
                event.chatRoomId(),
                event.sequence(),
                event.userId(),
                event.emoji(),
                event.reacted()
        );

        chatRealtimePort.publishRoomEvent(
                RoomEventEnvelope.of(
                        RoomEventType.MESSAGE_REACTION_CHANGED,
                        event.tenantId(),
                        event.chatRoomId(),
                        event.sequence(),
                        event.aggregateVersion(),
                        event.occurredAt(),
                        payload
                )
        );
    }
}
