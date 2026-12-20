package com.polarishb.pabal.messenger.application.command.handler;

import java.util.List;
import com.polarishb.pabal.messenger.application.command.input.SendMessageCommand;
import com.polarishb.pabal.messenger.application.command.output.SendMessageResult;
import com.polarishb.pabal.messenger.application.port.out.observability.MessageSendMetrics;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.application.service.ChatRoomAccessSupport;
import com.polarishb.pabal.messenger.application.service.MessageSendSupport;
import com.polarishb.pabal.messenger.application.service.RetryingTransaction;
import com.polarishb.pabal.messenger.application.service.MessageSender;
import com.polarishb.pabal.messenger.application.service.context.ChatRoomAccess;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomState;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.ChatRoomMemberState;
import com.polarishb.pabal.messenger.contract.persistence.chatroommember.PersistedChatRoomMember;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.domain.exception.DuplicateMessageException;
import com.polarishb.pabal.messenger.domain.model.ChatRoom;
import com.polarishb.pabal.messenger.domain.model.ChatRoomMember;
import com.polarishb.pabal.messenger.domain.model.Message;
import com.polarishb.pabal.messenger.domain.model.type.MessageStatus;
import com.polarishb.pabal.messenger.domain.model.type.MessageType;
import com.polarishb.pabal.messenger.domain.model.type.RoomStatus;
import com.polarishb.pabal.messenger.domain.model.type.RoomType;
import com.polarishb.pabal.messenger.domain.model.vo.OptionalName;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SendMessageCommandHandlerTest {

    @Mock
    private MessageSendSupport messageSendSupport;

    @Mock
    private ChatRoomAccessSupport chatRoomAccessSupport;

    @Mock
    private ClockPort clockPort;

    @Mock
    private MessageSendMetrics messageSendMetrics;

    private SendMessageCommandHandler sendMessageCommandHandler;

    @BeforeEach
    void setUp() {
        sendMessageCommandHandler = new SendMessageCommandHandler(
                new MessageSender(
                        messageSendSupport,
                        chatRoomAccessSupport,
                        messageSendMetrics,
                        new RetryingTransaction(TransactionOperations.withoutTransaction())
                ),
                clockPort
        );
    }

    @Test
    void handle_creates_message_with_clock_port_time() {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID clientMessageId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();
        Instant now = Instant.parse("2026-04-02T12:00:00Z");

        SendMessageCommand command = new SendMessageCommand(tenantId, senderId, chatRoomId, clientMessageId, "hello");

        PersistedChatRoom chatRoom = new PersistedChatRoom(
                ChatRoom.reconstitute(
                        chatRoomId,
                        RoomType.GROUP,
                        new OptionalName("team"),
                        senderId,
                        tenantId,
                        null,
                        RoomStatus.ACTIVE,
                        null,
                        null,
                        0L,
                        null,
                        now,
                        now,
                        null
                ),
                new ChatRoomState(
                        chatRoomId,
                        RoomType.GROUP,
                        "team",
                        senderId,
                        tenantId,
                        null,
                        RoomStatus.ACTIVE,
                        null,
                        null,
                        0L,
                        null,
                        now,
                        now,
                        null,
                        0L
                )
        );
        PersistedChatRoomMember member = new PersistedChatRoomMember(
                ChatRoomMember.reconstitute(
                        UUID.randomUUID(),
                        tenantId,
                        chatRoomId,
                        senderId,
                        null,
                        0L,
                        null,
                        now,
                        null,
                        now,
                        now
                ),
                new ChatRoomMemberState(
                        UUID.randomUUID(),
                        tenantId,
                        chatRoomId,
                        senderId,
                        null,
                        0L,
                        null,
                        now,
                        null,
                        now,
                        now,
                        0L
                )
        );
        MessageState savedState = new MessageState(
                messageId,
                tenantId,
                chatRoomId,
                senderId,
                clientMessageId,
                1L,
                MessageType.USER,
                "hello",
                MessageStatus.ACTIVE,
                null,
                now,
                now,
                null,
                0L
        );
        when(clockPort.now()).thenReturn(now);
        when(chatRoomAccessSupport.loadSendableActiveMember(tenantId, chatRoomId, senderId))
                .thenReturn(new ChatRoomAccess(chatRoom, member));
        when(messageSendSupport.findDuplicate(command)).thenReturn(Optional.empty());
        when(messageSendSupport.send(any(PersistedChatRoom.class), any(Message.class), eq(List.of()))).thenReturn(savedState);
        when(messageSendSupport.toSentResult(savedState)).thenReturn(new SendMessageResult(chatRoomId, messageId, 1L, clientMessageId, now, false));

        SendMessageResult result = sendMessageCommandHandler.handle(command);

        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(messageSendSupport).send(any(PersistedChatRoom.class), messageCaptor.capture(), eq(List.of()));

        assertThat(messageCaptor.getValue().getCreatedAt()).isEqualTo(now);
        assertThat(messageCaptor.getValue().getSequence()).isNull();
        assertThat(result.createdAt()).isEqualTo(now);
        verify(messageSendMetrics).recordSent();
        verify(messageSendMetrics, never()).recordDuplicate();
        verify(messageSendMetrics, never()).recordFailed();
    }

    @Test
    void handle_returns_duplicate_result_when_insert_races_with_existing_client_message() {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID clientMessageId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();
        Instant now = Instant.parse("2026-04-02T12:00:00Z");

        SendMessageCommand command = new SendMessageCommand(tenantId, senderId, chatRoomId, clientMessageId, "hello");

        PersistedChatRoom chatRoom = new PersistedChatRoom(
                ChatRoom.reconstitute(
                        chatRoomId,
                        RoomType.GROUP,
                        new OptionalName("team"),
                        senderId,
                        tenantId,
                        null,
                        RoomStatus.ACTIVE,
                        null,
                        null,
                        0L,
                        null,
                        now,
                        now,
                        null
                ),
                new ChatRoomState(
                        chatRoomId,
                        RoomType.GROUP,
                        "team",
                        senderId,
                        tenantId,
                        null,
                        RoomStatus.ACTIVE,
                        null,
                        null,
                        0L,
                        null,
                        now,
                        now,
                        null,
                        0L
                )
        );
        PersistedChatRoomMember member = new PersistedChatRoomMember(
                ChatRoomMember.reconstitute(
                        UUID.randomUUID(),
                        tenantId,
                        chatRoomId,
                        senderId,
                        null,
                        0L,
                        null,
                        now,
                        null,
                        now,
                        now
                ),
                new ChatRoomMemberState(
                        UUID.randomUUID(),
                        tenantId,
                        chatRoomId,
                        senderId,
                        null,
                        0L,
                        null,
                        now,
                        null,
                        now,
                        now,
                        0L
                )
        );
        MessageState duplicateState = new MessageState(
                messageId,
                tenantId,
                chatRoomId,
                senderId,
                clientMessageId,
                1L,
                MessageType.USER,
                "hello",
                MessageStatus.ACTIVE,
                null,
                now,
                now,
                null,
                0L
        );
        SendMessageResult duplicateResult = new SendMessageResult(chatRoomId, messageId, 1L, clientMessageId, now, true);

        when(clockPort.now()).thenReturn(now);
        when(chatRoomAccessSupport.loadSendableActiveMember(tenantId, chatRoomId, senderId))
                .thenReturn(new ChatRoomAccess(chatRoom, member));
        when(messageSendSupport.findDuplicate(command))
                .thenReturn(Optional.empty(), Optional.of(duplicateState));
        when(messageSendSupport.send(any(PersistedChatRoom.class), any(Message.class), eq(List.of())))
                .thenThrow(new DuplicateMessageException());
        when(messageSendSupport.toDuplicateResult(duplicateState)).thenReturn(duplicateResult);

        SendMessageResult result = sendMessageCommandHandler.handle(command);

        assertThat(result).isEqualTo(duplicateResult);
        verify(messageSendSupport, never()).toSentResult(any());
        verify(messageSendMetrics).recordDuplicate();
        verify(messageSendMetrics, never()).recordSent();
        verify(messageSendMetrics, never()).recordFailed();
    }

    @Test
    void handle_records_failed_metric_when_send_flow_throws() {
        UUID tenantId = UUID.randomUUID();
        UUID chatRoomId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID clientMessageId = UUID.randomUUID();

        SendMessageCommand command = new SendMessageCommand(tenantId, senderId, chatRoomId, clientMessageId, "hello");

        when(chatRoomAccessSupport.loadSendableActiveMember(tenantId, chatRoomId, senderId))
                .thenThrow(new IllegalStateException("room unavailable"));

        assertThatThrownBy(() -> sendMessageCommandHandler.handle(command))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("room unavailable");

        verify(messageSendMetrics).recordFailed();
        verify(messageSendMetrics, never()).recordSent();
        verify(messageSendMetrics, never()).recordDuplicate();
    }
}
