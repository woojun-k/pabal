package com.polarishb.pabal.messenger.application.event.listener;

import com.polarishb.pabal.messenger.application.port.out.realtime.ChatRealtimePort;
import com.polarishb.pabal.messenger.contract.realtime.RoomSubscriptionGrantedRealtimePayload;
import com.polarishb.pabal.messenger.domain.event.MembersAddedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MembersAddedEventListener {

    private final ChatRealtimePort chatRealtimePort;

    @EventListener
    public void handle(MembersAddedEvent event) {
        chatRealtimePort.publishSubscriptionGrants(
                event.tenantId(),
                event.userIds(),
                new RoomSubscriptionGrantedRealtimePayload(event.tenantId(), event.chatRoomId(), event.addedAt())
        );
    }
}
