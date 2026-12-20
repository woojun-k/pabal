package com.polarishb.pabal.messenger.integration;

import com.polarishb.pabal.messenger.application.command.handler.LeaveRoomCommandHandler;
import com.polarishb.pabal.messenger.application.command.input.GetOrCreateDirectRoomCommand;
import com.polarishb.pabal.messenger.application.command.input.LeaveRoomCommand;
import com.polarishb.pabal.messenger.application.command.input.SendMessageCommand;
import com.polarishb.pabal.messenger.application.command.input.SendReplyCommand;
import com.polarishb.pabal.messenger.application.command.output.SendMessageResult;
import com.polarishb.pabal.messenger.application.facade.DirectMessageFacade;
import com.polarishb.pabal.messenger.application.facade.RoomMessageFacade;
import com.polarishb.pabal.messenger.application.service.ChatRoomCreationSupport;
import com.polarishb.pabal.messenger.domain.model.ChatRoom;
import com.polarishb.pabal.support.PabalSpringBootIntegrationTest;
import com.polarishb.pabal.tenant.application.command.handler.CreateTenantCommandHandler;
import com.polarishb.pabal.tenant.application.command.input.CreateTenantCommand;
import com.polarishb.pabal.user.application.command.handler.CreateUserCommandHandler;
import com.polarishb.pabal.user.application.command.input.CreateUserCommand;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@PabalSpringBootIntegrationTest
class DirectMessageIntegrationTest {

    @Autowired
    private DirectMessageFacade directMessages;
    @Autowired
    private RoomMessageFacade roomMessages;
    @Autowired
    private ChatRoomCreationSupport roomCreation;
    @Autowired
    private LeaveRoomCommandHandler leaveRoom;
    @Autowired
    private CreateTenantCommandHandler createTenant;
    @Autowired
    private CreateUserCommandHandler createUser;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private UUID tenantId;
    private UUID aliceId;
    private UUID bobId;

    @BeforeEach
    void setUp() {
        tenantId = createTenant.handle(new CreateTenantCommand("Tenant")).tenantId();
        aliceId = newUser();
        bobId = newUser();
    }

    @Test
    void first_message_opens_the_room_that_later_messages_use() {
        SendMessageResult first = send(aliceId, bobId, "안녕");
        SendMessageResult answer = send(bobId, aliceId, "반가워");

        assertThat(answer.chatRoomId()).isEqualTo(first.chatRoomId());
        assertThat(answer.sequence()).isEqualTo(2L);
        assertThat(roomCount()).isEqualTo(1);
    }

    @Test
    void room_is_not_created_when_the_first_message_cannot_be_sent() {
        assertThatThrownBy(() -> send(aliceId, bobId, " ")).isInstanceOf(RuntimeException.class);

        assertThat(roomCount()).isZero();
    }

    @Test
    void member_who_left_returns_only_when_the_message_is_sent() {
        UUID chatRoomId = send(aliceId, bobId, "안녕").chatRoomId();
        leaveRoom.handle(new LeaveRoomCommand(tenantId, chatRoomId, aliceId));

        assertThatThrownBy(() -> send(aliceId, bobId, " ")).isInstanceOf(RuntimeException.class);
        assertThat(isActiveMember(chatRoomId, aliceId)).isFalse();

        assertThat(send(aliceId, bobId, "다시 안녕").chatRoomId()).isEqualTo(chatRoomId);
        assertThat(isActiveMember(chatRoomId, aliceId)).isTrue();
    }

    @Test
    void partner_who_left_returns_with_only_the_new_message_unread() {
        SendMessageResult first = send(aliceId, bobId, "안녕");
        UUID chatRoomId = first.chatRoomId();

        leave(chatRoomId, bobId);
        sendToRoom(chatRoomId, aliceId, "방에서 보낸 글");
        assertThat(isActiveMember(chatRoomId, bobId)).isTrue();
        assertThat(lastReadSequence(chatRoomId, bobId)).isEqualTo(1);

        leave(chatRoomId, bobId);
        roomMessages.reply(new SendReplyCommand(
                tenantId, aliceId, chatRoomId, UUID.randomUUID(), first.messageId(), "답글"));
        assertThat(isActiveMember(chatRoomId, bobId)).isTrue();
        assertThat(lastReadSequence(chatRoomId, bobId)).isEqualTo(2);

        leave(chatRoomId, bobId);
        send(aliceId, bobId, "상대를 골라 보낸 글");
        assertThat(isActiveMember(chatRoomId, bobId)).isTrue();
        assertThat(lastReadSequence(chatRoomId, bobId)).isEqualTo(3);
    }

