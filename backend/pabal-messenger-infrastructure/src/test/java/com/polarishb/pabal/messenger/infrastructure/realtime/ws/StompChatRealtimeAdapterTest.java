package com.polarishb.pabal.messenger.infrastructure.realtime.ws;

import com.polarishb.pabal.messenger.contract.realtime.MessageReadRealtimePayload;
import com.polarishb.pabal.messenger.contract.realtime.RoomEventEnvelope;
import com.polarishb.pabal.messenger.contract.realtime.RoomEventType;
import com.polarishb.pabal.messenger.contract.realtime.RoomSubscriptionRevokedRealtimePayload;
import com.polarishb.pabal.messenger.infrastructure.realtime.outbox.RealtimeOutboxWriter;
import com.polarishb.pabal.messenger.infrastructure.realtime.ws.destination.RoomTopic;
import com.polarishb.pabal.messenger.infrastructure.realtime.ws.security.RoomDeliveryAccess;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class StompChatRealtimeAdapterTest {

    private static final Instant OCCURRED_AT = Instant.parse("2026-04-08T00:00:00Z");

    private final RealtimeOutboxWriter outboxWriter = mock(RealtimeOutboxWriter.class);
    private final RoomDeliveryAccess roomDeliveryAccess = mock(RoomDeliveryAccess.class);
    private final StompChatRealtimeAdapter adapter = new StompChatRealtimeAdapter(
            mock(SimpMessagingTemplate.class),
            outboxWriter,
            roomDeliveryAccess
    );
    private final UUID tenantId = UUID.randomUUID();
    private final UUID chatRoomId = UUID.randomUUID();

    @BeforeEach
    void beginTransaction() {
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void endTransaction() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void publishRoomEvent_targets_room_topic_of_envelope_tenant() {
        RoomEventEnvelope event = RoomEventEnvelope.of(
                RoomEventType.MESSAGE_READ,
                tenantId,
                chatRoomId,
                12L,
                3L,
                OCCURRED_AT,
                new MessageReadRealtimePayload(UUID.randomUUID(), chatRoomId, UUID.randomUUID(), 12L, OCCURRED_AT)
        );

        adapter.publishRoomEvent(event);

        verify(outboxWriter).write(
                List.of("/topic/tenants/" + tenantId + "/chat-rooms/" + chatRoomId + "/events"),
                event
        );
    }

    @Test
    void publishSubscriptionRevocations_targets_each_user_and_stops_local_delivery_only_after_commit() {
        UUID firstUserId = UUID.randomUUID();
        UUID secondUserId = UUID.randomUUID();
        RoomSubscriptionRevokedRealtimePayload payload =
                new RoomSubscriptionRevokedRealtimePayload(tenantId, chatRoomId, OCCURRED_AT);

        adapter.publishSubscriptionRevocations(tenantId, List.of(firstUserId, secondUserId), payload);

        verify(outboxWriter).write(
                List.of(
                        "/user/" + tenantId + ":" + firstUserId + "/queue/chat.control",
                        "/user/" + tenantId + ":" + secondUserId + "/queue/chat.control"
                ),
                payload
        );
        verifyNoInteractions(roomDeliveryAccess);

        TransactionSynchronizationUtils.triggerAfterCommit();

        RoomTopic room = new RoomTopic(tenantId, chatRoomId);
        verify(roomDeliveryAccess).revoke(room, firstUserId);
        verify(roomDeliveryAccess).revoke(room, secondUserId);
    }
}
