package com.polarishb.pabal.messenger.integration;

import com.polarishb.pabal.messenger.application.command.handler.LeaveRoomCommandHandler;
import com.polarishb.pabal.messenger.application.command.input.GetOrCreateDirectRoomCommand;
import com.polarishb.pabal.messenger.application.command.input.LeaveRoomCommand;
import com.polarishb.pabal.messenger.application.command.output.SendMessageResult;
import com.polarishb.pabal.messenger.application.facade.DirectMessageFacade;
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
