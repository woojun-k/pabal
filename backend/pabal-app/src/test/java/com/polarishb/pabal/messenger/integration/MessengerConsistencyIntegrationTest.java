package com.polarishb.pabal.messenger.integration;

import java.util.List;
import com.polarishb.pabal.messenger.domain.model.vo.MessageContent;
import com.polarishb.pabal.messenger.application.command.handler.DeleteDueRoomsCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.JoinRoomCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.LeaveRoomCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.MarkReadCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.ScheduleRoomDeletionCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.SendMessageCommandHandler;
import com.polarishb.pabal.messenger.application.command.input.DeleteDueRoomsCommand;
import com.polarishb.pabal.messenger.application.command.input.JoinRoomCommand;
import com.polarishb.pabal.messenger.application.command.input.LeaveRoomCommand;
import com.polarishb.pabal.messenger.application.command.input.MarkReadCommand;
import com.polarishb.pabal.messenger.application.command.input.ScheduleRoomDeletionCommand;
import com.polarishb.pabal.messenger.application.command.input.SendMessageCommand;
import com.polarishb.pabal.messenger.application.command.output.DeleteDueRoomsResult;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomRepository;
import com.polarishb.pabal.messenger.application.query.handler.ListMessagesHandler;
import com.polarishb.pabal.messenger.application.query.handler.ListRoomsHandler;
import com.polarishb.pabal.messenger.application.query.input.ListMessagesQuery;
import com.polarishb.pabal.messenger.application.query.input.ListRoomsQuery;
import com.polarishb.pabal.messenger.application.service.MessageSendSupport;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import com.polarishb.pabal.messenger.domain.exception.MemberNotActiveException;
import com.polarishb.pabal.messenger.domain.exception.RoomJoinForbiddenException;
import com.polarishb.pabal.messenger.domain.exception.RoomOperationNotAllowedException;
import com.polarishb.pabal.messenger.domain.model.Message;
import com.polarishb.pabal.security.authentication.PabalPrincipal;
import com.polarishb.pabal.security.context.CurrentAuthentication;
import com.polarishb.pabal.security.context.CurrentAuthenticationScope;
import com.polarishb.pabal.support.PabalSpringBootIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@PabalSpringBootIntegrationTest
class MessengerConsistencyIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private ChatRoomRepository rooms;
    @Autowired
    private MessageSendSupport messageSendSupport;
    @Autowired
    private SendMessageCommandHandler sendMessage;
    @Autowired
    private LeaveRoomCommandHandler leaveRoom;
    @Autowired
    private JoinRoomCommandHandler joinRoom;
    @Autowired
    private MarkReadCommandHandler markRead;
    @Autowired
    private ListMessagesHandler listMessages;
    @Autowired
    private ListRoomsHandler listRooms;

    @Autowired
    private DeleteDueRoomsCommandHandler deleteDueRooms;
    @Autowired
    private ScheduleRoomDeletionCommandHandler scheduleRoomDeletion;
    @Autowired
    private CurrentAuthenticationScope authenticationScope;

    private final UUID tenantId = UUID.randomUUID();
    private final UUID workspaceId = UUID.randomUUID();
    private final UUID channelId = UUID.randomUUID();
    private final UUID memberId = UUID.randomUUID();
    private final UUID otherMemberId = UUID.randomUUID();

    @BeforeEach
    void createPublicChannel() {
        jdbc.update("""
                insert into pabal_tenant(id, name, status, version, created_at, updated_at)
                values (?, 'tenant', 'ACTIVE', 0, now(), now())
                """, tenantId);
        insertTenantUser(memberId);
        insertTenantUser(otherMemberId);
        jdbc.update("""
                insert into workspace(id, tenant_id, name, status, created_by, version, created_at, updated_at)
                values (?, ?, 'workspace', 'ACTIVE', ?, 0, now(), now())
                """, workspaceId, tenantId, memberId);
        insertWorkspaceMember(memberId);
        insertWorkspaceMember(otherMemberId);
        jdbc.update("""
                insert into chat_room(id, type, name, created_by, tenant_id, workspace_id, is_private, status,
                                      last_message_sequence, version, created_at, updated_at)
                values (?, 'CHANNEL', 'general', ?, ?, ?, false, 'ACTIVE', 0, 0, now(), now())
                """, channelId, memberId, tenantId, workspaceId);
        insertRoomMember(memberId);
        insertRoomMember(otherMemberId);
    }

    @Test
    void room_update_from_stale_snapshot_keeps_sequence_committed_by_concurrent_send() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            PersistedChatRoom stale = rooms.findByTenantIdAndId(tenantId, channelId).orElseThrow();
            CompletableFuture.runAsync(() -> send(memberId)).join();
            rooms.update(stale.withChatRoom(stale.chatRoom().scheduleForDeletion(Instant.now(), 30)));
        });

        PersistedChatRoom room = rooms.findByTenantIdAndId(tenantId, channelId).orElseThrow();
        assertThat(room.state().status().name()).isEqualTo("PENDING_DELETION");
        assertThat(room.state().lastMessageSequence()).isEqualTo(1L);
        assertThat(room.state().lastMessageId()).isNotNull();
    }

    @Test
    void message_write_is_rejected_when_sender_left_after_access_check() {
        PersistedChatRoom checkedRoom = rooms.findByTenantIdAndId(tenantId, channelId).orElseThrow();
        leaveRoom.handle(new LeaveRoomCommand(tenantId, channelId, memberId));

        assertThatThrownBy(() -> messageSendSupport.send(checkedRoom, newMessage(memberId), List.of()))
                .isInstanceOf(MemberNotActiveException.class);

        assertThat(messageCount()).isZero();
        assertThat(lastMessageSequence()).isZero();
    }

    @Test
    void message_write_is_rejected_when_room_was_scheduled_for_deletion_after_access_check() {
        PersistedChatRoom checkedRoom = rooms.findByTenantIdAndId(tenantId, channelId).orElseThrow();
        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                rooms.update(checkedRoom.withChatRoom(checkedRoom.chatRoom().scheduleForDeletion(Instant.now(), 30))));

        assertThatThrownBy(() -> messageSendSupport.send(checkedRoom, newMessage(memberId), List.of()))
                .isInstanceOf(RoomOperationNotAllowedException.class);

        assertThat(messageCount()).isZero();
        assertThat(lastMessageSequence()).isZero();
    }

    @Test
    void message_write_waits_for_leave_in_progress_and_is_rejected_once_it_commits() throws Exception {
        PersistedChatRoom checkedRoom = rooms.findByTenantIdAndId(tenantId, channelId).orElseThrow();
        CompletableFuture<Void> write = new TransactionTemplate(transactionManager).execute(status -> {
            leaveRoom.handle(new LeaveRoomCommand(tenantId, channelId, memberId));
            CompletableFuture<Void> started = CompletableFuture.runAsync(
                    () -> messageSendSupport.send(checkedRoom, newMessage(memberId), List.of())
            );
            assertThatThrownBy(() -> started.get(1, TimeUnit.SECONDS))
                    .isInstanceOf(java.util.concurrent.TimeoutException.class);
            return started;
        });

        assertThatThrownBy(() -> write.get(10, TimeUnit.SECONDS)).hasCauseInstanceOf(MemberNotActiveException.class);
        assertThat(messageCount()).isZero();
    }

    @Test
    void overlapping_reads_both_succeed_and_keep_the_furthest_position() throws Exception {
        send(memberId);
        send(memberId);

        readWhileAnotherReadIsInProgress(1L, 2L);
        assertThat(lastReadSequence(otherMemberId)).isEqualTo(2L);

        readWhileAnotherReadIsInProgress(2L, 1L);
        assertThat(lastReadSequence(otherMemberId)).isEqualTo(2L);
    }

    @Test
    void leaving_waits_for_a_read_in_progress_and_succeeds() throws Exception {
        send(memberId);

        CompletableFuture<Void> leave = new TransactionTemplate(transactionManager).execute(status -> {
            read(1L);
            CompletableFuture<Void> started = CompletableFuture.runAsync(
                    () -> leaveRoom.handle(new LeaveRoomCommand(tenantId, channelId, otherMemberId)));
            assertThatThrownBy(() -> started.get(1, TimeUnit.SECONDS))
                    .isInstanceOf(java.util.concurrent.TimeoutException.class);
            return started;
        });
        leave.get(10, TimeUnit.SECONDS);

        assertThatThrownBy(() -> send(otherMemberId)).isInstanceOf(MemberNotActiveException.class);
        assertThat(lastReadSequence(otherMemberId)).isEqualTo(1L);
    }

    @Test
    void channel_is_deleted_only_after_its_scheduled_deletion_time() {
        scheduleDeletionAt(Instant.now().plusSeconds(3600));
        deleteDueRooms.handle(new DeleteDueRoomsCommand(100));
        assertThat(channelStatus()).isEqualTo("PENDING_DELETION");

        scheduleDeletionAt(Instant.now().minusSeconds(1));
        deleteDueRooms.handle(new DeleteDueRoomsCommand(100));
        assertThat(channelStatus()).isEqualTo("DELETED");
    }

    @Test
    void failure_of_one_due_channel_does_not_undo_or_stop_the_others() {
        UUID failingId = insertDueChannel("failing", Instant.now().minusSeconds(20));
        UUID laterId = insertDueChannel("later", Instant.now().minusSeconds(10));
        scheduleDeletionAt(Instant.now().minusSeconds(30));
        jdbc.execute("""
                create function reject_deletion() returns trigger language plpgsql as
                'begin raise exception ''deletion rejected''; end'
                """);
        jdbc.execute("""
                create trigger reject_deletion before update on chat_room
                for each row when (new.name = 'failing' and new.status = 'DELETED') execute function reject_deletion()
                """);

        try {
            DeleteDueRoomsResult result = deleteDueRooms.handle(new DeleteDueRoomsCommand(100));

            assertThat(result.failedCount()).isEqualTo(1);
            assertThat(channelStatus()).isEqualTo("DELETED");
            assertThat(channelStatus(failingId)).isEqualTo("PENDING_DELETION");
            assertThat(channelStatus(laterId)).isEqualTo("DELETED");
        } finally {
            jdbc.execute("drop function reject_deletion() cascade");
        }

        deleteDueRooms.handle(new DeleteDueRoomsCommand(100));
        assertThat(channelStatus(failingId)).isEqualTo("DELETED");
    }

    private UUID insertDueChannel(String name, Instant scheduledAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into chat_room(id, type, name, created_by, tenant_id, workspace_id, is_private, status,
                                      scheduled_deletion_at, last_message_sequence, version, created_at, updated_at)
                values (?, 'CHANNEL', ?, ?, ?, ?, false, 'PENDING_DELETION', ?, 0, 0, now(), now())
                """, id, name, memberId, tenantId, workspaceId, Timestamp.from(scheduledAt));
        return id;
    }

    @Test
    void due_channel_locked_by_another_transaction_is_skipped() {
        scheduleDeletionAt(Instant.now().minusSeconds(1));

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            jdbc.queryForObject("select id from chat_room where id = ? for update", UUID.class, channelId);
            CompletableFuture.runAsync(() -> deleteDueRooms.handle(new DeleteDueRoomsCommand(100)))
                    .orTimeout(10, TimeUnit.SECONDS)
                    .join();
        });

        assertThat(channelStatus()).isEqualTo("PENDING_DELETION");
    }

    @Test
    void deleted_channel_is_removed_from_room_list() {
        scheduleDeletionAt(Instant.now().minusSeconds(1));
        assertThat(listRooms.handle(new ListRoomsQuery(tenantId, memberId))).hasSize(1);

        deleteDueRooms.handle(new DeleteDueRoomsCommand(100));

        assertThat(channelStatus()).isEqualTo("DELETED");
        assertThat(listRooms.handle(new ListRoomsQuery(tenantId, memberId))).isEmpty();
    }

    @Test
    void workspace_owner_can_schedule_deletion_of_own_channel() {
        jdbc.update("update workspace_member set role = 'OWNER' where tenant_id = ? and user_id = ?", tenantId, memberId);
        CurrentAuthentication owner = new CurrentAuthentication(
                new PabalPrincipal(memberId, tenantId, "owner"),
                Set.of()
        );

        authenticationScope.run(owner, () ->
                scheduleRoomDeletion.handle(new ScheduleRoomDeletionCommand(tenantId, channelId, memberId)));

        assertThat(channelStatus()).isEqualTo("PENDING_DELETION");
    }

    @Test
    void public_channel_join_requires_active_workspace_membership() {
        UUID outsiderId = UUID.randomUUID();
        insertTenantUser(outsiderId);

        assertThatThrownBy(() -> joinRoom.handle(new JoinRoomCommand(tenantId, channelId, outsiderId)))
                .isInstanceOf(RoomJoinForbiddenException.class);

        insertWorkspaceMember(outsiderId);
        joinRoom.handle(new JoinRoomCommand(tenantId, channelId, outsiderId));
        assertThat(send(outsiderId)).isEqualTo(1L);
    }

    @Test
    void channel_access_ends_with_workspace_membership_but_member_can_still_leave() {
        jdbc.update("""
                update workspace_member set status = 'LEFT', left_at = now()
                 where tenant_id = ? and workspace_id = ? and user_id = ?
                """, tenantId, workspaceId, memberId);

        assertThatThrownBy(() -> send(memberId)).isInstanceOf(MemberNotActiveException.class);
        assertThatThrownBy(() -> list(memberId)).isInstanceOf(MemberNotActiveException.class);
        assertThat(listRooms.handle(new ListRoomsQuery(tenantId, memberId))).isEmpty();
        assertThat(listRooms.handle(new ListRoomsQuery(tenantId, otherMemberId))).hasSize(1);

        leaveRoom.handle(new LeaveRoomCommand(tenantId, channelId, memberId));
    }

    @Test
    void disabled_tenant_user_cannot_read_rooms_or_messages() {
        send(memberId);
        jdbc.update("update tenant_user set status = 'DISABLED' where tenant_id = ? and id = ?", tenantId, memberId);

        assertThatThrownBy(() -> list(memberId)).isInstanceOf(MemberNotActiveException.class);
        assertThatThrownBy(() -> listRooms.handle(new ListRoomsQuery(tenantId, memberId)))
                .isInstanceOf(MemberNotActiveException.class);
        list(otherMemberId);
    }

    private long send(UUID senderId) {
        return sendMessage.handle(
                new SendMessageCommand(tenantId, senderId, channelId, UUID.randomUUID(), "content")
        ).sequence();
    }

    private void list(UUID userId) {
        assertThat(listMessages.handle(new ListMessagesQuery(tenantId, channelId, userId, null, 10))).isNotNull();
    }

    private Message newMessage(UUID senderId) {
        return Message.create(tenantId, channelId, senderId, UUID.randomUUID(), new MessageContent("content"), Instant.now());
    }

    private long messageCount() {
        return jdbc.queryForObject("select count(*) from message where chat_room_id = ?", Long.class, channelId);
    }

    private long lastMessageSequence() {
        return jdbc.queryForObject("select last_message_sequence from chat_room where id = ?", Long.class, channelId);
    }

    private void scheduleDeletionAt(Instant scheduledAt) {
        jdbc.update(
                "update chat_room set status = 'PENDING_DELETION', scheduled_deletion_at = ? where id = ?",
                Timestamp.from(scheduledAt),
                channelId
        );
    }

    private String channelStatus() {
        return channelStatus(channelId);
    }

    private String channelStatus(UUID id) {
        return jdbc.queryForObject("select status from chat_room where id = ?", String.class, id);
    }

    private void insertTenantUser(UUID userId) {
        jdbc.update("""
                insert into tenant_user(id, tenant_id, name, status, version, created_at, updated_at)
                values (?, ?, 'user', 'ACTIVE', 0, now(), now())
                """, userId, tenantId);
    }

    private void insertWorkspaceMember(UUID userId) {
        jdbc.update("""
                insert into workspace_member(id, tenant_id, workspace_id, user_id, role, status, joined_at,
                                             version, created_at, updated_at)
                values (?, ?, ?, ?, 'MEMBER', 'ACTIVE', now(), 0, now(), now())
                """, UUID.randomUUID(), tenantId, workspaceId, userId);
    }

    private void insertRoomMember(UUID userId) {
        jdbc.update("""
                insert into chat_room_member(id, tenant_id, chat_room_id, user_id, last_read_sequence, joined_at,
                                             version, created_at, updated_at)
                values (?, ?, ?, ?, 0, now(), 0, now(), now())
                """, UUID.randomUUID(), tenantId, channelId, userId);
    }

    private void readWhileAnotherReadIsInProgress(long firstSequence, long secondSequence) throws Exception {
        CompletableFuture<Void> second = new TransactionTemplate(transactionManager).execute(status -> {
            read(firstSequence);
            CompletableFuture<Void> started = CompletableFuture.runAsync(() -> read(secondSequence));
            assertThatThrownBy(() -> started.get(1, TimeUnit.SECONDS))
                    .isInstanceOf(java.util.concurrent.TimeoutException.class);
            return started;
        });
        second.get(10, TimeUnit.SECONDS);
    }

    private void read(long sequence) {
        UUID messageId = jdbc.queryForObject(
                "select id from message where chat_room_id = ? and sequence = ?", UUID.class, channelId, sequence);
        markRead.handle(new MarkReadCommand(tenantId, channelId, otherMemberId, messageId));
    }

    private Long lastReadSequence(UUID userId) {
        return jdbc.queryForObject(
                "select last_read_sequence from chat_room_member where chat_room_id = ? and user_id = ?",
                Long.class, channelId, userId);
    }
}
