package com.polarishb.pabal.messenger.application.event.listener;

import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberReadRepository;
import com.polarishb.pabal.messenger.application.port.out.realtime.ChatRealtimePort;
import com.polarishb.pabal.messenger.contract.realtime.RoomDeletedRealtimePayload;
import com.polarishb.pabal.messenger.contract.realtime.RoomEventEnvelope;
import com.polarishb.pabal.messenger.contract.realtime.RoomEventType;
import com.polarishb.pabal.messenger.contract.realtime.RoomSubscriptionRevokedRealtimePayload;
import com.polarishb.pabal.messenger.domain.event.RoomDeletedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RoomDeletedEventListener {

    private final ChatRealtimePort chatRealtimePort;
    private final ChatRoomMemberReadRepository chatRoomMemberReadRepository;

    @EventListener
    public void handle(RoomDeletedEvent event) {
        chatRealtimePort.publishRoomEvent(
                RoomEventEnvelope.of(
                        RoomEventType.ROOM_DELETED,
                        event.tenantId(),
                        event.chatRoomId(),
                        event.sequence(),
                        event.aggregateVersion(),
                        event.deletedAt(),
                        new RoomDeletedRealtimePayload(event.chatRoomId(), event.sequence(), event.deletedAt())
                )
        );
        chatRealtimePort.publishSubscriptionRevocations(
                event.tenantId(),
                chatRoomMemberReadRepository.findActiveUserIds(event.tenantId(), event.chatRoomId()),
                new RoomSubscriptionRevokedRealtimePayload(event.tenantId(), event.chatRoomId(), event.deletedAt())
        );
    }
}
