package com.polarishb.pabal.messenger.application.port.out.realtime;

import com.polarishb.pabal.messenger.contract.realtime.RoomSubscriptionGrantedRealtimePayload;
import com.polarishb.pabal.messenger.contract.realtime.RoomSubscriptionRevokedRealtimePayload;
import com.polarishb.pabal.messenger.contract.realtime.RoomEventEnvelope;
import com.polarishb.pabal.messenger.contract.realtime.TypingEventPayload;

import java.util.Collection;
import java.util.UUID;

public interface ChatRealtimePort {

    /** 현재 transaction이 커밋되면 전달한다. 전달에 실패하면 다시 시도한다. */
    void publishRoomEvent(RoomEventEnvelope event);

    /** 저장하지 않고 바로 보낸다. 실패해도 다시 보내지 않는다. */
    void publishTyping(UUID tenantId, UUID chatRoomId, TypingEventPayload payload);

    void publishSubscriptionGrants(
            UUID tenantId,
            Collection<UUID> userIds,
            RoomSubscriptionGrantedRealtimePayload payload
    );

    void publishSubscriptionRevocations(
            UUID tenantId,
            Collection<UUID> userIds,
            RoomSubscriptionRevokedRealtimePayload payload
    );
}
