package com.polarishb.pabal.user.integration;

import com.polarishb.pabal.messenger.application.command.handler.GetOrCreateDirectRoomCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.SendMessageCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.SetMessageReactionCommandHandler;
import com.polarishb.pabal.messenger.application.command.input.GetOrCreateDirectRoomCommand;
import com.polarishb.pabal.messenger.application.command.input.SendMessageCommand;
import com.polarishb.pabal.messenger.application.command.input.SetMessageReactionCommand;
import com.polarishb.pabal.messenger.application.port.out.identity.RoomParticipantDirectoryPort;
import com.polarishb.pabal.messenger.application.query.handler.ListMessagesHandler;
import com.polarishb.pabal.messenger.application.query.handler.ListRoomMembersHandler;
import com.polarishb.pabal.messenger.application.query.handler.ListRoomsHandler;
import com.polarishb.pabal.messenger.application.query.input.ListMessagesQuery;
import com.polarishb.pabal.messenger.application.query.input.ListRoomMembersQuery;
import com.polarishb.pabal.messenger.application.query.input.ListRoomsQuery;
import com.polarishb.pabal.messenger.application.query.output.MessageReactionDto;
import com.polarishb.pabal.messenger.application.query.output.RoomMemberDto;
import com.polarishb.pabal.messenger.domain.exception.MemberNotInRoomException;
import com.polarishb.pabal.support.PabalSpringBootIntegrationTest;
import com.polarishb.pabal.tenant.application.command.handler.CreateTenantCommandHandler;
import com.polarishb.pabal.tenant.application.command.input.CreateTenantCommand;
import com.polarishb.pabal.tenant.application.command.output.CreateTenantResult;
import com.polarishb.pabal.user.application.command.handler.CreateUserCommandHandler;
import com.polarishb.pabal.user.application.command.input.CreateUserCommand;
import com.polarishb.pabal.user.application.query.handler.GetUserQueryHandler;
import com.polarishb.pabal.user.application.query.input.GetUserQuery;
import com.polarishb.pabal.workspace.application.command.handler.CreateWorkspaceCommandHandler;
import com.polarishb.pabal.workspace.application.command.input.CreateWorkspaceCommand;
import com.polarishb.pabal.workspace.application.command.output.CreateWorkspaceResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@PabalSpringBootIntegrationTest(properties = "pabal.test.context=user-messenger")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class UserMessengerIntegrationTest {

    @Autowired
    private CreateTenantCommandHandler createTenantCommandHandler;

    @Autowired
    private CreateUserCommandHandler createUserCommandHandler;

    @Autowired
    private CreateWorkspaceCommandHandler createWorkspaceCommandHandler;

    @Autowired
    private GetUserQueryHandler getUserQueryHandler;

    @Autowired
    private GetOrCreateDirectRoomCommandHandler getOrCreateDirectRoomCommandHandler;

    @Autowired
    private SendMessageCommandHandler sendMessageCommandHandler;

    @Autowired
    private SetMessageReactionCommandHandler setMessageReactionCommandHandler;

    @Autowired
    private ListMessagesHandler listMessagesHandler;

    @Autowired
    private ListRoomsHandler listRoomsHandler;

    @Autowired
    private ListRoomMembersHandler listRoomMembersHandler;

    @Autowired
    private RoomParticipantDirectoryPort roomParticipantDirectoryPort;

    @Test
    void roomParticipantDirectory_resolves_active_tenant_users_from_user_module() {
        UUID tenantId = createTenant("Tenant").tenantId();
        UUID requesterId = UUID.randomUUID();
        UUID participantId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();
        createUserCommandHandler.handle(new CreateUserCommand(requesterId, tenantId, "Requester", null));
        createUserCommandHandler.handle(new CreateUserCommand(participantId, tenantId, "Participant", null));

        Set<UUID> memberIds = roomParticipantDirectoryPort.findTenantMemberIds(
                tenantId,
                Set.of(requesterId, participantId, outsiderId)
        );

        assertThat(memberIds).containsExactlyInAnyOrder(requesterId, participantId);
    }

    @Test
    void roomParticipantDirectory_resolves_workspace_members_from_workspace_module() {
        UUID tenantId = createTenant("Tenant").tenantId();
        UUID ownerId = UUID.randomUUID();
        UUID tenantUserId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();
        createUserCommandHandler.handle(new CreateUserCommand(ownerId, tenantId, "Owner", null));
        createUserCommandHandler.handle(new CreateUserCommand(tenantUserId, tenantId, "Tenant User", null));
        CreateWorkspaceResult workspace = createWorkspaceCommandHandler.handle(
                new CreateWorkspaceCommand(tenantId, ownerId, "Workspace")
        );

        Set<UUID> memberIds = roomParticipantDirectoryPort.findWorkspaceMemberIds(
                tenantId,
                workspace.workspaceId(),
                Set.of(ownerId, tenantUserId, outsiderId)
        );

        assertThat(memberIds).containsExactly(ownerId);
    }

    @Test
    void room_list_shows_member_names_and_last_message_from_each_viewers_side() {
        UUID tenantId = createTenant("Tenant").tenantId();
        UUID otherTenantId = createTenant("Other tenant").tenantId();
        UUID requesterId = UUID.randomUUID();
        UUID participantId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();
        createUserCommandHandler.handle(new CreateUserCommand(requesterId, tenantId, "가온", null));
        createUserCommandHandler.handle(new CreateUserCommand(participantId, tenantId, "나래", null));
        createUserCommandHandler.handle(new CreateUserCommand(outsiderId, otherTenantId, "외부인", null));
        UUID roomId = getOrCreateDirectRoomCommandHandler.handle(
                new GetOrCreateDirectRoomCommand(tenantId, requesterId, participantId)
        ).chatRoomId();
        sendMessageCommandHandler.handle(
                new SendMessageCommand(tenantId, requesterId, roomId, UUID.randomUUID(), "안녕")
        );

        assertThat(listRoomsHandler.handle(new ListRoomsQuery(tenantId, requesterId))).singleElement()
                .satisfies(room -> {
                    assertThat(room.name()).isEqualTo("나래");
                    assertThat(room.lastMessagePreview()).isEqualTo("안녕");
                    assertThat(room.lastMessageSequence()).isEqualTo(1L);
                });
        assertThat(listRoomsHandler.handle(new ListRoomsQuery(tenantId, participantId))).singleElement()
                .satisfies(room -> assertThat(room.name()).isEqualTo("가온"));
        assertThat(roomParticipantDirectoryPort.findDisplayNames(tenantId, Set.of(requesterId, outsiderId)))
                .containsOnlyKeys(requesterId);
    }

    @Test
    void mention_is_flagged_for_the_mentioned_member_and_previewed_by_name() {
        UUID tenantId = createTenant("Tenant").tenantId();
        UUID requesterId = UUID.randomUUID();
        UUID participantId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();
        createUserCommandHandler.handle(new CreateUserCommand(requesterId, tenantId, "가온", null));
        createUserCommandHandler.handle(new CreateUserCommand(participantId, tenantId, "나래", null));
        createUserCommandHandler.handle(new CreateUserCommand(outsiderId, tenantId, "다솜", null));
        UUID roomId = getOrCreateDirectRoomCommandHandler.handle(
                new GetOrCreateDirectRoomCommand(tenantId, requesterId, participantId)
        ).chatRoomId();
        sendMessageCommandHandler.handle(new SendMessageCommand(
                tenantId,
                requesterId,
                roomId,
                UUID.randomUUID(),
                "<@" + participantId + "> 확인 부탁해요"
        ));

        assertThat(listRoomsHandler.handle(new ListRoomsQuery(tenantId, participantId))).singleElement()
                .satisfies(room -> {
                    assertThat(room.hasUnreadMention()).isTrue();
                    assertThat(room.lastMessagePreview()).isEqualTo("@나래 확인 부탁해요");
                });
        assertThat(listRoomsHandler.handle(new ListRoomsQuery(tenantId, requesterId))).singleElement()
                .satisfies(room -> assertThat(room.hasUnreadMention()).isFalse());
        assertThat(listRoomMembersHandler.handle(new ListRoomMembersQuery(tenantId, roomId, requesterId)))
                .extracting(RoomMemberDto::name)
                .containsExactly("가온", "나래");
        assertThatThrownBy(() -> listRoomMembersHandler.handle(new ListRoomMembersQuery(tenantId, roomId, outsiderId)))
                .isInstanceOf(MemberNotInRoomException.class);
    }

    @Test
    void reactions_are_grouped_by_emoji_and_setting_them_twice_changes_nothing() {
        UUID tenantId = createTenant("Tenant").tenantId();
        UUID requesterId = UUID.randomUUID();
        UUID participantId = UUID.randomUUID();
        createUserCommandHandler.handle(new CreateUserCommand(requesterId, tenantId, "가온", null));
        createUserCommandHandler.handle(new CreateUserCommand(participantId, tenantId, "나래", null));
        UUID roomId = getOrCreateDirectRoomCommandHandler.handle(
                new GetOrCreateDirectRoomCommand(tenantId, requesterId, participantId)
        ).chatRoomId();
        UUID messageId = sendMessageCommandHandler.handle(
                new SendMessageCommand(tenantId, requesterId, roomId, UUID.randomUUID(), "안녕")
        ).messageId();

        react(tenantId, roomId, messageId, participantId, "👍", true);
        react(tenantId, roomId, messageId, participantId, "👍", true);
        react(tenantId, roomId, messageId, requesterId, "❤️", true);
        react(tenantId, roomId, messageId, requesterId, "👍", true);

        assertThat(reactions(tenantId, roomId, requesterId)).containsExactly(
                new MessageReactionDto("👍", List.of(participantId, requesterId)),
                new MessageReactionDto("❤️", List.of(requesterId))
        );

        react(tenantId, roomId, messageId, requesterId, "❤️", false);
        react(tenantId, roomId, messageId, requesterId, "❤️", false);

        assertThat(reactions(tenantId, roomId, participantId)).containsExactly(
                new MessageReactionDto("👍", List.of(participantId, requesterId))
        );
    }

    private void react(UUID tenantId, UUID roomId, UUID messageId, UUID userId, String emoji, boolean reacted) {
        setMessageReactionCommandHandler.handle(
                new SetMessageReactionCommand(tenantId, roomId, messageId, userId, emoji, reacted)
        );
    }

    private List<MessageReactionDto> reactions(UUID tenantId, UUID roomId, UUID viewerId) {
        return listMessagesHandler.handle(new ListMessagesQuery(tenantId, roomId, viewerId, null, 50))
                .messages().getFirst().reactions();
    }

    @Test
    void user_profile_image_is_stored_and_returned() {
        UUID tenantId = createTenant("Tenant").tenantId();
        UUID userId = UUID.randomUUID();
        String imageUrl = "https://cdn.example.com/a.png";

        createUserCommandHandler.handle(new CreateUserCommand(userId, tenantId, "가온", imageUrl));

        assertThat(getUserQueryHandler.handle(new GetUserQuery(tenantId, userId)).profileImageUrl()).isEqualTo(imageUrl);
    }

    private CreateTenantResult createTenant(String name) {
        return createTenantCommandHandler.handle(new CreateTenantCommand(name));
    }
}
