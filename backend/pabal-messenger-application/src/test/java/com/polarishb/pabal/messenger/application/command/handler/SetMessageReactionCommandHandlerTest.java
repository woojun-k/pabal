package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.common.event.DomainEventPublisher;
import com.polarishb.pabal.messenger.application.command.input.SetMessageReactionCommand;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageReactionRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageReadRepository;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.application.service.ChatRoomAccessSupport;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.domain.event.MessageReactionChangedEvent;
import com.polarishb.pabal.messenger.domain.exception.MemberNotInRoomException;
import com.polarishb.pabal.messenger.domain.exception.MessageAlreadyDeletedException;
import com.polarishb.pabal.messenger.domain.model.type.MessageStatus;
import com.polarishb.pabal.messenger.domain.model.type.MessageType;
import com.polarishb.pabal.messenger.domain.model.vo.ReactionEmoji;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SetMessageReactionCommandHandlerTest {

    private static final Instant NOW = Instant.parse("2026-04-02T12:00:00Z");
    private static final ReactionEmoji THUMBS_UP = new ReactionEmoji("👍");

    private final UUID tenantId = UUID.randomUUID();
    private final UUID roomId = UUID.randomUUID();
    private final UUID messageId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @Mock
    private MessageReadRepository messageReadRepository;

    @Mock
    private MessageReactionRepository messageReactionRepository;

    @Mock
    private ChatRoomAccessSupport chatRoomAccessSupport;

    @Mock
    private DomainEventPublisher eventPublisher;

    @Mock
    private ClockPort clockPort;

    @InjectMocks
    private SetMessageReactionCommandHandler handler;

    @Test
    void handle_publishes_change_when_reaction_is_added_or_removed() {
        MessageState message = givenMessage(MessageStatus.ACTIVE);
        when(clockPort.now()).thenReturn(NOW);
        when(messageReactionRepository.add(message, userId, THUMBS_UP, NOW)).thenReturn(true);
        when(messageReactionRepository.remove(message, userId, THUMBS_UP)).thenReturn(true);

        handler.handle(command(true));
        handler.handle(command(false));

        verify(eventPublisher).publish(event(true));
        verify(eventPublisher).publish(event(false));
    }

    @Test
    void handle_stays_silent_when_nothing_changes() {
        givenMessage(MessageStatus.ACTIVE);
        when(clockPort.now()).thenReturn(NOW);

        handler.handle(command(true));
        handler.handle(command(false));

        verify(eventPublisher, never()).publish(any());
    }

    @Test
    void handle_rejects_deleted_message() {
        givenMessage(MessageStatus.DELETED);

        assertThatThrownBy(() -> handler.handle(command(true))).isInstanceOf(MessageAlreadyDeletedException.class);

        verifyNoInteractions(messageReactionRepository, eventPublisher);
    }

    @Test
    void handle_rejects_user_outside_the_room() {
        when(chatRoomAccessSupport.loadSendableActiveMember(tenantId, roomId, userId))
                .thenThrow(new MemberNotInRoomException(userId));

        assertThatThrownBy(() -> handler.handle(command(true))).isInstanceOf(MemberNotInRoomException.class);

        verifyNoInteractions(messageReactionRepository, eventPublisher);
    }

    private SetMessageReactionCommand command(boolean reacted) {
        return new SetMessageReactionCommand(tenantId, roomId, messageId, userId, THUMBS_UP.value(), reacted);
    }

    private MessageReactionChangedEvent event(boolean reacted) {
        return new MessageReactionChangedEvent(
                tenantId, messageId, roomId, 10L, userId, THUMBS_UP.value(), reacted, NOW, 3L
        );
    }

    private MessageState givenMessage(MessageStatus status) {
        MessageState message = new MessageState(
                messageId,
                tenantId,
                roomId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                10L,
                MessageType.USER,
                "original",
                status,
                null,
                NOW,
                NOW,
                status == MessageStatus.DELETED ? NOW : null,
                3L
        );
        when(messageReadRepository.findByTenantIdAndChatRoomIdAndId(tenantId, roomId, messageId))
                .thenReturn(Optional.of(message));
        return message;
    }
}
