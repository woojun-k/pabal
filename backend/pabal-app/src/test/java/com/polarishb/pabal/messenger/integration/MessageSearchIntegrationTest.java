package com.polarishb.pabal.messenger.integration;

import com.polarishb.pabal.messenger.application.command.handler.DeleteMessageCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.EditMessageCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.LeaveRoomCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.SendMessageCommandHandler;
import com.polarishb.pabal.messenger.application.command.input.DeleteMessageCommand;
import com.polarishb.pabal.messenger.application.command.input.EditMessageCommand;
import com.polarishb.pabal.messenger.application.command.input.LeaveRoomCommand;
import com.polarishb.pabal.messenger.application.command.input.SendMessageCommand;
import com.polarishb.pabal.messenger.application.query.handler.SearchMessagesHandler;
import com.polarishb.pabal.messenger.application.query.input.SearchMessagesQuery;
import com.polarishb.pabal.messenger.application.query.output.FoundMessageDto;
import com.polarishb.pabal.messenger.application.query.output.MessageSearchPageDto;
import com.polarishb.pabal.messenger.domain.exception.ChatRoomNotFoundException;
import com.polarishb.pabal.messenger.domain.exception.MemberNotActiveException;
import com.polarishb.pabal.messenger.domain.exception.MemberNotInRoomException;
import com.polarishb.pabal.messenger.domain.exception.MessageNotFoundException;
import com.polarishb.pabal.messenger.domain.exception.RoomOperationNotAllowedException;
import com.polarishb.pabal.messenger.domain.model.vo.SearchKeyword;
import com.polarishb.pabal.messenger.domain.policy.MentionToken;
import com.polarishb.pabal.support.PabalSpringBootIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@PabalSpringBootIntegrationTest
class MessageSearchIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private SearchMessagesHandler searchMessages;
    @Autowired
    private SendMessageCommandHandler sendMessage;
    @Autowired
    private EditMessageCommandHandler editMessage;
    @Autowired
    private DeleteMessageCommandHandler deleteMessage;
    @Autowired
    private LeaveRoomCommandHandler leaveRoom;

    private Tenant tenant;
    private UUID viewerId;
    private UUID otherId;
    private UUID channelId;

    @BeforeEach
    void setUp() {
        tenant = newTenant();
        viewerId = tenant.newMember("가온");
        otherId = tenant.newMember("나래");
        channelId = tenant.newChannel(viewerId, otherId);
    }

    @Test
    void korean_words_are_found_with_particles_and_inside_other_words() {
        send(channelId, "내일 회의를 합니다");
        send(channelId, "주간회의록 공유");
        send(channelId, "점심 먹어요");

        assertThat(previews("회의")).containsExactly("주간회의록 공유", "내일 회의를 합니다");
        assertThat(previews("회의를 합")).containsExactly("내일 회의를 합니다");
        assertThat(previews("심")).containsExactly("점심 먹어요");
        assertThat(previews("휴가")).isEmpty();
    }

    @Test
    void case_is_ignored_and_like_wildcards_are_plain_characters() {
        send(channelId, "Release 100% 완료");
        send(channelId, "release 1000 완료");
        send(channelId, "file_name");
        send(channelId, "fileXname");
        send(channelId, "C:\\temp");

        assertThat(previews("RELEASE")).hasSize(2);
        assertThat(previews("100%")).containsExactly("Release 100% 완료");
        assertThat(previews("e_n")).containsExactly("file_name");
        assertThat(previews("\\t")).containsExactly("C:\\temp");
    }

    @Test
    void mention_is_shown_as_a_name_and_its_id_is_not_searched() {
        send(channelId, MentionToken.of(otherId) + "확인 부탁해요");
        send(channelId, "문의 번호 " + otherId);

        assertThat(previews("확인")).containsExactly("@나래확인 부탁해요");
        assertThat(previews(otherId.toString())).containsExactly("문의 번호 " + otherId);
        assertThat(previews("<@")).isEmpty();
    }

    @Test
    void edited_message_is_found_by_its_current_content_and_deleted_message_is_not_found() {
        UUID edited = send(channelId, "회의 취소");
        UUID deleted = send(channelId, "회의 비밀번호");
        editMessage.handle(new EditMessageCommand(tenant.id(), channelId, edited, otherId, "회의 진행"));
        deleteMessage.handle(new DeleteMessageCommand(tenant.id(), channelId, deleted, otherId));

        assertThat(previews("회의")).containsExactly("회의 진행");
        assertThat(previews("취소")).isEmpty();
        assertThat(previews("비밀번호")).isEmpty();
        assertThat(previews("deleted")).isEmpty();
    }

    @Test
    void only_messages_of_rooms_that_can_be_read_now_are_found() {
        UUID leftId = tenant.newChannel(viewerId, otherId);
        UUID neverJoinedId = tenant.newChannel(otherId);
        UUID pendingDeletionId = tenant.newChannel(viewerId, otherId);
        UUID lostWorkspaceId = tenant.inNewWorkspace().newChannel(viewerId, otherId);
        for (UUID roomId : List.of(leftId, neverJoinedId, pendingDeletionId, lostWorkspaceId)) {
            send(roomId, "회의 비밀");
        }
        UUID readable = send(channelId, "회의 공개");
        leaveRoom.handle(new LeaveRoomCommand(tenant.id(), leftId, viewerId));
        jdbc.update("""
                update chat_room set status = 'PENDING_DELETION', scheduled_deletion_at = now() + interval '1 day'
                 where id = ?
                """, pendingDeletionId);
        jdbc.update("""
                update workspace_member set status = 'LEFT', left_at = now()
                 where user_id = ? and workspace_id = (select workspace_id from chat_room where id = ?)
                """, viewerId, lostWorkspaceId);

        assertThat(search("회의").messages()).extracting(FoundMessageDto::messageId).containsExactly(readable);

        assertThatThrownBy(() -> searchIn(leftId)).isInstanceOf(MemberNotActiveException.class);
        assertThatThrownBy(() -> searchIn(neverJoinedId)).isInstanceOf(MemberNotInRoomException.class);
        assertThatThrownBy(() -> searchIn(pendingDeletionId)).isInstanceOf(RoomOperationNotAllowedException.class);
        assertThatThrownBy(() -> searchIn(lostWorkspaceId)).isInstanceOf(MemberNotActiveException.class);
    }

    @Test
    void messages_of_another_tenant_are_not_found() {
        send(channelId, "회의 우리");
        Tenant another = newTenant();
        UUID anotherUserId = another.newMember("다온");
        UUID anotherRoomId = another.newChannel(anotherUserId);
        sendMessage.handle(new SendMessageCommand(
                another.id(), anotherUserId, anotherRoomId, UUID.randomUUID(), "회의 남의 것"));

        assertThat(previews("회의")).containsExactly("회의 우리");
        assertThatThrownBy(() -> searchIn(anotherRoomId)).isInstanceOf(ChatRoomNotFoundException.class);
    }

    @Test
    void disabled_user_cannot_search() {
        send(channelId, "회의");
        jdbc.update("update tenant_user set status = 'DISABLED' where id = ?", viewerId);

        assertThatThrownBy(() -> search("회의")).isInstanceOf(MemberNotActiveException.class);
        assertThatThrownBy(() -> searchIn(channelId)).isInstanceOf(MemberNotActiveException.class);
    }

    @Test
    void search_in_one_room_leaves_out_other_rooms() {
        UUID otherChannelId = tenant.newChannel(viewerId, otherId);
        send(otherChannelId, "회의 저쪽");
        UUID here = send(channelId, "회의 이쪽");

        assertThat(search("회의").messages()).hasSize(2);
        assertThat(searchIn(channelId).messages()).extracting(FoundMessageDto::messageId).containsExactly(here);
    }

    @Test
    void pages_continue_across_rooms_without_gaps_even_when_times_are_equal() {
        UUID otherChannelId = tenant.newChannel(viewerId, otherId);
        List<UUID> sent = new ArrayList<>();
        for (int index = 0; index < 7; index++) {
            sent.add(send(index % 2 == 0 ? channelId : otherChannelId, "회의 " + index));
        }
        jdbc.update("update message set created_at = '2026-01-01T00:00:00Z' where tenant_id = ?", tenant.id());

        List<UUID> found = new ArrayList<>();
        UUID cursor = null;
        MessageSearchPageDto page;
        do {
            page = search(null, "회의", cursor, 3);
            found.addAll(page.messages().stream().map(FoundMessageDto::messageId).toList());
            cursor = page.nextCursor();
        } while (page.hasNext());

        assertThat(found).hasSize(7).containsExactlyInAnyOrderElementsOf(sent);
        assertThat(cursor).isNull();
        assertThatThrownBy(() -> search(null, "회의", UUID.randomUUID(), 3))
                .isInstanceOf(MessageNotFoundException.class);
    }

    private UUID send(UUID roomId, String content) {
        return sendMessage.handle(
                new SendMessageCommand(tenant.id(), otherId, roomId, UUID.randomUUID(), content)
        ).messageId();
    }

    private List<String> previews(String keyword) {
        return search(keyword).messages().stream().map(FoundMessageDto::preview).toList();
    }

    private MessageSearchPageDto search(String keyword) {
        return search(null, keyword, null, 20);
    }

    private MessageSearchPageDto searchIn(UUID roomId) {
        return search(roomId, "회의", null, 20);
    }

    private MessageSearchPageDto search(UUID roomId, String keyword, UUID cursor, int size) {
        return searchMessages.handle(new SearchMessagesQuery(
                tenant.id(), viewerId, roomId, new SearchKeyword(keyword), cursor, size));
    }

    private Tenant newTenant() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into pabal_tenant(id, name, status, version, created_at, updated_at)
                values (?, 'tenant', 'ACTIVE', 0, now(), now())
                """, id);
        return new Tenant(id, newWorkspace(id));
    }

    private UUID newWorkspace(UUID tenantId) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into workspace(id, tenant_id, name, status, created_by, version, created_at, updated_at)
                values (?, ?, 'workspace', 'ACTIVE', ?, 0, now(), now())
                """, id, tenantId, UUID.randomUUID());
        return id;
    }

    private final class Tenant {

        private final UUID id;
        private final UUID workspaceId;

        private Tenant(UUID id, UUID workspaceId) {
            this.id = id;
            this.workspaceId = workspaceId;
        }

        UUID id() {
            return id;
        }

        Tenant inNewWorkspace() {
            return new Tenant(id, newWorkspace(id));
        }

        UUID newMember(String name) {
            UUID userId = UUID.randomUUID();
            jdbc.update("""
                    insert into tenant_user(id, tenant_id, name, status, version, created_at, updated_at)
                    values (?, ?, ?, 'ACTIVE', 0, now(), now())
                    """, userId, id, name);
            return userId;
        }

        UUID newChannel(UUID... memberIds) {
            UUID roomId = UUID.randomUUID();
            jdbc.update("""
                    insert into chat_room(id, type, name, created_by, tenant_id, workspace_id, is_private, status,
                                          last_message_sequence, version, created_at, updated_at)
                    values (?, 'CHANNEL', ?, ?, ?, ?, false, 'ACTIVE', 0, 0, now(), now())
                    """, roomId, roomId.toString(), memberIds[0], id, workspaceId);
            for (UUID memberId : memberIds) {
                jdbc.update("""
                        insert into workspace_member(id, tenant_id, workspace_id, user_id, role, status, joined_at,
                                                     version, created_at, updated_at)
                        select ?, ?, ?, ?, 'MEMBER', 'ACTIVE', now(), 0, now(), now()
                         where not exists (select 1 from workspace_member where workspace_id = ? and user_id = ?)
                        """, UUID.randomUUID(), id, workspaceId, memberId, workspaceId, memberId);
                jdbc.update("""
                        insert into chat_room_member(id, tenant_id, chat_room_id, user_id, last_read_sequence, joined_at,
                                                     version, created_at, updated_at)
                        values (?, ?, ?, ?, 0, now(), 0, now(), now())
                        """, UUID.randomUUID(), id, roomId, memberId);
            }
            return roomId;
        }
    }
}
