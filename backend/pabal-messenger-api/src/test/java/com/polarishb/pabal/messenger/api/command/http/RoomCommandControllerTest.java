package com.polarishb.pabal.messenger.api.command.http;

import com.polarishb.pabal.messenger.api.command.mapper.RoomCommandMapper;
import com.polarishb.pabal.messenger.application.command.handler.*;
import com.polarishb.pabal.messenger.application.command.input.*;
import com.polarishb.pabal.messenger.application.command.output.*;
import com.polarishb.pabal.security.authentication.PabalPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RoomCommandControllerTest {

    private final JoinRoomCommandHandler joinRoomCommandHandler = mock(JoinRoomCommandHandler.class);
    private final LeaveRoomCommandHandler leaveRoomCommandHandler = mock(LeaveRoomCommandHandler.class);
    private final CreateGroupRoomCommandHandler createGroupRoomCommandHandler = mock(CreateGroupRoomCommandHandler.class);
    private final CreateChannelRoomCommandHandler createChannelRoomCommandHandler = mock(CreateChannelRoomCommandHandler.class);
    private final ScheduleRoomDeletionCommandHandler scheduleRoomDeletionCommandHandler = mock(ScheduleRoomDeletionCommandHandler.class);
    private final DeleteRoomImmediatelyCommandHandler deleteRoomImmediatelyCommandHandler = mock(DeleteRoomImmediatelyCommandHandler.class);

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        RoomCommandController controller = new RoomCommandController(
                new RoomCommandMapper(),
                joinRoomCommandHandler,
                leaveRoomCommandHandler,
                createGroupRoomCommandHandler,
                createChannelRoomCommandHandler,
                scheduleRoomDeletionCommandHandler,
                deleteRoomImmediatelyCommandHandler
        );

        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setValidator(validator)
                .build();
    }

    @Test
    void joinRoom_maps_authenticated_principal_and_returns_no_content() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();

        doNothing().when(joinRoomCommandHandler).handle(any(JoinRoomCommand.class));

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        put("/api/v1/chat-rooms/{chatRoomId}/members/me", chatRoomId)
                                .principal(authentication)
                )
                .andExpect(status().isNoContent());

        ArgumentCaptor<JoinRoomCommand> commandCaptor = ArgumentCaptor.forClass(JoinRoomCommand.class);
        verify(joinRoomCommandHandler).handle(commandCaptor.capture());

        JoinRoomCommand command = commandCaptor.getValue();
        assertThat(command.tenantId()).isEqualTo(tenantId);
        assertThat(command.chatRoomId()).isEqualTo(chatRoomId);
        assertThat(command.userId()).isEqualTo(userId);
    }

    @Test
    void leaveRoom_maps_authenticated_principal_and_returns_no_content() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();

        doNothing().when(leaveRoomCommandHandler).handle(any(LeaveRoomCommand.class));

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        delete("/api/v1/chat-rooms/{chatRoomId}/members/me", chatRoomId)
                                .principal(authentication)
                )
                .andExpect(status().isNoContent());

        ArgumentCaptor<LeaveRoomCommand> commandCaptor = ArgumentCaptor.forClass(LeaveRoomCommand.class);
        verify(leaveRoomCommandHandler).handle(commandCaptor.capture());

        LeaveRoomCommand command = commandCaptor.getValue();
        assertThat(command.tenantId()).isEqualTo(tenantId);
        assertThat(command.chatRoomId()).isEqualTo(chatRoomId);
        assertThat(command.userId()).isEqualTo(userId);
    }

    @Test
    void createGroupRoom_maps_authenticated_principal_and_returns_response() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID participant1 = UUID.randomUUID();
        UUID participant2 = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();

        when(createGroupRoomCommandHandler.handle(any(CreateGroupRoomCommand.class)))
                .thenReturn(new CreateRoomResult(chatRoomId, "group room"));

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        post("/api/v1/chat-rooms/groups")
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "participantIds": ["%s", "%s"],
                                          "roomName": "group room"
                                        }
                                        """.formatted(participant1, participant2))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chatRoomId").value(chatRoomId.toString()))
                .andExpect(jsonPath("$.roomName").value("group room"));

        ArgumentCaptor<CreateGroupRoomCommand> commandCaptor = ArgumentCaptor.forClass(CreateGroupRoomCommand.class);
        verify(createGroupRoomCommandHandler).handle(commandCaptor.capture());

        CreateGroupRoomCommand command = commandCaptor.getValue();
        assertThat(command.tenantId()).isEqualTo(tenantId);
        assertThat(command.requesterId()).isEqualTo(userId);
        assertThat(command.participantIds()).containsExactly(participant1, participant2);
        assertThat(command.roomName()).isEqualTo("group room");
    }

    @Test
    void createChannelRoom_maps_authenticated_principal_and_returns_response() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID workspaceId = UUID.randomUUID();
        UUID participant1 = UUID.randomUUID();
        UUID participant2 = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();

        when(createChannelRoomCommandHandler.handle(any(CreateChannelRoomCommand.class)))
                .thenReturn(new CreateRoomResult(chatRoomId, "general"));

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        post("/api/v1/chat-rooms/channels")
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "workspaceId": "%s",
                                          "channelName": "general",
                                          "isPrivate": true,
                                          "description": "team channel",
                                          "participantIds": ["%s", "%s"]
                                        }
                                        """.formatted(workspaceId, participant1, participant2))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chatRoomId").value(chatRoomId.toString()))
                .andExpect(jsonPath("$.roomName").value("general"));

        ArgumentCaptor<CreateChannelRoomCommand> commandCaptor = ArgumentCaptor.forClass(CreateChannelRoomCommand.class);
        verify(createChannelRoomCommandHandler).handle(commandCaptor.capture());

        CreateChannelRoomCommand command = commandCaptor.getValue();
        assertThat(command.tenantId()).isEqualTo(tenantId);
        assertThat(command.requesterId()).isEqualTo(userId);
        assertThat(command.workspaceId()).isEqualTo(workspaceId);
        assertThat(command.channelName()).isEqualTo("general");
        assertThat(command.isPrivate()).isTrue();
        assertThat(command.description()).isEqualTo("team channel");
        assertThat(command.participantIds()).containsExactly(participant1, participant2);
    }

    @Test
    void scheduleRoomDeletion_maps_authenticated_principal_and_returns_no_content() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();

        doNothing().when(scheduleRoomDeletionCommandHandler).handle(any(ScheduleRoomDeletionCommand.class));

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        put("/api/v1/chat-rooms/{chatRoomId}/deletion-schedule", chatRoomId)
                                .principal(authentication)
                )
                .andExpect(status().isNoContent());

        ArgumentCaptor<ScheduleRoomDeletionCommand> commandCaptor = ArgumentCaptor.forClass(ScheduleRoomDeletionCommand.class);
        verify(scheduleRoomDeletionCommandHandler).handle(commandCaptor.capture());

        ScheduleRoomDeletionCommand command = commandCaptor.getValue();
        assertThat(command.tenantId()).isEqualTo(tenantId);
        assertThat(command.chatRoomId()).isEqualTo(chatRoomId);
        assertThat(command.requesterId()).isEqualTo(userId);
    }

    @Test
    void deleteRoomImmediately_maps_authenticated_principal_and_returns_no_content() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();

        doNothing().when(deleteRoomImmediatelyCommandHandler).handle(any(DeleteRoomImmediatelyCommand.class));

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        delete("/api/v1/chat-rooms/{chatRoomId}", chatRoomId)
                                .principal(authentication)
                )
                .andExpect(status().isNoContent());

        ArgumentCaptor<DeleteRoomImmediatelyCommand> commandCaptor = ArgumentCaptor.forClass(DeleteRoomImmediatelyCommand.class);
        verify(deleteRoomImmediatelyCommandHandler).handle(commandCaptor.capture());

        DeleteRoomImmediatelyCommand command = commandCaptor.getValue();
        assertThat(command.tenantId()).isEqualTo(tenantId);
        assertThat(command.chatRoomId()).isEqualTo(chatRoomId);
        assertThat(command.requesterId()).isEqualTo(userId);
    }

    @Test
    void createGroupRoom_returns_bad_request_when_participant_ids_is_empty() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        post("/api/v1/chat-rooms/groups")
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                    {
                                      "participantIds": [],
                                      "roomName": "group room"
                                    }
                                    """)
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(createGroupRoomCommandHandler);
    }

    @Test
    void createGroupRoom_returns_bad_request_when_participant_ids_is_missing() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        post("/api/v1/chat-rooms/groups")
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                    {
                                      "roomName": "group room"
                                    }
                                    """)
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(createGroupRoomCommandHandler);
    }

    @Test
    void createChannelRoom_returns_bad_request_when_workspace_id_is_missing() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        post("/api/v1/chat-rooms/channels")
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                    {
                                      "channelName": "general",
                                      "isPrivate": true,
                                      "description": "team channel"
                                    }
                                    """)
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(createChannelRoomCommandHandler);
    }

    @Test
    void createChannelRoom_returns_bad_request_when_channel_name_is_blank() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID workspaceId = UUID.randomUUID();

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        post("/api/v1/chat-rooms/channels")
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                    {
                                      "workspaceId": "%s",
                                      "channelName": " ",
                                      "isPrivate": false,
                                      "description": "team channel"
                                    }
                                    """.formatted(workspaceId))
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(createChannelRoomCommandHandler);
    }

    @Test
    void createGroupRoom_returns_bad_request_when_room_name_exceeds_max_length() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID participantId = UUID.randomUUID();

        Authentication authentication = authentication(tenantId, userId);
        String tooLongRoomName = "a".repeat(51);

        mockMvc.perform(
                        post("/api/v1/chat-rooms/groups")
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "participantIds": ["%s"],
                                          "roomName": "%s"
                                        }
                                        """.formatted(participantId, tooLongRoomName))
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(createGroupRoomCommandHandler);
    }

    @Test
    void createChannelRoom_returns_bad_request_when_channel_name_exceeds_max_length() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID workspaceId = UUID.randomUUID();

        Authentication authentication = authentication(tenantId, userId);
        String tooLongChannelName = "a".repeat(51);

        mockMvc.perform(
                        post("/api/v1/chat-rooms/channels")
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "workspaceId": "%s",
                                          "channelName": "%s",
                                          "isPrivate": false,
                                          "description": "team channel"
                                        }
                                        """.formatted(workspaceId, tooLongChannelName))
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(createChannelRoomCommandHandler);
    }

    @Test
    void createChannelRoom_returns_bad_request_when_description_exceeds_max_length() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID workspaceId = UUID.randomUUID();

        Authentication authentication = authentication(tenantId, userId);
        String tooLongDescription = "a".repeat(256);

        mockMvc.perform(
                        post("/api/v1/chat-rooms/channels")
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "workspaceId": "%s",
                                          "channelName": "general",
                                          "isPrivate": false,
                                          "description": "%s"
                                        }
                                        """.formatted(workspaceId, tooLongDescription))
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(createChannelRoomCommandHandler);
    }

    private Authentication authentication(UUID tenantId, UUID userId) {
        return new UsernamePasswordAuthenticationToken(
                new PabalPrincipal(userId, tenantId, "subject"),
                "n/a"
        );
    }
}
