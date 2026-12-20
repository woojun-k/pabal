package com.polarishb.pabal.messenger.integration;

import java.util.List;
import com.polarishb.pabal.PabalApplication;
import com.polarishb.pabal.messenger.application.command.handler.SendMessageCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.SendReplyCommandHandler;
import com.polarishb.pabal.messenger.application.command.input.GetOrCreateDirectRoomCommand;
import com.polarishb.pabal.messenger.application.command.input.SendMessageCommand;
import com.polarishb.pabal.messenger.application.command.input.SendReplyCommand;
import com.polarishb.pabal.messenger.application.command.output.SendMessageResult;
import com.polarishb.pabal.messenger.application.facade.DirectMessageFacade;
import com.polarishb.pabal.support.PabalSpringBootIntegrationTest;
import com.polarishb.pabal.tenant.application.command.handler.CreateTenantCommandHandler;
import com.polarishb.pabal.tenant.application.command.input.CreateTenantCommand;
import com.polarishb.pabal.user.application.command.handler.CreateUserCommandHandler;
import com.polarishb.pabal.user.application.command.input.CreateUserCommand;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 메시지 전송 1건이 DB 커넥션을 동시에 2개 이상 요구하지 않는지 검증한다.
 * 풀 크기를 1로 고정했으므로, 전송 중에 트랜잭션을 하나 더 열면 커넥션 타임아웃으로 실패한다.
 */
@PabalSpringBootIntegrationTest(
        classes = PabalApplication.class,
        properties = {
                "spring.datasource.hikari.maximum-pool-size=1",
                "spring.datasource.hikari.connection-timeout=3000"
        }
)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class MessageSendConnectionUsageIntegrationTest {

    @Autowired
    private CreateTenantCommandHandler createTenantCommandHandler;

    @Autowired
    private CreateUserCommandHandler createUserCommandHandler;

    @Autowired
    private DirectMessageFacade directMessageFacade;

    @Autowired
    private SendMessageCommandHandler sendMessageCommandHandler;

    @Autowired
    private SendReplyCommandHandler sendReplyCommandHandler;

    @Test
    void send_and_reply_complete_with_a_single_pooled_connection() {
        UUID tenantId = createTenantCommandHandler.handle(new CreateTenantCommand("Tenant")).tenantId();
        UUID senderId = UUID.randomUUID();
        UUID participantId = UUID.randomUUID();
        createUserCommandHandler.handle(new CreateUserCommand(senderId, tenantId, "Sender", null));
        createUserCommandHandler.handle(new CreateUserCommand(participantId, tenantId, "Participant", null));
        UUID chatRoomId = directMessageFacade.send(
                new GetOrCreateDirectRoomCommand(tenantId, senderId, participantId), UUID.randomUUID(), "first", List.of()
        ).chatRoomId();
        UUID clientMessageId = UUID.randomUUID();

        SendMessageResult sent = sendMessageCommandHandler.handle(
                new SendMessageCommand(tenantId, senderId, chatRoomId, clientMessageId, "hello")
        );
        SendMessageResult duplicated = sendMessageCommandHandler.handle(
                new SendMessageCommand(tenantId, senderId, chatRoomId, clientMessageId, "hello")
        );
        SendMessageResult reply = sendReplyCommandHandler.handle(
                new SendReplyCommand(tenantId, participantId, chatRoomId, UUID.randomUUID(), sent.messageId(), "hi")
        );

        assertThat(sent.isDuplicated()).isFalse();
        assertThat(sent.sequence()).isEqualTo(2L);
        assertThat(duplicated.isDuplicated()).isTrue();
        assertThat(duplicated.messageId()).isEqualTo(sent.messageId());
        assertThat(reply.isDuplicated()).isFalse();
        assertThat(reply.sequence()).isEqualTo(3L);
    }
}