    @Test
    void partner_who_left_stays_out_when_the_message_cannot_be_sent() {
        UUID chatRoomId = send(aliceId, bobId, "안녕").chatRoomId();
        leave(chatRoomId, bobId);

        assertThatThrownBy(() -> sendToRoom(chatRoomId, aliceId, " ")).isInstanceOf(RuntimeException.class);
        assertThat(isActiveMember(chatRoomId, bobId)).isFalse();

        leave(chatRoomId, aliceId);
        assertThatThrownBy(() -> sendToRoom(chatRoomId, aliceId, "나간 방에 보낸 글")).isInstanceOf(RuntimeException.class);
        assertThat(isActiveMember(chatRoomId, aliceId)).isFalse();
        assertThat(isActiveMember(chatRoomId, bobId)).isFalse();
    }

    @Test
    void retry_of_a_stored_message_does_not_bring_the_partner_back() {
        UUID messageKey = UUID.randomUUID();
        UUID replyKey = UUID.randomUUID();
        SendMessageResult first = send(aliceId, bobId, messageKey, "안녕");
        UUID chatRoomId = first.chatRoomId();
        SendReplyCommand reply = new SendReplyCommand(
                tenantId, aliceId, chatRoomId, replyKey, first.messageId(), "답글");
        roomMessages.reply(reply);
        leave(chatRoomId, bobId);

        assertThat(List.of(
                send(aliceId, bobId, messageKey, "안녕"),
                roomMessages.send(new SendMessageCommand(tenantId, aliceId, chatRoomId, messageKey, "안녕")),
                roomMessages.reply(reply)
        )).extracting(SendMessageResult::isDuplicated).containsOnly(true);
        assertThat(isActiveMember(chatRoomId, bobId)).isFalse();

        sendToRoom(chatRoomId, aliceId, "새 메시지");
        assertThat(isActiveMember(chatRoomId, bobId)).isTrue();
    }

    @Test
    void retry_during_the_first_request_does_not_bring_the_partner_back() {
        UUID chatRoomId = send(aliceId, bobId, "안녕").chatRoomId();
        SendMessageCommand command = new SendMessageCommand(
                tenantId, aliceId, chatRoomId, UUID.randomUUID(), "아직 커밋되지 않은 글");

        CompletableFuture<SendMessageResult> retry = new TransactionTemplate(transactionManager).execute(status -> {
            roomMessages.send(command);
            CompletableFuture.runAsync(() -> leave(chatRoomId, bobId)).orTimeout(10, TimeUnit.SECONDS).join();
            CompletableFuture<SendMessageResult> started = CompletableFuture.supplyAsync(() -> roomMessages.send(command));
            awaitLockWaits(1);
            return started;
        });

        assertThat(retry.orTimeout(10, TimeUnit.SECONDS).join().isDuplicated()).isTrue();
        assertThat(isActiveMember(chatRoomId, bobId)).isFalse();
    }

    @Test
    void group_member_who_left_stays_out_when_others_send() {
        UUID groupId = new TransactionTemplate(transactionManager).execute(status -> roomCreation.create(
                ChatRoom.createGroup("그룹", aliceId, tenantId, Instant.now()), List.of(bobId, newUser()))).state().id();
        leave(groupId, bobId);

        sendToRoom(groupId, aliceId, "안녕");

        assertThat(isActiveMember(groupId, bobId)).isFalse();
    }

    @Test
    void both_users_who_left_can_write_to_each_other_at_once() {
        UUID chatRoomId = send(aliceId, bobId, "안녕").chatRoomId();
        leave(chatRoomId, aliceId);
        leave(chatRoomId, bobId);

        List<CompletableFuture<SendMessageResult>> requests =
                new TransactionTemplate(transactionManager).execute(status -> {
                    jdbc.queryForList("select user_id from chat_room_member where chat_room_id = ? for update", chatRoomId);
                    List<CompletableFuture<SendMessageResult>> started = List.of(
                            CompletableFuture.supplyAsync(() -> send(aliceId, bobId, "나 왔어")),
                            CompletableFuture.supplyAsync(() -> send(bobId, aliceId, "나도"))
                    );
                    awaitLockWaits(2);
                    return started;
                });

        assertThat(requests.stream().map(request -> request.orTimeout(10, TimeUnit.SECONDS).join()).toList())
                .extracting(SendMessageResult::sequence).containsExactlyInAnyOrder(2L, 3L);
        assertThat(isActiveMember(chatRoomId, aliceId)).isTrue();
        assertThat(isActiveMember(chatRoomId, bobId)).isTrue();
    }

