package com.polarishb.pabal.messenger.realtime;

import com.polarishb.pabal.messenger.application.command.handler.DeleteDueRoomsCommandHandler;
import com.polarishb.pabal.messenger.application.command.input.DeleteDueRoomsCommand;
import com.polarishb.pabal.support.PabalSpringBootIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import javax.sql.DataSource;
import java.lang.reflect.Type;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

@PabalSpringBootIntegrationTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "pabal.websocket.room-access.recheck-interval=200ms"
)
class ChatWebSocketMvpIntegrationTest {

    private static final String MESSAGE_SEND_DESTINATION = "/app/chat.message.send";
    private static final String MESSAGE_EDIT_DESTINATION = "/app/chat.message.edit";
    private static final String MESSAGE_DELETE_DESTINATION = "/app/chat.message.delete";
    private static final int NO_EVENT_TIMEOUT_SECONDS = 2;
    static final long ACCESS_RECHECK_MILLIS = 200;

    @LocalServerPort
    private int port;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private SimpUserRegistry simpUserRegistry;

    @Autowired
    private DeleteDueRoomsCommandHandler deleteDueRooms;

    /** 남은 구독은 다음 테스트의 {@link #awaitSubscriptionCount}를 구독이 준비되기 전에 통과시킨다. */
    @AfterEach
    void awaitAllSessionsClosed() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (simpUserRegistry.getUserCount() > 0) {
            assertThat(System.nanoTime()).as("STOMP sessions closed by the test").isLessThan(deadline);
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(25));
        }
    }

    @Test
    void stomp_send_edit_delete_broadcasts_events_to_sender_and_receiver() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID userAId = UUID.randomUUID();
        UUID userBId = UUID.randomUUID();
        UUID clientMessageId = UUID.randomUUID();
        String originalContent = "hello over stomp";
        String editedContent = "edited over stomp";
        insertActiveRoomWithMembers(tenantId, chatRoomId, userAId, userBId);

        StompTestClient userAClient = stompClient();
        StompTestClient userBClient = stompClient();
        StompSession userASession = null;
        StompSession userBSession = null;

        try {
            userASession = connect(userAClient.client(), tokenFor(userAId, tenantId));
            userBSession = connect(userBClient.client(), tokenFor(userBId, tenantId));

            BlockingQueue<Map<String, Object>> userAEvents = new LinkedBlockingQueue<>();
            BlockingQueue<Map<String, Object>> userBEvents = new LinkedBlockingQueue<>();
            String roomEventsTopic = roomEventsTopic(tenantId, chatRoomId);
            userASession.subscribe(roomEventsTopic, mapFrameHandler(userAEvents));
            userBSession.subscribe(roomEventsTopic, mapFrameHandler(userBEvents));
            awaitSubscriptionCount(roomEventsTopic, 2);

            sendMessage(userASession, tenantId, chatRoomId, clientMessageId, originalContent);

            Map<String, Object> userASent = awaitRoomEvent(userAEvents, "MESSAGE_SENT", tenantId, chatRoomId);
            Map<String, Object> userBSent = awaitRoomEvent(userBEvents, "MESSAGE_SENT", tenantId, chatRoomId);
            Map<String, Object> sentPayload = payload(userASent);
            UUID messageId = UUID.fromString(sentPayload.get("messageId").toString());

            assertThat(userBSent.get("eventId")).isEqualTo(userASent.get("eventId"));
            assertThat(payload(userBSent).get("messageId")).isEqualTo(messageId.toString());
            assertThat(sentPayload.get("senderId")).isEqualTo(userAId.toString());
            assertThat(sentPayload.get("clientMessageId")).isEqualTo(clientMessageId.toString());
            assertThat(sentPayload.get("content")).isEqualTo(originalContent);
            assertThat(((Number) sentPayload.get("sequence")).longValue()).isEqualTo(1L);

            editMessage(userASession, tenantId, chatRoomId, messageId, editedContent);

            Map<String, Object> userAEdited = awaitRoomEvent(userAEvents, "MESSAGE_EDITED", tenantId, chatRoomId);
            Map<String, Object> userBEdited = awaitRoomEvent(userBEvents, "MESSAGE_EDITED", tenantId, chatRoomId);
            assertMessageEditedPayload(payload(userAEdited), messageId, chatRoomId, editedContent);
            assertThat(userBEdited.get("eventId")).isEqualTo(userAEdited.get("eventId"));
            assertMessageEditedPayload(payload(userBEdited), messageId, chatRoomId, editedContent);

            deleteMessage(userASession, tenantId, chatRoomId, messageId);

            Map<String, Object> userADeleted = awaitRoomEvent(userAEvents, "MESSAGE_DELETED", tenantId, chatRoomId);
            Map<String, Object> userBDeleted = awaitRoomEvent(userBEvents, "MESSAGE_DELETED", tenantId, chatRoomId);
            assertMessageDeletedPayload(payload(userADeleted), messageId, chatRoomId);
            assertThat(userBDeleted.get("eventId")).isEqualTo(userADeleted.get("eventId"));
            assertMessageDeletedPayload(payload(userBDeleted), messageId, chatRoomId);

            MessageRow messageRow = findMessage(tenantId, chatRoomId, messageId);
            assertThat(messageRow.status()).isEqualTo("DELETED");
            assertThat(messageRow.content()).isEqualTo("[deleted]");
            assertThat(messageRow.deletedAt()).isNotNull();
        } finally {
            disconnect(userASession);
            disconnect(userBSession);
            userAClient.close();
            userBClient.close();
        }
    }

    @Test
    void stomp_event_frame_carries_the_subscribed_destination() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        insertActiveRoomWithMembers(tenantId, chatRoomId, senderId, receiverId);

        StompTestClient client = stompClient();
        StompSession session = null;

        try {
            session = connect(client.client(), tokenFor(senderId, tenantId));
            BlockingQueue<String> destinations = new LinkedBlockingQueue<>();
            String roomEventsTopic = roomEventsTopic(tenantId, chatRoomId);
            session.subscribe(roomEventsTopic, destinationFrameHandler(destinations));
            awaitSubscriptionCount(roomEventsTopic, 1);

            sendMessage(session, tenantId, chatRoomId, UUID.randomUUID(), "destination check");

            assertThat(destinations.poll(10, TimeUnit.SECONDS)).isEqualTo(roomEventsTopic);
        } finally {
            disconnect(session);
            client.close();
        }
    }

    @Test
    void leaving_member_receives_subscription_revocation_on_user_control_queue() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID remainingId = UUID.randomUUID();
        UUID leavingId = UUID.randomUUID();
        insertActiveRoomWithMembers(tenantId, chatRoomId, remainingId, leavingId);

        StompTestClient remainingClient = stompClient();
        StompTestClient leavingClient = stompClient();
        StompSession remainingSession = null;
        StompSession leavingSession = null;

        try {
            String leavingToken = tokenFor(leavingId, tenantId);
            remainingSession = connect(remainingClient.client(), tokenFor(remainingId, tenantId));
            leavingSession = connect(leavingClient.client(), leavingToken);
            BlockingQueue<Map<String, Object>> remainingControl = new LinkedBlockingQueue<>();
            BlockingQueue<Map<String, Object>> leavingControl = new LinkedBlockingQueue<>();
            remainingSession.subscribe("/user/queue/chat.control", mapFrameHandler(remainingControl));
            leavingSession.subscribe("/user/queue/chat.control", mapFrameHandler(leavingControl));
            awaitSubscriptionCount("/user/queue/chat.control", 2);

            assertThat(authenticatedDelete("/api/v1/chat-rooms/" + chatRoomId + "/members/me", leavingToken).statusCode())
                    .isEqualTo(204);

            Map<String, Object> revocation = leavingControl.poll(10, TimeUnit.SECONDS);
            assertThat(revocation).isNotNull();
            assertThat(revocation.get("chatRoomId")).isEqualTo(chatRoomId.toString());
            assertNoRoomEvent(remainingControl);
        } finally {
            disconnect(leavingSession);
            disconnect(remainingSession);
            leavingClient.close();
            remainingClient.close();
        }
    }

    @Test
    void direct_room_members_are_told_to_subscribe_when_room_is_created() throws Exception {
        assertMembersToldToSubscribe("/api/v1/chat-rooms/direct", """
                {"participantId":"%s","clientMessageId":"7d0c4f5e-3b0a-4c57-9a53-0f6f5d6f9a11","content":"hello"}
                """);
    }

    @Test
    void member_who_left_direct_room_can_open_it_again() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID partnerId = UUID.randomUUID();
        insertActiveTenantWithUser(tenantId, memberId, "Member");
        insertActiveTenantUser(tenantId, partnerId, "Partner");
        StompTestClient client = stompClient();
        StompSession session = null;

        try {
            String token = tokenFor(memberId, tenantId);
            session = connect(client.client(), token);
            BlockingQueue<Map<String, Object>> control = new LinkedBlockingQueue<>();
            session.subscribe("/user/queue/chat.control", mapFrameHandler(control));
            awaitSubscriptionCount("/user/queue/chat.control", 1);

            HttpResponse<String> created = sendDirectMessage(partnerId, token);
            Map<String, Object> firstGrant = control.poll(10, TimeUnit.SECONDS);
            assertThat(firstGrant).isNotNull().containsKey("grantedAt");
            String roomPath = "/api/v1/chat-rooms/" + firstGrant.get("chatRoomId");
            assertThat(authenticatedDelete(roomPath + "/members/me", token).statusCode()).isEqualTo(204);
            assertThat(control.poll(10, TimeUnit.SECONDS)).isNotNull().containsKey("revokedAt");

            HttpResponse<String> reopened = sendDirectMessage(partnerId, token);

            assertThat(idIn(reopened, "chatRoomId")).isEqualTo(idIn(created, "chatRoomId"));
            assertThat(control.poll(10, TimeUnit.SECONDS)).isNotNull()
                    .containsEntry("chatRoomId", firstGrant.get("chatRoomId"))
                    .containsKey("grantedAt");

            // 참여 중일 때 다시 보내면 참여 상태는 바뀌지 않는다.
            sendDirectMessage(partnerId, token);
            assertNoRoomEvent(control);
        } finally {
            disconnect(session);
            client.close();
        }
    }

    @Test
    void reply_event_identifies_the_message_it_replies_to() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        insertActiveRoomWithMembers(tenantId, chatRoomId, senderId, receiverId);
        StompTestClient client = stompClient();
        StompSession session = null;

        try {
            String token = tokenFor(senderId, tenantId);
            session = connect(client.client(), token);
            BlockingQueue<Map<String, Object>> events = new LinkedBlockingQueue<>();
            String topic = roomEventsTopic(tenantId, chatRoomId);
            session.subscribe(topic, mapFrameHandler(events));
            awaitSubscriptionCount(topic, 1);

            sendMessage(session, tenantId, chatRoomId, UUID.randomUUID(), "question");
            Map<String, Object> question = payload(awaitRoomEvent(events, "MESSAGE_SENT", tenantId, chatRoomId));
            assertThat(question.get("replyToMessageId")).isNull();

            authenticatedPost(
                    "/api/v1/chat-rooms/%s/messages/%s/replies".formatted(chatRoomId, question.get("messageId")),
                    "{\"clientMessageId\":\"%s\",\"content\":\"answer\"}".formatted(UUID.randomUUID()),
                    token
            );

            Map<String, Object> answer = events.poll(10, TimeUnit.SECONDS);
            assertThat(answer).isNotNull();
            assertThat(payload(answer)).containsEntry("replyToMessageId", question.get("messageId"));
        } finally {
            disconnect(session);
            client.close();
        }
    }

    @Test
    void group_members_are_told_to_subscribe_when_room_is_created() throws Exception {
        assertMembersToldToSubscribe("/api/v1/chat-rooms/groups", "{\"participantIds\":[\"%s\"]}");
    }

    private void assertMembersToldToSubscribe(String createPath, String bodyTemplate) throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID requesterId = UUID.randomUUID();
        UUID participantId = UUID.randomUUID();
        insertActiveTenantWithUser(tenantId, requesterId, "Requester");
        insertActiveTenantUser(tenantId, participantId, "Participant");

        StompTestClient requesterClient = stompClient();
        StompTestClient participantClient = stompClient();
        StompSession requesterSession = null;
        StompSession participantSession = null;

        try {
            String requesterToken = tokenFor(requesterId, tenantId, "tenant_admin");
            requesterSession = connect(requesterClient.client(), requesterToken);
            participantSession = connect(participantClient.client(), tokenFor(participantId, tenantId));
            BlockingQueue<Map<String, Object>> requesterControl = new LinkedBlockingQueue<>();
            BlockingQueue<Map<String, Object>> participantControl = new LinkedBlockingQueue<>();
            requesterSession.subscribe("/user/queue/chat.control", mapFrameHandler(requesterControl));
            participantSession.subscribe("/user/queue/chat.control", mapFrameHandler(participantControl));
            awaitSubscriptionCount("/user/queue/chat.control", 2);

            HttpResponse<String> created =
                    authenticatedPost(createPath, bodyTemplate.formatted(participantId), requesterToken);
            assertThat(created.statusCode()).isBetween(200, 201);

            for (BlockingQueue<Map<String, Object>> control : List.of(requesterControl, participantControl)) {
                Map<String, Object> grant = control.poll(10, TimeUnit.SECONDS);
                assertThat(grant).isNotNull();
                assertThat(grant.get("tenantId")).isEqualTo(tenantId.toString());
                assertThat(created.body()).contains(grant.get("chatRoomId").toString());
                assertThat(grant.get("grantedAt")).isNotNull();
            }
        } finally {
            disconnect(participantSession);
            disconnect(requesterSession);
            participantClient.close();
            requesterClient.close();
        }
    }

    @Test
    void new_messages_arrive_in_sequence_order_under_load() throws Exception {
        int messageCount = 300;
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        insertActiveRoomWithMembers(tenantId, chatRoomId, senderId, receiverId);
        String topic = roomEventsTopic(tenantId, chatRoomId);
        StompTestClient senderClient = stompClient();
        StompTestClient receiverClient = stompClient();
        StompSession senderSession = null;
        StompSession receiverSession = null;

        try {
            senderSession = connect(senderClient.client(), tokenFor(senderId, tenantId));
            receiverSession = connect(receiverClient.client(), tokenFor(receiverId, tenantId));
            BlockingQueue<Map<String, Object>> received = new LinkedBlockingQueue<>();
            receiverSession.subscribe(topic, mapFrameHandler(received));
            awaitSubscriptionCount(topic, 1);

            for (int i = 0; i < messageCount; i++) {
                sendMessage(senderSession, tenantId, chatRoomId, UUID.randomUUID(), "message " + i);
            }

            for (long sequence = 1; sequence <= messageCount; sequence++) {
                Map<String, Object> event = received.poll(10, TimeUnit.SECONDS);
                assertThat(event).as("event %d", sequence).isNotNull();
                assertThat(((Number) event.get("sequence")).longValue()).isEqualTo(sequence);
            }
        } finally {
            disconnect(senderSession);
            disconnect(receiverSession);
            senderClient.close();
            receiverClient.close();
        }
    }

    @Test
    void events_withheld_from_one_room_do_not_block_other_rooms_on_the_same_session() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID leftRoomId = UUID.randomUUID();
        UUID otherRoomId = UUID.randomUUID();
        UUID remainingId = UUID.randomUUID();
        UUID leavingId = UUID.randomUUID();
        insertActiveRoomWithMembers(tenantId, leftRoomId, remainingId, leavingId);
        OffsetDateTime now = OffsetDateTime.parse("2026-04-08T00:00:00Z");
        try (Connection connection = dataSource.getConnection()) {
            insertActiveRoom(connection, tenantId, otherRoomId, remainingId, now);
            insertActiveMember(connection, tenantId, otherRoomId, remainingId, now);
            insertActiveMember(connection, tenantId, otherRoomId, leavingId, now);
        }
        StompTestClient remainingClient = stompClient();
        StompTestClient leavingClient = stompClient();
        StompSession remainingSession = null;
        StompSession leavingSession = null;

        try {
            String leavingToken = tokenFor(leavingId, tenantId);
            remainingSession = connect(remainingClient.client(), tokenFor(remainingId, tenantId));
            leavingSession = connect(leavingClient.client(), leavingToken);
            BlockingQueue<Map<String, Object>> leftRoomEvents = new LinkedBlockingQueue<>();
            BlockingQueue<Map<String, Object>> otherRoomEvents = new LinkedBlockingQueue<>();
            leavingSession.subscribe(roomEventsTopic(tenantId, leftRoomId), mapFrameHandler(leftRoomEvents));
            leavingSession.subscribe(roomEventsTopic(tenantId, otherRoomId), mapFrameHandler(otherRoomEvents));
            awaitSubscriptionCount(roomEventsTopic(tenantId, leftRoomId), 1);
            awaitSubscriptionCount(roomEventsTopic(tenantId, otherRoomId), 1);
            assertThat(authenticatedDelete("/api/v1/chat-rooms/" + leftRoomId + "/members/me", leavingToken).statusCode())
                    .isEqualTo(204);

            for (int i = 0; i < 5; i++) {
                sendMessage(remainingSession, tenantId, leftRoomId, UUID.randomUUID(), "withheld");
            }
            sendMessage(remainingSession, tenantId, otherRoomId, UUID.randomUUID(), "delivered");

            assertThat(otherRoomEvents.poll(10, TimeUnit.SECONDS)).isNotNull();
            assertNoRoomEvent(leftRoomEvents);
        } finally {
            disconnect(leavingSession);
            disconnect(remainingSession);
            leavingClient.close();
            remainingClient.close();
        }
    }

    @Test
    void members_are_notified_when_channel_is_deleted_manually() throws Exception {
        assertDeletionNotified((chatRoomId, adminToken) ->
                assertThat(authenticatedDelete("/api/v1/chat-rooms/" + chatRoomId, adminToken).statusCode()).isEqualTo(204));
    }

    @Test
    void members_are_notified_when_channel_is_deleted_on_schedule() throws Exception {
        assertDeletionNotified((chatRoomId, adminToken) -> deleteDueRooms.handle(new DeleteDueRoomsCommand(100)));
    }

    private void assertDeletionNotified(ChannelDeletion deletion) throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        insertActiveRoomWithMembers(tenantId, chatRoomId, firstId, secondId);
        String topic = roomEventsTopic(tenantId, chatRoomId);
        StompTestClient firstClient = stompClient();
        StompTestClient secondClient = stompClient();
        StompSession firstSession = null;
        StompSession secondSession = null;

        try {
            firstSession = connect(firstClient.client(), tokenFor(firstId, tenantId));
            secondSession = connect(secondClient.client(), tokenFor(secondId, tenantId));
            BlockingQueue<Map<String, Object>> roomEvents = new LinkedBlockingQueue<>();
            BlockingQueue<Map<String, Object>> firstControl = new LinkedBlockingQueue<>();
            BlockingQueue<Map<String, Object>> secondControl = new LinkedBlockingQueue<>();
            firstSession.subscribe(topic, mapFrameHandler(roomEvents));
            firstSession.subscribe("/user/queue/chat.control", mapFrameHandler(firstControl));
            secondSession.subscribe("/user/queue/chat.control", mapFrameHandler(secondControl));
            awaitSubscriptionCount(topic, 1);
            awaitSubscriptionCount("/user/queue/chat.control", 2);
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement("""
                         UPDATE chat_room
                            SET type = 'CHANNEL', name = 'general', workspace_id = ?, status = 'PENDING_DELETION',
                                scheduled_deletion_at = now() - interval '1 second'
                          WHERE id = ?
                         """)) {
                statement.setObject(1, UUID.randomUUID());
                statement.setObject(2, chatRoomId);
                statement.executeUpdate();
            }
            addWorkspaceMembers(tenantId, chatRoomId, firstId, secondId);

            deletion.run(chatRoomId, tokenFor(firstId, tenantId, "tenant_admin"));

            Map<String, Object> deleted = roomEvents.poll(10, TimeUnit.SECONDS);
            assertThat(deleted).isNotNull();
            assertThat(deleted.get("type")).isEqualTo("ROOM_DELETED");
            assertThat(payload(deleted).get("chatRoomId")).isEqualTo(chatRoomId.toString());
            assertThat(payload(deleted).get("deletedAt")).isNotNull();
            for (BlockingQueue<Map<String, Object>> control : List.of(firstControl, secondControl)) {
                Map<String, Object> revocation = control.poll(10, TimeUnit.SECONDS);
                assertThat(revocation).isNotNull();
                assertThat(revocation.get("chatRoomId")).isEqualTo(chatRoomId.toString());
            }
        } finally {
            disconnect(firstSession);
            disconnect(secondSession);
            firstClient.close();
            secondClient.close();
        }
    }

    private interface ChannelDeletion {
        void run(UUID chatRoomId, String adminToken) throws Exception;
    }

    private void addWorkspaceMembers(UUID tenantId, UUID chatRoomId, UUID... userIds) throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            try (PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO workspace (id, tenant_id, name, status, created_by, version, created_at, updated_at)
                    SELECT workspace_id, tenant_id, 'workspace', 'ACTIVE', ?, 0, now(), now() FROM chat_room WHERE id = ?
                    """)) {
                statement.setObject(1, userIds[0]);
                statement.setObject(2, chatRoomId);
                statement.executeUpdate();
            }
            for (UUID userId : userIds) {
                try (PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO workspace_member (id, tenant_id, workspace_id, user_id, role, status, joined_at,
                                                      version, created_at, updated_at)
                        SELECT ?, tenant_id, workspace_id, ?, 'MEMBER', 'ACTIVE', now(), 0, now(), now()
                          FROM chat_room WHERE id = ?
                        """)) {
                    statement.setObject(1, UUID.randomUUID());
                    statement.setObject(2, userId);
                    statement.setObject(3, chatRoomId);
                    statement.executeUpdate();
                }
            }
        }
    }

    @Test
    void rejected_command_reports_error_only_to_the_sending_session() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID otherMemberId = UUID.randomUUID();
        insertActiveRoomWithMembers(tenantId, chatRoomId, memberId, otherMemberId);

        StompTestClient sendingClient = stompClient();
        StompTestClient idleClient = stompClient();
        StompSession sendingSession = null;
        StompSession idleSession = null;

        try {
            String token = tokenFor(memberId, tenantId);
            sendingSession = connect(sendingClient.client(), token);
            idleSession = connect(idleClient.client(), token);
            BlockingQueue<Map<String, Object>> errors = new LinkedBlockingQueue<>();
            BlockingQueue<Map<String, Object>> idleErrors = new LinkedBlockingQueue<>();
            sendingSession.subscribe("/user/queue/chat.errors", mapFrameHandler(errors));
            idleSession.subscribe("/user/queue/chat.errors", mapFrameHandler(idleErrors));
            awaitSubscriptionCount("/user/queue/chat.errors", 2);

            assertCommandError(sendingSession, errors, "invalid-input", tenantId, chatRoomId, "", "CMN002");
            assertCommandError(sendingSession, errors, "other-tenant", UUID.randomUUID(), chatRoomId, "hi", "CMN004");
            assertCommandError(sendingSession, errors, "unknown-room", tenantId, UUID.randomUUID(), "hi", "MSG404001");
            assertNoRoomEvent(idleErrors);
        } finally {
            disconnect(sendingSession);
            disconnect(idleSession);
            sendingClient.close();
            idleClient.close();
        }
    }

    private void assertCommandError(
            StompSession session,
            BlockingQueue<Map<String, Object>> errors,
            String requestId,
            UUID tenantId,
            UUID chatRoomId,
            String content,
            String expectedCode
    ) throws Exception {
        StompHeaders headers = new StompHeaders();
        headers.setDestination(MESSAGE_SEND_DESTINATION);
        headers.add("X-Request-ID", requestId);
        session.send(headers, Map.of(
                "tenantId", tenantId.toString(),
                "chatRoomId", chatRoomId.toString(),
                "clientMessageId", UUID.randomUUID().toString(),
                "content", content
        ));

        Map<String, Object> error = errors.poll(10, TimeUnit.SECONDS);
        assertThat(error).as("error for %s", requestId).isNotNull();
        assertThat(error.get("requestId")).isEqualTo(requestId);
        assertThat(error.get("destination")).isEqualTo(MESSAGE_SEND_DESTINATION);
        assertThat(error.get("code")).isEqualTo(expectedCode);
    }

    @Test
    void left_member_stops_receiving_room_events_on_existing_subscription() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID remainingId = UUID.randomUUID();
        UUID leavingId = UUID.randomUUID();
        insertActiveRoomWithMembers(tenantId, chatRoomId, remainingId, leavingId);

        assertEventsStopAfter(
                tenantId,
                chatRoomId,
                remainingId,
                leavingId,
                () -> assertThat(authenticatedDelete(
                        "/api/v1/chat-rooms/" + chatRoomId + "/members/me",
                        tokenFor(leavingId, tenantId)
                ).statusCode()).isEqualTo(204)
        );
    }

    @Test
    void member_removed_from_workspace_stops_receiving_channel_events() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID removedId = UUID.randomUUID();
        insertActiveTenantWithUser(tenantId, ownerId, "Owner");
        insertActiveTenantUser(tenantId, removedId, "Removed");
        String ownerToken = tokenFor(ownerId, tenantId);
        String removedToken = tokenFor(removedId, tenantId);
        String workspaceId = idIn(authenticatedPost("/api/v1/workspaces", "{\"name\":\"Team\"}", ownerToken), "workspaceId");
        String membersPath = "/api/v1/workspaces/" + workspaceId + "/members";
        assertThat(authenticatedPost(membersPath, "{\"userId\":\"%s\"}".formatted(removedId), ownerToken).statusCode())
                .isEqualTo(200);
        UUID chatRoomId = UUID.fromString(idIn(authenticatedPost("/api/v1/chat-rooms/channels", """
                {"workspaceId":"%s","channelName":"general","isPrivate":false,"participantIds":["%s"]}
                """.formatted(workspaceId, removedId), ownerToken), "chatRoomId"));

        StompTestClient controlClient = stompClient();
        StompSession controlSession = null;
        try {
            BlockingQueue<Map<String, Object>> control = new LinkedBlockingQueue<>();
            controlSession = connect(controlClient.client(), removedToken);
            controlSession.subscribe("/user/queue/chat.control", mapFrameHandler(control));
            awaitSubscriptionCount("/user/queue/chat.control", 1);

            assertEventsStopAfter(tenantId, chatRoomId, ownerId, removedId, () -> {
                control.clear();
                assertThat(authenticatedDelete(membersPath + "/" + removedId, ownerToken).statusCode()).isEqualTo(204);
            });

            Map<String, Object> revocation = control.poll(10, TimeUnit.SECONDS);
            assertThat(revocation).isNotNull();
            assertThat(revocation.get("chatRoomId")).isEqualTo(chatRoomId.toString());
            assertThat(revocation.get("revokedAt")).isNotNull();
        } finally {
            disconnect(controlSession);
            controlClient.close();
        }
    }

    private HttpResponse<String> sendDirectMessage(UUID participantId, String token) throws Exception {
        HttpResponse<String> response = authenticatedPost("/api/v1/chat-rooms/direct", """
                {"participantId":"%s","clientMessageId":"%s","content":"hello"}
                """.formatted(participantId, UUID.randomUUID()), token);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return response;
    }

    private static String idIn(HttpResponse<String> response, String field) {
        var matcher = Pattern.compile("\"" + field + "\"\\s*:\\s*\"([^\"]+)\"").matcher(response.body());
        assertThat(matcher.find()).as("%s in %s", field, response.body()).isTrue();
        return matcher.group(1);
    }

    @Test
    void disabled_user_stops_receiving_events_and_cannot_subscribe_again() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID remainingId = UUID.randomUUID();
        UUID disabledId = UUID.randomUUID();
        insertActiveRoomWithMembers(tenantId, chatRoomId, remainingId, disabledId);

        assertEventsStopAfter(tenantId, chatRoomId, remainingId, disabledId, () -> {
            disableUser(tenantId, disabledId);
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(ACCESS_RECHECK_MILLIS * 2));
        });

        String roomEventsTopic = roomEventsTopic(tenantId, chatRoomId);
        awaitNoSubscription(roomEventsTopic);
        StompTestClient client = stompClient();
        try {
            connect(client.client(), tokenFor(disabledId, tenantId))
                    .subscribe(roomEventsTopic, mapFrameHandler(new LinkedBlockingQueue<>()));
            assertSubscriptionCountRemains(roomEventsTopic, 0);
        } finally {
            client.close();
        }
    }

    @Test
    void edit_and_delete_events_carry_the_stored_message_version() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        insertActiveRoomWithMembers(tenantId, chatRoomId, senderId, UUID.randomUUID());

        StompTestClient client = stompClient();
        StompSession session = null;
        try {
            session = connect(client.client(), tokenFor(senderId, tenantId));
            BlockingQueue<Map<String, Object>> events = new LinkedBlockingQueue<>();
            String roomEventsTopic = roomEventsTopic(tenantId, chatRoomId);
            session.subscribe(roomEventsTopic, mapFrameHandler(events));
            awaitSubscriptionCount(roomEventsTopic, 1);

            sendMessage(session, tenantId, chatRoomId, UUID.randomUUID(), "original");
            Map<String, Object> sent = awaitRoomEvent(events, "MESSAGE_SENT", tenantId, chatRoomId);
            UUID messageId = UUID.fromString(payload(sent).get("messageId").toString());
            long sentVersion = aggregateVersion(sent);

            editMessage(session, tenantId, chatRoomId, messageId, "edited");
            assertThat(aggregateVersion(awaitRoomEvent(events, "MESSAGE_EDITED", tenantId, chatRoomId)))
                    .isEqualTo(sentVersion + 1);

            deleteMessage(session, tenantId, chatRoomId, messageId);
            assertThat(aggregateVersion(awaitRoomEvent(events, "MESSAGE_DELETED", tenantId, chatRoomId)))
                    .isEqualTo(sentVersion + 2)
                    .isEqualTo(storedMessageVersion(messageId));
        } finally {
            disconnect(session);
            client.close();
        }
    }

    private void assertEventsStopAfter(
            UUID tenantId,
            UUID chatRoomId,
            UUID remainingId,
            UUID revokedId,
            ThrowingRunnable revocation
    ) throws Exception {
        StompTestClient remainingClient = stompClient();
        StompTestClient revokedClient = stompClient();
        StompSession remainingSession = null;
        StompSession revokedSession = null;

        try {
            remainingSession = connect(remainingClient.client(), tokenFor(remainingId, tenantId));
            revokedSession = connect(revokedClient.client(), tokenFor(revokedId, tenantId));
            BlockingQueue<Map<String, Object>> remainingEvents = new LinkedBlockingQueue<>();
            BlockingQueue<Map<String, Object>> revokedEvents = new LinkedBlockingQueue<>();
            String roomEventsTopic = roomEventsTopic(tenantId, chatRoomId);
            remainingSession.subscribe(roomEventsTopic, mapFrameHandler(remainingEvents));
            revokedSession.subscribe(roomEventsTopic, mapFrameHandler(revokedEvents));
            awaitSubscriptionCount(roomEventsTopic, 2);
            sendMessage(remainingSession, tenantId, chatRoomId, UUID.randomUUID(), "before revocation");
            awaitRoomEvent(revokedEvents, "MESSAGE_SENT", tenantId, chatRoomId);

            revocation.run();
            remainingEvents.clear();
            revokedEvents.clear();
            sendMessage(remainingSession, tenantId, chatRoomId, UUID.randomUUID(), "after revocation");

            Map<String, Object> delivered;
            do {
                delivered = remainingEvents.poll(10, TimeUnit.SECONDS);
                assertThat(delivered).as("event for remaining member").isNotNull();
            } while (!"MESSAGE_SENT".equals(delivered.get("type")));
            assertThat(payload(delivered)).containsEntry("content", "after revocation");
            assertNoRoomEvent(revokedEvents);
        } finally {
            disconnect(revokedSession);
            disconnect(remainingSession);
            revokedClient.close();
            remainingClient.close();
        }
    }

    @Test
    void stomp_non_member_send_does_not_broadcast_or_persist_message() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID userAId = UUID.randomUUID();
        UUID userBId = UUID.randomUUID();
        UUID nonMemberId = UUID.randomUUID();
        insertActiveRoomWithMembers(tenantId, chatRoomId, userAId, userBId);
        insertActiveTenantUser(tenantId, nonMemberId, "Non Member");

        StompTestClient subscriberClient = stompClient();
        StompTestClient nonMemberClient = stompClient();
        StompSession subscriberSession = null;
        StompSession nonMemberSession = null;

        try {
            subscriberSession = connect(subscriberClient.client(), tokenFor(userAId, tenantId));
            nonMemberSession = connect(nonMemberClient.client(), tokenFor(nonMemberId, tenantId));

            BlockingQueue<Map<String, Object>> roomEvents = new LinkedBlockingQueue<>();
            String roomEventsTopic = roomEventsTopic(tenantId, chatRoomId);
            subscriberSession.subscribe(roomEventsTopic, mapFrameHandler(roomEvents));
            awaitSubscriptionCount(roomEventsTopic, 1);

            sendMessage(
                    nonMemberSession,
                    tenantId,
                    chatRoomId,
                    UUID.randomUUID(),
                    "non member message"
            );

            assertNoRoomEvent(roomEvents);
            assertThat(countMessages(tenantId, chatRoomId)).isZero();
        } finally {
            disconnect(nonMemberSession);
            disconnect(subscriberSession);
            nonMemberClient.close();
            subscriberClient.close();
        }
    }

    @Test
    void stomp_non_sender_cannot_edit_or_delete_sender_message() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID otherMemberId = UUID.randomUUID();
        UUID clientMessageId = UUID.randomUUID();
        String originalContent = "owned message";
        insertActiveRoomWithMembers(tenantId, chatRoomId, senderId, otherMemberId);

        StompTestClient subscriberClient = stompClient();
        StompTestClient senderClient = stompClient();
        StompTestClient editAttemptClient = stompClient();
        StompTestClient deleteAttemptClient = stompClient();
        StompSession subscriberSession = null;
        StompSession senderSession = null;
        StompSession editAttemptSession = null;
        StompSession deleteAttemptSession = null;

        try {
            subscriberSession = connect(subscriberClient.client(), tokenFor(senderId, tenantId));
            senderSession = connect(senderClient.client(), tokenFor(senderId, tenantId));
            editAttemptSession = connect(editAttemptClient.client(), tokenFor(otherMemberId, tenantId));
            deleteAttemptSession = connect(deleteAttemptClient.client(), tokenFor(otherMemberId, tenantId));

            BlockingQueue<Map<String, Object>> roomEvents = new LinkedBlockingQueue<>();
            String roomEventsTopic = roomEventsTopic(tenantId, chatRoomId);
            subscriberSession.subscribe(roomEventsTopic, mapFrameHandler(roomEvents));
            awaitSubscriptionCount(roomEventsTopic, 1);

            sendMessage(senderSession, tenantId, chatRoomId, clientMessageId, originalContent);
            UUID messageId = UUID.fromString(payload(
                    awaitRoomEvent(roomEvents, "MESSAGE_SENT", tenantId, chatRoomId)
            ).get("messageId").toString());

            editMessage(editAttemptSession, tenantId, chatRoomId, messageId, "hijacked edit");

            assertNoRoomEvent(roomEvents);
            MessageRow afterEditAttempt = findMessage(tenantId, chatRoomId, messageId);
            assertThat(afterEditAttempt.status()).isEqualTo("ACTIVE");
            assertThat(afterEditAttempt.content()).isEqualTo(originalContent);

            deleteMessage(deleteAttemptSession, tenantId, chatRoomId, messageId);

            assertNoRoomEvent(roomEvents);
            MessageRow afterDeleteAttempt = findMessage(tenantId, chatRoomId, messageId);
            assertThat(afterDeleteAttempt.status()).isEqualTo("ACTIVE");
            assertThat(afterDeleteAttempt.content()).isEqualTo(originalContent);
            assertThat(afterDeleteAttempt.deletedAt()).isNull();
        } finally {
            disconnect(deleteAttemptSession);
            disconnect(editAttemptSession);
            disconnect(senderSession);
            disconnect(subscriberSession);
            deleteAttemptClient.close();
            editAttemptClient.close();
            senderClient.close();
            subscriberClient.close();
        }
    }

    @Test
    void stomp_deleted_message_cannot_be_edited_again() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID clientMessageId = UUID.randomUUID();
        insertActiveRoomWithMembers(tenantId, chatRoomId, senderId, receiverId);

        StompTestClient subscriberClient = stompClient();
        StompTestClient senderClient = stompClient();
        StompSession subscriberSession = null;
        StompSession senderSession = null;

        try {
            subscriberSession = connect(subscriberClient.client(), tokenFor(receiverId, tenantId));
            senderSession = connect(senderClient.client(), tokenFor(senderId, tenantId));

            BlockingQueue<Map<String, Object>> roomEvents = new LinkedBlockingQueue<>();
            String roomEventsTopic = roomEventsTopic(tenantId, chatRoomId);
            subscriberSession.subscribe(roomEventsTopic, mapFrameHandler(roomEvents));
            awaitSubscriptionCount(roomEventsTopic, 1);

            sendMessage(senderSession, tenantId, chatRoomId, clientMessageId, "message to delete");
            UUID messageId = UUID.fromString(payload(
                    awaitRoomEvent(roomEvents, "MESSAGE_SENT", tenantId, chatRoomId)
            ).get("messageId").toString());

            deleteMessage(senderSession, tenantId, chatRoomId, messageId);
            awaitRoomEvent(roomEvents, "MESSAGE_DELETED", tenantId, chatRoomId);

            editMessage(senderSession, tenantId, chatRoomId, messageId, "edit after delete");

            assertNoRoomEvent(roomEvents);
            MessageRow messageRow = findMessage(tenantId, chatRoomId, messageId);
            assertThat(messageRow.status()).isEqualTo("DELETED");
            assertThat(messageRow.content()).isEqualTo("[deleted]");
            assertThat(messageRow.deletedAt()).isNotNull();
        } finally {
            disconnect(senderSession);
            disconnect(subscriberSession);
            senderClient.close();
            subscriberClient.close();
        }
    }

    @Test
    void stomp_tenant_mismatch_command_does_not_broadcast_or_persist_message() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID otherTenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        insertActiveRoomWithMembers(tenantId, chatRoomId, senderId, receiverId);

        StompTestClient subscriberClient = stompClient();
        StompTestClient senderClient = stompClient();
        StompSession subscriberSession = null;
        StompSession senderSession = null;

        try {
            subscriberSession = connect(subscriberClient.client(), tokenFor(receiverId, tenantId));
            senderSession = connect(senderClient.client(), tokenFor(senderId, tenantId));

            BlockingQueue<Map<String, Object>> roomEvents = new LinkedBlockingQueue<>();
            String roomEventsTopic = roomEventsTopic(tenantId, chatRoomId);
            subscriberSession.subscribe(roomEventsTopic, mapFrameHandler(roomEvents));
            awaitSubscriptionCount(roomEventsTopic, 1);

            sendMessage(
                    senderSession,
                    otherTenantId,
                    chatRoomId,
                    UUID.randomUUID(),
                    "tenant mismatch"
            );

            assertNoRoomEvent(roomEvents);
            assertThat(countMessages(tenantId, chatRoomId)).isZero();
        } finally {
            disconnect(senderSession);
            disconnect(subscriberSession);
            senderClient.close();
            subscriberClient.close();
        }
    }

    @Test
    void cross_tenant_rest_and_stomp_access_to_foreign_room_is_blocked() throws Exception {
        UUID tenantAId = UUID.randomUUID();
        UUID tenantBId = UUID.randomUUID();
        UUID tenantAUserId = UUID.randomUUID();
        UUID tenantBUserId = UUID.randomUUID();
        UUID tenantBOtherMemberId = UUID.randomUUID();
        UUID tenantBRoomId = UUID.randomUUID();
        insertActiveTenantWithUser(tenantAId, tenantAUserId, "Tenant A User");
        insertActiveRoomWithMembers(tenantBId, tenantBRoomId, tenantBUserId, tenantBOtherMemberId);

        String tenantAAccessToken = tokenFor(tenantAUserId, tenantAId);
        HttpResponse<String> listMessagesResponse = authenticatedGet(
                "/api/v1/chat-rooms/" + tenantBRoomId + "/messages",
                tenantAAccessToken
        );
        assertThat(listMessagesResponse.statusCode()).isEqualTo(404);

        UUID clientMessageId = UUID.randomUUID();
        HttpResponse<String> sendMessageResponse = authenticatedPost(
                "/api/v1/chat-rooms/" + tenantBRoomId + "/messages",
                """
                {
                  "clientMessageId": "%s",
                  "content": "cross tenant rest attempt"
                }
                """.formatted(clientMessageId),
                tenantAAccessToken
        );
        assertThat(sendMessageResponse.statusCode()).isEqualTo(404);
        assertThat(countMessages(tenantBId, tenantBRoomId)).isZero();

        StompTestClient tenantBClient = stompClient();
        StompTestClient tenantASubscribeClient = stompClient();
        StompTestClient tenantASendClient = stompClient();
        StompSession tenantBSession = null;
        StompSession tenantASubscribeSession = null;
        StompSession tenantASendSession = null;

        try {
            tenantBSession = connect(tenantBClient.client(), tokenFor(tenantBUserId, tenantBId));
            tenantASubscribeSession = connect(tenantASubscribeClient.client(), tenantAAccessToken);
            tenantASendSession = connect(tenantASendClient.client(), tenantAAccessToken);

            BlockingQueue<Map<String, Object>> tenantBEvents = new LinkedBlockingQueue<>();
            String tenantBRoomEventsTopic = roomEventsTopic(tenantBId, tenantBRoomId);
            tenantBSession.subscribe(tenantBRoomEventsTopic, mapFrameHandler(tenantBEvents));
            awaitSubscriptionCount(tenantBRoomEventsTopic, 1);

            tenantASubscribeSession.subscribe(tenantBRoomEventsTopic, mapFrameHandler(new LinkedBlockingQueue<>()));
            assertSubscriptionCountRemains(tenantBRoomEventsTopic, 1);

            sendMessage(
                    tenantASendSession,
                    tenantBId,
                    tenantBRoomId,
                    UUID.randomUUID(),
                    "cross tenant stomp attempt"
            );

            assertNoRoomEvent(tenantBEvents);
            assertThat(countMessages(tenantBId, tenantBRoomId)).isZero();
        } finally {
            disconnect(tenantASendSession);
            disconnect(tenantASubscribeSession);
            disconnect(tenantBSession);
            tenantASendClient.close();
            tenantASubscribeClient.close();
            tenantBClient.close();
        }
    }

    @Test
    void cancelled_subscriptions_do_not_receive_events_when_commands_arrive_back_to_back() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        insertActiveRoomWithMembers(tenantId, chatRoomId, memberId, UUID.randomUUID());
        String topic = roomEventsTopic(tenantId, chatRoomId);

        try (RawStompConnection connection = RawStompConnection.open(port, tokenFor(memberId, tenantId))) {
            for (int i = 0; i < 50; i++) {
                connection.send("SUBSCRIBE\nid:cancelled-" + i + "\ndestination:" + topic + "\n\n");
                connection.send("UNSUBSCRIBE\nid:cancelled-" + i + "\n\n");
            }
            connection.send("SUBSCRIBE\nid:current\ndestination:" + topic + "\n\n");
            awaitSubscriptionCount(topic, 1);

            // 같은 연결로 보내야 앞의 구독과 해제를 모두 처리한 뒤에 메시지를 보낸다.
            connection.send("SEND\ndestination:" + MESSAGE_SEND_DESTINATION + "\ncontent-type:application/json\n\n" + """
                    {"tenantId": "%s", "chatRoomId": "%s", "clientMessageId": "%s", "content": "once"}
                    """.formatted(tenantId, chatRoomId, UUID.randomUUID()));

            assertThat(connection.subscriptionsReceiving("MESSAGE_SENT")).containsExactly("current");
        }
    }

    @Test
    void failed_command_does_not_block_the_next_command() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        insertActiveRoomWithMembers(tenantId, chatRoomId, senderId, UUID.randomUUID());
        StompTestClient client = stompClient();
        StompSession session = null;

        try {
            session = connect(client.client(), tokenFor(senderId, tenantId));
            BlockingQueue<Map<String, Object>> errors = new LinkedBlockingQueue<>();
            BlockingQueue<Map<String, Object>> events = new LinkedBlockingQueue<>();
            session.subscribe("/user/queue/chat.errors", mapFrameHandler(errors));
            session.subscribe(roomEventsTopic(tenantId, chatRoomId), mapFrameHandler(events));
            awaitSubscriptionCount("/user/queue/chat.errors", 1);
            awaitSubscriptionCount(roomEventsTopic(tenantId, chatRoomId), 1);

            sendMessage(session, tenantId, UUID.randomUUID(), UUID.randomUUID(), "unknown room");
            sendMessage(session, tenantId, chatRoomId, UUID.randomUUID(), "delivered");

            awaitRoomEvent(events, "MESSAGE_SENT", tenantId, chatRoomId);
            assertThat(errors.poll(10, TimeUnit.SECONDS)).containsEntry("code", "MSG404001");
        } finally {
            disconnect(session);
            client.close();
        }
    }

    @Test
    void rejected_subscription_returns_an_error_frame_and_closes_the_connection() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID nonMemberId = UUID.randomUUID();
        insertActiveRoomWithMembers(tenantId, chatRoomId, UUID.randomUUID(), UUID.randomUUID());
        insertActiveTenantUser(tenantId, nonMemberId, "Non Member");

        try (RawStompConnection connection = RawStompConnection.open(port, tokenFor(nonMemberId, tenantId))) {
            connection.send("SUBSCRIBE\nid:rejected\ndestination:" + roomEventsTopic(tenantId, chatRoomId) + "\n\n");

            assertThat(connection.nextFrame()).startsWith("ERROR");
            connection.awaitClosed();
        }
    }

    @Test
    void stomp_non_member_subscribe_is_rejected() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID memberAId = UUID.randomUUID();
        UUID memberBId = UUID.randomUUID();
        UUID nonMemberId = UUID.randomUUID();
        insertActiveRoomWithMembers(tenantId, chatRoomId, memberAId, memberBId);
        insertActiveTenantUser(tenantId, nonMemberId, "Non Member");

        StompTestClient nonMemberClient = stompClient();
        StompSession nonMemberSession = null;

        try {
            nonMemberSession = connect(nonMemberClient.client(), tokenFor(nonMemberId, tenantId));
            String roomEventsTopic = roomEventsTopic(tenantId, chatRoomId);

            nonMemberSession.subscribe(roomEventsTopic, mapFrameHandler(new LinkedBlockingQueue<>()));

            assertSubscriptionCountRemains(roomEventsTopic, 0);
        } finally {
            disconnect(nonMemberSession);
            nonMemberClient.close();
        }
    }

    @Test
    void subscribing_with_broker_side_destination_does_not_bypass_room_authorization() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID nonMemberId = UUID.randomUUID();
        insertActiveRoomWithMembers(tenantId, chatRoomId, senderId, receiverId);
        insertActiveTenantUser(tenantId, nonMemberId, "Non Member");
        String roomEventsTopic = roomEventsTopic(tenantId, chatRoomId);
        List<String> brokerSideDestinations = List.of(
                "/topic/tenants." + tenantId + ".chat-rooms." + chatRoomId + ".events",
                "/topic/tenants.#",
                "/topic/#",
                "/exchange/amq.topic/#"
        );

        StompTestClient memberClient = stompClient();
        StompTestClient nonMemberClient = stompClient();
        StompSession memberSession = null;

        try {
            memberSession = connect(memberClient.client(), tokenFor(senderId, tenantId));
            BlockingQueue<Map<String, Object>> memberEvents = new LinkedBlockingQueue<>();
            BlockingQueue<Map<String, Object>> leakedEvents = new LinkedBlockingQueue<>();
            memberSession.subscribe(roomEventsTopic, mapFrameHandler(memberEvents));
            awaitSubscriptionCount(roomEventsTopic, 1);

            for (String destination : brokerSideDestinations) {
                connect(nonMemberClient.client(), tokenFor(nonMemberId, tenantId))
                        .subscribe(destination, mapFrameHandler(leakedEvents));
                assertSubscriptionCountRemains(destination, 0);
            }
            sendMessage(memberSession, tenantId, chatRoomId, UUID.randomUUID(), "members only");

            awaitRoomEvent(memberEvents, "MESSAGE_SENT", tenantId, chatRoomId);
            assertNoRoomEvent(leakedEvents);
        } finally {
            disconnect(memberSession);
            memberClient.close();
            nonMemberClient.close();
        }
    }

    @Test
    void stomp_member_subscribe_is_rejected_when_room_cannot_subscribe() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID memberAId = UUID.randomUUID();
        UUID memberBId = UUID.randomUUID();
        insertActiveRoomWithMembers(tenantId, chatRoomId, memberAId, memberBId);
        updateRoomStatus(tenantId, chatRoomId, "PENDING_DELETION");

        StompTestClient memberClient = stompClient();
        StompSession memberSession = null;

        try {
            memberSession = connect(memberClient.client(), tokenFor(memberAId, tenantId));
            String roomEventsTopic = roomEventsTopic(tenantId, chatRoomId);

            memberSession.subscribe(roomEventsTopic, mapFrameHandler(new LinkedBlockingQueue<>()));

            assertSubscriptionCountRemains(roomEventsTopic, 0);
        } finally {
            disconnect(memberSession);
            memberClient.close();
        }
    }

    void awaitSubscriptionCount(String destination, int expectedCount) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (subscriptionCount(destination) >= expectedCount) {
                return;
            }
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(25));
        }

        assertThat(subscriptionCount(destination))
                .as("STOMP subscription count for %s", destination)
                .isGreaterThanOrEqualTo(expectedCount);
    }

    private void awaitNoSubscription(String destination) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (subscriptionCount(destination) > 0) {
            assertThat(System.nanoTime()).as("sessions of %s closed", destination).isLessThan(deadline);
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(25));
        }
    }

    private long subscriptionCount(String destination) {
        return simpUserRegistry.findSubscriptions(subscription -> destination.equals(subscription.getDestination()))
                .size();
    }

    private void assertSubscriptionCountRemains(String destination, int expectedCount) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (System.nanoTime() < deadline) {
            assertThat(subscriptionCount(destination))
                    .as("STOMP subscription count for %s", destination)
                    .isLessThanOrEqualTo(expectedCount);
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(25));
        }

        assertThat(subscriptionCount(destination))
                .as("STOMP subscription count for %s", destination)
                .isEqualTo(expectedCount);
    }

    private StompTestClient stompClient() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("stomp-test-");
        scheduler.initialize();

        WebSocketStompClient stompClient = new WebSocketStompClient(new StandardWebSocketClient());
        stompClient.setTaskScheduler(scheduler);
        stompClient.setMessageConverter(new JacksonJsonMessageConverter());
        return new StompTestClient(stompClient, scheduler);
    }

    private StompSession connect(WebSocketStompClient stompClient, String accessToken) throws Exception {
        StompHeaders connectHeaders = new StompHeaders();
        connectHeaders.add(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);

        return stompClient.connectAsync(
                "ws://localhost:" + port + "/ws",
                new WebSocketHttpHeaders(),
                connectHeaders,
                new StompSessionHandlerAdapter() {
                }
        ).get(5, TimeUnit.SECONDS);
    }

    private StompFrameHandler destinationFrameHandler(BlockingQueue<String> destinations) {
        return new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return Map.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                destinations.offer(headers.getDestination());
            }
        };
    }

    private StompFrameHandler mapFrameHandler(BlockingQueue<Map<String, Object>> queue) {
        return new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return Map.class;
            }

            @Override
            @SuppressWarnings("unchecked")
            public void handleFrame(StompHeaders headers, Object payload) {
                queue.offer((Map<String, Object>) payload);
            }
        };
    }

    private void sendMessage(
            StompSession session,
            UUID tenantId,
            UUID chatRoomId,
            UUID clientMessageId,
            String content
    ) {
        session.send(MESSAGE_SEND_DESTINATION, Map.of(
                "tenantId", tenantId.toString(),
                "chatRoomId", chatRoomId.toString(),
                "clientMessageId", clientMessageId.toString(),
                "content", content
        ));
    }

    private void editMessage(
            StompSession session,
            UUID tenantId,
            UUID chatRoomId,
            UUID messageId,
            String newContent
    ) {
        session.send(MESSAGE_EDIT_DESTINATION, Map.of(
                "tenantId", tenantId.toString(),
                "chatRoomId", chatRoomId.toString(),
                "messageId", messageId.toString(),
                "newContent", newContent
        ));
    }

    private void deleteMessage(
            StompSession session,
            UUID tenantId,
            UUID chatRoomId,
            UUID messageId
    ) {
        session.send(MESSAGE_DELETE_DESTINATION, Map.of(
                "tenantId", tenantId.toString(),
                "chatRoomId", chatRoomId.toString(),
                "messageId", messageId.toString()
        ));
    }

    private Map<String, Object> awaitRoomEvent(
            BlockingQueue<Map<String, Object>> events,
            String expectedType,
            UUID tenantId,
            UUID chatRoomId
    ) throws InterruptedException {
        Map<String, Object> event = events.poll(10, TimeUnit.SECONDS);

        assertThat(event).as("room event %s", expectedType).isNotNull();
        assertThat(event.get("type")).isEqualTo(expectedType);
        assertThat(event.get("tenantId")).isEqualTo(tenantId.toString());
        assertThat(event.get("chatRoomId")).isEqualTo(chatRoomId.toString());
        assertThat(((Number) event.get("sequence")).longValue()).isEqualTo(1L);

        return event;
    }

    private void assertNoRoomEvent(BlockingQueue<Map<String, Object>> events) throws InterruptedException {
        assertThat(events.poll(NO_EVENT_TIMEOUT_SECONDS, TimeUnit.SECONDS)).isNull();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> payload(Map<String, Object> event) {
        return (Map<String, Object>) event.get("payload");
    }

    private void assertMessageEditedPayload(
            Map<String, Object> payload,
            UUID messageId,
            UUID chatRoomId,
            String content
    ) {
        assertThat(payload.get("messageId")).isEqualTo(messageId.toString());
        assertThat(payload.get("chatRoomId")).isEqualTo(chatRoomId.toString());
        assertThat(((Number) payload.get("sequence")).longValue()).isEqualTo(1L);
        assertThat(payload.get("content")).isEqualTo(content);
        assertThat(payload.get("updatedAt")).isNotNull();
    }

    private void assertMessageDeletedPayload(
            Map<String, Object> payload,
            UUID messageId,
            UUID chatRoomId
    ) {
        assertThat(payload.get("messageId")).isEqualTo(messageId.toString());
        assertThat(payload.get("chatRoomId")).isEqualTo(chatRoomId.toString());
        assertThat(((Number) payload.get("sequence")).longValue()).isEqualTo(1L);
        assertThat(payload.get("deletedAt")).isNotNull();
    }

    private String tokenFor(UUID userId, UUID tenantId, String... roles) throws Exception {
        URI uri = URI.create(
                "http://localhost:" + port + "/dev/token?userId=" + userId + "&tenantId=" + tenantId
                        + "&role=" + String.join("&role=", roles)
        );
        HttpRequest request = HttpRequest.newBuilder(uri).GET().build();
        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        return extractAccessToken(response.body());
    }

    private String extractAccessToken(String responseBody) {
        java.util.regex.Matcher matcher = Pattern.compile("\"accessToken\"\\s*:\\s*\"([^\"]+)\"")
                .matcher(responseBody);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private HttpResponse<String> authenticatedGet(String path, String accessToken) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .GET()
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> authenticatedDelete(String path, String accessToken) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .DELETE()
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    private void disableUser(UUID tenantId, UUID userId) throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE tenant_user SET status = 'DISABLED' WHERE tenant_id = ? AND id = ?")) {
            statement.setObject(1, tenantId);
            statement.setObject(2, userId);
            assertThat(statement.executeUpdate()).isEqualTo(1);
        }
    }

    private long storedMessageVersion(UUID messageId) throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT version FROM message WHERE id = ?")) {
            statement.setObject(1, messageId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertThat(resultSet.next()).isTrue();
                return resultSet.getLong(1);
            }
        }
    }

    private long aggregateVersion(Map<String, Object> event) {
        return ((Number) event.get("aggregateVersion")).longValue();
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private HttpResponse<String> authenticatedPost(String path, String body, String accessToken) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    private void insertActiveTenantWithUser(UUID tenantId, UUID userId, String name) throws Exception {
        OffsetDateTime now = OffsetDateTime.parse("2026-04-08T00:00:00Z");

        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                insertActiveTenant(connection, tenantId, now);
                insertActiveUser(connection, tenantId, userId, name, now);
                connection.commit();
            } catch (Exception e) {
                connection.rollback();
                throw e;
            }
        }
    }

    private void insertActiveTenantUser(UUID tenantId, UUID userId, String name) throws Exception {
        OffsetDateTime now = OffsetDateTime.parse("2026-04-08T00:00:00Z");

        try (Connection connection = dataSource.getConnection()) {
            insertActiveUser(connection, tenantId, userId, name, now);
        }
    }

    private void insertActiveRoomWithMembers(UUID tenantId, UUID chatRoomId, UUID senderId, UUID receiverId)
            throws Exception {
        OffsetDateTime now = OffsetDateTime.parse("2026-04-08T00:00:00Z");

        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                insertActiveTenant(connection, tenantId, now);
                insertActiveUser(connection, tenantId, senderId, "Sender", now);
                insertActiveUser(connection, tenantId, receiverId, "Receiver", now);
                insertActiveRoom(connection, tenantId, chatRoomId, senderId, now);
                insertActiveMember(connection, tenantId, chatRoomId, senderId, now);
                insertActiveMember(connection, tenantId, chatRoomId, receiverId, now);
                connection.commit();
            } catch (Exception e) {
                connection.rollback();
                throw e;
            }
        }
    }

    private void insertActiveTenant(Connection connection, UUID tenantId, OffsetDateTime now) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO pabal_tenant (
                            id,
                            name,
                            status,
                            version,
                            created_at,
                            updated_at
                        )
                        VALUES (?, 'mvp-tenant', 'ACTIVE', 0, ?, ?)
                        """)) {
            statement.setObject(1, tenantId);
            statement.setObject(2, now);
            statement.setObject(3, now);
            statement.executeUpdate();
        }
    }

    private void insertActiveUser(
            Connection connection,
            UUID tenantId,
            UUID userId,
            String name,
            OffsetDateTime now
    ) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO tenant_user (
                            id,
                            tenant_id,
                            name,
                            status,
                            version,
                            created_at,
                            updated_at
                        )
                        VALUES (?, ?, ?, 'ACTIVE', 0, ?, ?)
                        """)) {
            statement.setObject(1, userId);
            statement.setObject(2, tenantId);
            statement.setString(3, name);
            statement.setObject(4, now);
            statement.setObject(5, now);
            statement.executeUpdate();
        }
    }

    private void insertActiveRoom(
            Connection connection,
            UUID tenantId,
            UUID chatRoomId,
            UUID senderId,
            OffsetDateTime now
    ) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO chat_room (
                            id,
                            type,
                            name,
                            created_by,
                            tenant_id,
                            is_private,
                            status,
                            last_message_sequence,
                            version,
                            created_at,
                            updated_at
                        )
                        VALUES (?, 'GROUP', 'mvp-room', ?, ?, false, 'ACTIVE', 0, 0, ?, ?)
                        """)) {
            statement.setObject(1, chatRoomId);
            statement.setObject(2, senderId);
            statement.setObject(3, tenantId);
            statement.setObject(4, now);
            statement.setObject(5, now);
            statement.executeUpdate();
        }
    }

    private void insertActiveMember(
            Connection connection,
            UUID tenantId,
            UUID chatRoomId,
            UUID userId,
            OffsetDateTime joinedAt
    )
            throws Exception {
        try (PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO chat_room_member (
                            id,
                            tenant_id,
                            chat_room_id,
                            user_id,
                            last_read_sequence,
                            joined_at,
                            version,
                            created_at,
                            updated_at
                        )
                        VALUES (?, ?, ?, ?, 0, ?, 0, ?, ?)
                        """)) {
            statement.setObject(1, UUID.randomUUID());
            statement.setObject(2, tenantId);
            statement.setObject(3, chatRoomId);
            statement.setObject(4, userId);
            statement.setObject(5, joinedAt);
            statement.setObject(6, joinedAt);
            statement.setObject(7, joinedAt);
            statement.executeUpdate();
        }
    }

    private void updateRoomStatus(UUID tenantId, UUID chatRoomId, String status) throws Exception {
        OffsetDateTime now = OffsetDateTime.parse("2026-04-08T00:05:00Z");

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     UPDATE chat_room
                     SET status = ?,
                         scheduled_deletion_at = CASE
                             WHEN ? = 'PENDING_DELETION' THEN ?
                             ELSE scheduled_deletion_at
                         END,
                         updated_at = ?
                     WHERE tenant_id = ?
                       AND id = ?
                     """)) {
            statement.setString(1, status);
            statement.setString(2, status);
            statement.setObject(3, now.plusDays(30));
            statement.setObject(4, now);
            statement.setObject(5, tenantId);
            statement.setObject(6, chatRoomId);

            assertThat(statement.executeUpdate()).isEqualTo(1);
        }
    }

    private MessageRow findMessage(UUID tenantId, UUID chatRoomId, UUID messageId) throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT content, status, deleted_at
                     FROM message
                     WHERE tenant_id = ?
                       AND chat_room_id = ?
                       AND id = ?
                     """)) {
            statement.setObject(1, tenantId);
            statement.setObject(2, chatRoomId);
            statement.setObject(3, messageId);

            try (ResultSet resultSet = statement.executeQuery()) {
                assertThat(resultSet.next()).isTrue();
                return new MessageRow(
                        resultSet.getString("content"),
                        resultSet.getString("status"),
                        resultSet.getObject("deleted_at", OffsetDateTime.class)
                );
            }
        }
    }

    private long countMessages(UUID tenantId, UUID chatRoomId) throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT count(*)
                     FROM message
                     WHERE tenant_id = ?
                       AND chat_room_id = ?
                     """)) {
            statement.setObject(1, tenantId);
            statement.setObject(2, chatRoomId);

            try (ResultSet resultSet = statement.executeQuery()) {
                assertThat(resultSet.next()).isTrue();
                return resultSet.getLong(1);
            }
        }
    }

    private String roomEventsTopic(UUID tenantId, UUID chatRoomId) {
        return "/topic/tenants/" + tenantId + "/chat-rooms/" + chatRoomId + "/events";
    }

    private void disconnect(StompSession session) {
        if (session != null && session.isConnected()) {
            session.disconnect();
        }
    }

    /** 해제한 구독으로 온 frame은 StompSession이 버리므로, 받은 frame을 그대로 확인할 때 쓴다. */
    private static final class RawStompConnection implements WebSocket.Listener, AutoCloseable {

        private final BlockingQueue<String> frames = new LinkedBlockingQueue<>();
        private final CountDownLatch closed = new CountDownLatch(1);
        private final StringBuilder partialFrame = new StringBuilder();
        private final HttpClient httpClient = HttpClient.newHttpClient();
        private WebSocket socket;

        static RawStompConnection open(int port, String accessToken) throws Exception {
            RawStompConnection connection = new RawStompConnection();
            connection.socket = connection.httpClient.newWebSocketBuilder()
                    .subprotocols("v12.stomp")
                    .buildAsync(URI.create("ws://localhost:" + port + "/ws"), connection)
                    .get(5, TimeUnit.SECONDS);
            connection.send("CONNECT\naccept-version:1.2\nAuthorization:Bearer " + accessToken + "\n\n");
            assertThat(connection.nextFrame()).startsWith("CONNECTED");
            return connection;
        }

        void send(String frame) throws Exception {
            socket.sendText(frame + "\0", true).get(5, TimeUnit.SECONDS);
        }

        String nextFrame() throws InterruptedException {
            return frames.poll(5, TimeUnit.SECONDS);
        }

        /* 중복된 event는 거의 동시에 오므로 첫 event를 받은 뒤 잠시 더 기다린다 */
        List<String> subscriptionsReceiving(String eventType) throws InterruptedException {
            List<String> subscriptions = new ArrayList<>();
            String frame = frames.poll(10, TimeUnit.SECONDS);
            while (frame != null) {
                if (frame.contains(eventType)) {
                    subscriptions.add(frame.lines()
                            .filter(line -> line.startsWith("subscription:"))
                            .map(line -> line.substring("subscription:".length()))
                            .findFirst()
                            .orElseThrow());
                }
                frame = frames.poll(NO_EVENT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            }
            return subscriptions;
        }

        void awaitClosed() throws InterruptedException {
            assertThat(closed.await(5, TimeUnit.SECONDS)).as("connection closed").isTrue();
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            partialFrame.append(data);
            if (last) {
                frames.add(partialFrame.toString());
                partialFrame.setLength(0);
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            closed.countDown();
            return null;
        }

        @Override
        public void close() {
            socket.abort();
            httpClient.shutdownNow();
        }
    }

    private record MessageRow(
            String content,
            String status,
            OffsetDateTime deletedAt
    ) {}

    private record StompTestClient(
            WebSocketStompClient client,
            ThreadPoolTaskScheduler scheduler
    ) implements AutoCloseable {

        @Override
        public void close() {
            client.stop();
            scheduler.shutdown();
        }
    }
}
