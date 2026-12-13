package com.polarishb.pabal.messenger.api.command.ws;

import com.polarishb.pabal.messenger.api.command.ws.request.DeleteMessageWsRequest;
import com.polarishb.pabal.messenger.api.command.ws.request.EditMessageWsRequest;
import com.polarishb.pabal.messenger.api.command.ws.request.SendMessageWsRequest;
import com.polarishb.pabal.messenger.api.command.ws.request.TypingRequest;
import com.polarishb.pabal.messenger.application.command.handler.DeleteMessageCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.EditMessageCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.SendMessageCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.SendTypingCommandHandler;
import com.polarishb.pabal.messenger.application.command.input.DeleteMessageCommand;
import com.polarishb.pabal.messenger.application.command.input.EditMessageCommand;
import com.polarishb.pabal.messenger.application.command.input.SendMessageCommand;
import com.polarishb.pabal.messenger.application.command.input.SendTypingCommand;
import com.polarishb.pabal.security.authentication.PabalPrincipal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.util.UUID;

@Controller
@RequiredArgsConstructor
public class ChatRealtimeCommandController {

    private final SendMessageCommandHandler sendMessageCommandHandler;
    private final EditMessageCommandHandler editMessageCommandHandler;
    private final DeleteMessageCommandHandler deleteMessageCommandHandler;
    private final SendTypingCommandHandler sendTypingCommandHandler;

    @MessageMapping("/chat.message.send")
    public void sendMessage(@Valid SendMessageWsRequest request, Principal principal) {
        sendMessageCommandHandler.handle(
                new SendMessageCommand(
                        request.tenantId(),
                        requireTenantUserId(request.tenantId(), principal),
                        request.chatRoomId(),
                        request.clientMessageId(),
                        request.content()
                )
        );
    }

    @MessageMapping("/chat.message.edit")
    public void editMessage(@Valid EditMessageWsRequest request, Principal principal) {
        editMessageCommandHandler.handle(
                new EditMessageCommand(
                        request.tenantId(),
                        request.chatRoomId(),
                        request.messageId(),
                        requireTenantUserId(request.tenantId(), principal),
                        request.newContent()
                )
        );
    }

    @MessageMapping("/chat.message.delete")
    public void deleteMessage(@Valid DeleteMessageWsRequest request, Principal principal) {
        deleteMessageCommandHandler.handle(
                new DeleteMessageCommand(
                        request.tenantId(),
                        request.chatRoomId(),
                        request.messageId(),
                        requireTenantUserId(request.tenantId(), principal)
                )
        );
    }

    @MessageMapping("/chat.typing.start")
    public void typingStart(@Valid TypingRequest request, Principal principal) {
        sendTypingCommandHandler.handle(
                SendTypingCommand.started(
                        request.tenantId(),
                        request.chatRoomId(),
                        requireTenantUserId(request.tenantId(), principal)
                )
        );
    }

    @MessageMapping("/chat.typing.stop")
    public void typingStop(@Valid TypingRequest request, Principal principal) {
        sendTypingCommandHandler.handle(
                SendTypingCommand.stopped(
                        request.tenantId(),
                        request.chatRoomId(),
                        requireTenantUserId(request.tenantId(), principal)
                )
        );
    }

    private UUID requireTenantUserId(UUID tenantId, Principal principal) {
        PabalPrincipal authenticated = PabalPrincipal.require(principal);
        if (!tenantId.equals(authenticated.tenantId())) {
            throw new AccessDeniedException("Tenant mismatch");
        }
        return authenticated.userId();
    }
}