    @Test
    void simultaneous_first_messages_from_both_users_share_one_room() {
        List<SendMessageResult> results = sendTogether(
                () -> send(aliceId, bobId, "제가 먼저"),
                () -> send(bobId, aliceId, "아니 제가 먼저")
        );

        assertThat(results).extracting(SendMessageResult::chatRoomId).containsOnly(results.getFirst().chatRoomId());
        assertThat(results).extracting(SendMessageResult::sequence).containsExactlyInAnyOrder(1L, 2L);
        assertThat(roomCount()).isEqualTo(1);
    }

    @Test
    void same_first_message_sent_twice_at_once_is_stored_once() {
        UUID clientMessageId = UUID.randomUUID();
        Supplier<SendMessageResult> request = () -> send(aliceId, bobId, clientMessageId, "안녕");

        List<SendMessageResult> results = sendTogether(request, request);

        assertThat(results).extracting(SendMessageResult::messageId).containsOnly(results.getFirst().messageId());
        assertThat(results).extracting(SendMessageResult::isDuplicated).containsExactlyInAnyOrder(false, true);
        assertThat(roomCount()).isEqualTo(1);
    }

    /** mapping을 저장하지 못하게 막아, 두 요청이 모두 방이 없다고 판단한 뒤에 저장하게 한다. */
    private List<SendMessageResult> sendTogether(Supplier<SendMessageResult> first, Supplier<SendMessageResult> second) {
        List<CompletableFuture<SendMessageResult>> requests =
                new TransactionTemplate(transactionManager).execute(status -> {
                    jdbc.execute("LOCK TABLE direct_chat_mapping IN SHARE MODE");
                    List<CompletableFuture<SendMessageResult>> started = List.of(
                            CompletableFuture.supplyAsync(first),
                            CompletableFuture.supplyAsync(second)
                    );
                    awaitLockWaits(2);
                    return started;
                });
        return requests.stream().map(request -> request.orTimeout(10, TimeUnit.SECONDS).join()).toList();
    }

    private void awaitLockWaits(int expected) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (count("""
                select count(*) from pg_stat_activity
                 where datname = current_database() and wait_event_type = 'Lock'
                """) < expected) {
            assertThat(System.nanoTime()).as("requests waiting to store the mapping").isLessThan(deadline);
            Thread.onSpinWait();
        }
    }

    private SendMessageResult send(UUID senderId, UUID participantId, String content) {
        return send(senderId, participantId, UUID.randomUUID(), content);
    }

    private SendMessageResult send(UUID senderId, UUID participantId, UUID clientMessageId, String content) {
        return directMessages.send(
                new GetOrCreateDirectRoomCommand(tenantId, senderId, participantId), clientMessageId, content, List.of());
    }

    private void sendToRoom(UUID chatRoomId, UUID senderId, String content) {
        roomMessages.send(new SendMessageCommand(tenantId, senderId, chatRoomId, UUID.randomUUID(), content));
    }

    private void leave(UUID chatRoomId, UUID userId) {
        leaveRoom.handle(new LeaveRoomCommand(tenantId, chatRoomId, userId));
    }

    private int lastReadSequence(UUID chatRoomId, UUID userId) {
        return count("select last_read_sequence from chat_room_member where chat_room_id = ? and user_id = ?",
                chatRoomId, userId);
    }

    private UUID newUser() {
        UUID id = UUID.randomUUID();
        createUser.handle(new CreateUserCommand(id, tenantId, "User", null));
        return id;
    }

    private int roomCount() {
        return count("select count(*) from chat_room where tenant_id = ?", tenantId);
    }

    private boolean isActiveMember(UUID chatRoomId, UUID userId) {
        return count("select count(*) from chat_room_member where chat_room_id = ? and user_id = ? and left_at is null",
                chatRoomId, userId) == 1;
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }
}
