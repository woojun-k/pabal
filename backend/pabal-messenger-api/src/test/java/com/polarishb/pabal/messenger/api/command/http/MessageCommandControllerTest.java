package com.polarishb.pabal.messenger.api.command.http;

import java.util.List;
import com.polarishb.pabal.messenger.api.command.mapper.MessageCommandMapper;
import com.polarishb.pabal.messenger.application.command.handler.*;
import com.polarishb.pabal.messenger.application.command.input.*;
import com.polarishb.pabal.messenger.application.command.output.*;
import com.polarishb.pabal.messenger.application.facade.DirectMessageFacade;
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

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MessageCommandControllerTest {

    private final SendMessageCommandHandler sendMessageCommandHandler = mock(SendMessageCommandHandler.class);
    private final DirectMessageFacade directMessageFacade = mock(DirectMessageFacade.class);
    private final SendReplyCommandHandler sendReplyCommandHandler = mock(SendReplyCommandHandler.class);
    private final EditMessageCommandHandler editMessageCommandHandler = mock(EditMessageCommandHandler.class);
    private final DeleteMessageCommandHandler deleteMessageCommandHandler = mock(DeleteMessageCommandHandler.class);
    private final SetMessageReactionCommandHandler setMessageReactionCommandHandler =
            mock(SetMessageReactionCommandHandler.class);
    private final MarkReadCommandHandler markReadCommandHandler = mock(MarkReadCommandHandler.class);

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        MessageCommandController controller = new MessageCommandController(
                new MessageCommandMapper(),
                sendMessageCommandHandler,
                directMessageFacade,
                sendReplyCommandHandler,
                editMessageCommandHandler,
                deleteMessageCommandHandler,
                setMessageReactionCommandHandler,
                markReadCommandHandler
        );

        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setValidator(validator)
                .build();
    }

    @Test
    void sendMessage_maps_authenticated_principal_and_returns_response() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID clientMessageId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();
        long sequence = 12L;
        Instant createdAt = Instant.parse("2026-04-02T12:00:00Z");

        when(sendMessageCommandHandler.handle(org.mockito.ArgumentMatchers.any(SendMessageCommand.class)))
                .thenReturn(new SendMessageResult(chatRoomId, messageId, sequence, clientMessageId, createdAt, false));

        Authentication authentication = new UsernamePasswordAuthenticationToken(
                new PabalPrincipal(userId, tenantId, "subject"),
                "n/a"
        );

        mockMvc.perform(
                        post("/api/v1/chat-rooms/{chatRoomId}/messages", chatRoomId)
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "clientMessageId": "%s",
                                          "content": "hello"
                                        }
                                        """.formatted(clientMessageId))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messageId").value(messageId.toString()))
                .andExpect(jsonPath("$.sequence").value(sequence))
                .andExpect(jsonPath("$.clientMessageId").value(clientMessageId.toString()))
                .andExpect(jsonPath("$.createdAt").value(createdAt.toString()))
                .andExpect(jsonPath("$.duplicated").value(false));

        ArgumentCaptor<SendMessageCommand> commandCaptor = ArgumentCaptor.forClass(SendMessageCommand.class);
        verify(sendMessageCommandHandler).handle(commandCaptor.capture());

        SendMessageCommand command = commandCaptor.getValue();
        assertThat(command.tenantId()).isEqualTo(tenantId);
        assertThat(command.senderId()).isEqualTo(userId);
        assertThat(command.chatRoomId()).isEqualTo(chatRoomId);
        assertThat(command.clientMessageId()).isEqualTo(clientMessageId);
        assertThat(command.content()).isEqualTo("hello");
    }

    @Test
    void sendReply_maps_authenticated_principal_and_returns_response() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID replyToMessageId = UUID.randomUUID();
        UUID clientMessageId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();
        long sequence = 13L;
        Instant createdAt = Instant.parse("2026-04-03T10:15:30Z");

        when(sendReplyCommandHandler.handle(any(SendReplyCommand.class)))
                .thenReturn(new SendMessageResult(chatRoomId, messageId, sequence, clientMessageId, createdAt, false));

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        post("/api/v1/chat-rooms/{chatRoomId}/messages/{replyToMessageId}/replies", chatRoomId, replyToMessageId)
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "clientMessageId": "%s",
                                          "content": "reply message"
                                        }
                                        """.formatted(clientMessageId))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messageId").value(messageId.toString()))
                .andExpect(jsonPath("$.sequence").value(sequence))
                .andExpect(jsonPath("$.clientMessageId").value(clientMessageId.toString()))
                .andExpect(jsonPath("$.createdAt").value(createdAt.toString()))
                .andExpect(jsonPath("$.duplicated").value(false));

        ArgumentCaptor<SendReplyCommand> commandCaptor = ArgumentCaptor.forClass(SendReplyCommand.class);
        verify(sendReplyCommandHandler).handle(commandCaptor.capture());

        SendReplyCommand command = commandCaptor.getValue();
        assertThat(command.tenantId()).isEqualTo(tenantId);
        assertThat(command.senderId()).isEqualTo(userId);
        assertThat(command.chatRoomId()).isEqualTo(chatRoomId);
        assertThat(command.replyToMessageId()).isEqualTo(replyToMessageId);
        assertThat(command.clientMessageId()).isEqualTo(clientMessageId);
        assertThat(command.content()).isEqualTo("reply message");
    }

    @Test
    void editMessage_maps_authenticated_principal_and_returns_response() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();
        long sequence = 14L;
        Instant updatedAt = Instant.parse("2026-04-03T11:00:00Z");

        when(editMessageCommandHandler.handle(any(EditMessageCommand.class)))
                .thenReturn(new EditMessageResult(messageId, sequence, "edited content", updatedAt));

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        patch("/api/v1/chat-rooms/{chatRoomId}/messages/{messageId}", chatRoomId, messageId)
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "newContent": "edited content"
                                        }
                                        """)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messageId").value(messageId.toString()))
                .andExpect(jsonPath("$.sequence").value(sequence))
                .andExpect(jsonPath("$.content").value("edited content"))
                .andExpect(jsonPath("$.updatedAt").value(updatedAt.toString()));

        ArgumentCaptor<EditMessageCommand> commandCaptor = ArgumentCaptor.forClass(EditMessageCommand.class);
        verify(editMessageCommandHandler).handle(commandCaptor.capture());

        EditMessageCommand command = commandCaptor.getValue();
        assertThat(command.tenantId()).isEqualTo(tenantId);
        assertThat(command.chatRoomId()).isEqualTo(chatRoomId);
        assertThat(command.messageId()).isEqualTo(messageId);
        assertThat(command.requesterId()).isEqualTo(userId);
        assertThat(command.newContent()).isEqualTo("edited content");
    }

    @Test
    void reaction_endpoints_read_the_emoji_from_the_path() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();
        String path = "/api/v1/chat-rooms/{chatRoomId}/messages/{messageId}/reactions/{emoji}";
        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(put(path, chatRoomId, messageId, "👨‍👩‍👧").principal(authentication))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete(path, chatRoomId, messageId, "#️⃣").principal(authentication))
                .andExpect(status().isNoContent());

        verify(setMessageReactionCommandHandler).handle(
                new SetMessageReactionCommand(tenantId, chatRoomId, messageId, userId, "👨‍👩‍👧", true)
        );
        verify(setMessageReactionCommandHandler).handle(
                new SetMessageReactionCommand(tenantId, chatRoomId, messageId, userId, "#️⃣", false)
        );
    }

    @Test
    void deleteMessage_maps_authenticated_principal_and_returns_response() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();
        long sequence = 15L;
        Instant deletedAt = Instant.parse("2026-04-03T12:00:00Z");

        when(deleteMessageCommandHandler.handle(any(DeleteMessageCommand.class)))
                .thenReturn(new DeleteMessageResult(messageId, sequence, deletedAt));

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        delete("/api/v1/chat-rooms/{chatRoomId}/messages/{messageId}", chatRoomId, messageId)
                                .principal(authentication)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messageId").value(messageId.toString()))
                .andExpect(jsonPath("$.sequence").value(sequence))
                .andExpect(jsonPath("$.deletedAt").value(deletedAt.toString()));

        ArgumentCaptor<DeleteMessageCommand> commandCaptor = ArgumentCaptor.forClass(DeleteMessageCommand.class);
        verify(deleteMessageCommandHandler).handle(commandCaptor.capture());

        DeleteMessageCommand command = commandCaptor.getValue();
        assertThat(command.tenantId()).isEqualTo(tenantId);
        assertThat(command.chatRoomId()).isEqualTo(chatRoomId);
        assertThat(command.messageId()).isEqualTo(messageId);
        assertThat(command.requesterId()).isEqualTo(userId);
    }

    @Test
    void markRead_maps_authenticated_principal_and_returns_no_content() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID lastReadMessageId = UUID.randomUUID();

        doNothing().when(markReadCommandHandler).handle(any(MarkReadCommand.class));

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        put("/api/v1/chat-rooms/{chatRoomId}/read-state", chatRoomId)
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "lastReadMessageId": "%s"
                                        }
                                        """.formatted(lastReadMessageId))
                )
                .andExpect(status().isNoContent());

        ArgumentCaptor<MarkReadCommand> commandCaptor = ArgumentCaptor.forClass(MarkReadCommand.class);
        verify(markReadCommandHandler).handle(commandCaptor.capture());

        MarkReadCommand command = commandCaptor.getValue();
        assertThat(command.tenantId()).isEqualTo(tenantId);
        assertThat(command.chatRoomId()).isEqualTo(chatRoomId);
        assertThat(command.userId()).isEqualTo(userId);
        assertThat(command.lastReadMessageId()).isEqualTo(lastReadMessageId);
    }

    @Test
    void sendDirectMessage_targets_the_participant_and_returns_the_room() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID participantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();
        UUID clientMessageId = UUID.randomUUID();
        GetOrCreateDirectRoomCommand room = new GetOrCreateDirectRoomCommand(tenantId, senderId, participantId);
        when(directMessageFacade.send(room, clientMessageId, "hello", List.of()))
                .thenReturn(new SendMessageResult(chatRoomId, messageId, 1L, clientMessageId, Instant.EPOCH, false));

        mockMvc.perform(
                        post("/api/v1/chat-rooms/direct")
                                .principal(authentication(tenantId, senderId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"participantId": "%s", "clientMessageId": "%s", "content": "hello"}
                                        """.formatted(participantId, clientMessageId))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chatRoomId").value(chatRoomId.toString()))
                .andExpect(jsonPath("$.messageId").value(messageId.toString()));
    }

    @Test
    void sendMessage_returns_bad_request_when_content_is_blank() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID clientMessageId = UUID.randomUUID();

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        post("/api/v1/chat-rooms/{chatRoomId}/messages", chatRoomId)
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                    {
                                      "clientMessageId": "%s",
                                      "content": "   "
                                    }
                                    """.formatted(clientMessageId))
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(sendMessageCommandHandler);
    }

    @Test
    void sendMessage_returns_bad_request_when_client_message_id_is_missing() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        post("/api/v1/chat-rooms/{chatRoomId}/messages", chatRoomId)
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                    {
                                      "content": "hello"
                                    }
                                    """)
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(sendMessageCommandHandler);
    }

    @Test
    void sendReply_returns_bad_request_when_content_is_blank() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID replyToMessageId = UUID.randomUUID();
        UUID clientMessageId = UUID.randomUUID();

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        post("/api/v1/chat-rooms/{chatRoomId}/messages/{replyToMessageId}/replies", chatRoomId, replyToMessageId)
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                    {
                                      "clientMessageId": "%s",
                                      "content": ""
                                    }
                                    """.formatted(clientMessageId))
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(sendReplyCommandHandler);
    }

    @Test
    void editMessage_returns_bad_request_when_new_content_is_blank() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        patch("/api/v1/chat-rooms/{chatRoomId}/messages/{messageId}", chatRoomId, messageId)
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                    {
                                      "newContent": " "
                                    }
                                    """)
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(editMessageCommandHandler);
    }

    @Test
    void markRead_returns_bad_request_when_last_read_message_id_is_missing() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        put("/api/v1/chat-rooms/{chatRoomId}/read-state", chatRoomId)
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                    {
                                    }
                                    """)
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(markReadCommandHandler);
    }

    @Test
    void sendDirectMessage_returns_bad_request_when_participant_id_is_missing() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        Authentication authentication = authentication(tenantId, userId);

        mockMvc.perform(
                        post("/api/v1/chat-rooms/direct")
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                    {
                                      "clientMessageId": "7d0c4f5e-3b0a-4c57-9a53-0f6f5d6f9a11",
                                      "content": "hello"
                                    }
                                    """)
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(directMessageFacade);
    }

    @Test
    void sendMessage_returns_bad_request_when_content_exceeds_max_length() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID clientMessageId = UUID.randomUUID();

        Authentication authentication = authentication(tenantId, userId);
        String tooLongContent = "a".repeat(5001);

        mockMvc.perform(
                        post("/api/v1/chat-rooms/{chatRoomId}/messages", chatRoomId)
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "clientMessageId": "%s",
                                          "content": "%s"
                                        }
                                        """.formatted(clientMessageId, tooLongContent))
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(sendMessageCommandHandler);
    }

    @Test
    void editMessage_returns_bad_request_when_new_content_exceeds_max_length() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();

        Authentication authentication = authentication(tenantId, userId);
        String tooLongContent = "a".repeat(5001);

        mockMvc.perform(
                        patch("/api/v1/chat-rooms/{chatRoomId}/messages/{messageId}", chatRoomId, messageId)
                                .principal(authentication)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "newContent": "%s"
                                        }
                                        """.formatted(tooLongContent))
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(editMessageCommandHandler);
    }

    @Test
    void sendMessage_accepts_files_without_content() throws Exception {
        UUID chatRoomId = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        when(sendMessageCommandHandler.handle(any(SendMessageCommand.class))).thenReturn(
                new SendMessageResult(chatRoomId, UUID.randomUUID(), 1L, UUID.randomUUID(), Instant.EPOCH, false));

        mockMvc.perform(
                post("/api/v1/chat-rooms/{chatRoomId}/messages", chatRoomId)
                        .principal(authentication(UUID.randomUUID(), UUID.randomUUID()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clientMessageId": "%s", "fileIds": ["%s"]}
                                """.formatted(UUID.randomUUID(), fileId))
        ).andExpect(status().isOk());

        ArgumentCaptor<SendMessageCommand> command = ArgumentCaptor.forClass(SendMessageCommand.class);
        verify(sendMessageCommandHandler).handle(command.capture());
        assertThat(command.getValue().content()).isEmpty();
        assertThat(command.getValue().fileIds()).containsExactly(fileId);
    }

    private Authentication authentication(UUID tenantId, UUID userId) {
        return new UsernamePasswordAuthenticationToken(
                new PabalPrincipal(userId, tenantId, "subject"),
                "n/a"
        );
    }
}
