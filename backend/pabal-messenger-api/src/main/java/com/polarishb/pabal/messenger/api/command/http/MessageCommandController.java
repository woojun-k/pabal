package com.polarishb.pabal.messenger.api.command.http;

import com.polarishb.pabal.messenger.api.command.http.request.*;
import com.polarishb.pabal.messenger.api.command.http.response.*;
import com.polarishb.pabal.messenger.api.command.mapper.MessageCommandMapper;
import com.polarishb.pabal.messenger.application.command.handler.*;
import com.polarishb.pabal.messenger.application.facade.DirectMessageFacade;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class MessageCommandController {

    private final MessageCommandMapper messageCommandMapper;
    private final SendMessageCommandHandler sendMessageCommandHandler;
    private final DirectMessageFacade directMessageFacade;
    private final SendReplyCommandHandler sendReplyCommandHandler;
    private final EditMessageCommandHandler editMessageCommandHandler;
    private final DeleteMessageCommandHandler deleteMessageCommandHandler;
    private final SetMessageReactionCommandHandler setMessageReactionCommandHandler;
    private final MarkReadCommandHandler markReadCommandHandler;

    @PostMapping("/chat-rooms/{chatRoomId}/messages")
    public SendMessageResponse sendMessage(
            @PathVariable UUID chatRoomId,
            @Valid @RequestBody SendMessageRequest request,
            Authentication authentication
    ) {
        return messageCommandMapper.toSendMessageResponse(
                sendMessageCommandHandler.handle(
                        messageCommandMapper.toSendMessageCommand(chatRoomId, request, authentication)
                )
        );
    }

    /** 상대에게 메시지를 보낸다. 1:1 대화방이 없으면 함께 만든다. */
    @PostMapping("/chat-rooms/direct")
    public SendMessageResponse sendDirectMessage(
            @Valid @RequestBody SendDirectMessageRequest request,
            Authentication authentication
    ) {
        return messageCommandMapper.toSendMessageResponse(
                directMessageFacade.send(
                        messageCommandMapper.toGetOrCreateDirectRoomCommand(request, authentication),
                        request.clientMessageId(),
                        request.content(),
                        request.fileIds()
                )
        );
    }

    @PostMapping("/chat-rooms/{chatRoomId}/messages/{replyToMessageId}/replies")
    public SendMessageResponse sendReply(
            @PathVariable UUID chatRoomId,
            @PathVariable UUID replyToMessageId,
            @Valid @RequestBody SendReplyRequest request,
            Authentication authentication
    ) {
        return messageCommandMapper.toSendMessageResponse(
                sendReplyCommandHandler.handle(
                        messageCommandMapper.toSendReplyCommand(chatRoomId, replyToMessageId, request, authentication)
                )
        );
    }

    @PatchMapping("/chat-rooms/{chatRoomId}/messages/{messageId}")
    public EditMessageResponse editMessage(
            @PathVariable UUID chatRoomId,
            @PathVariable UUID messageId,
            @Valid @RequestBody EditMessageRequest request,
            Authentication authentication
    ) {
        return messageCommandMapper.toEditMessageResponse(
                editMessageCommandHandler.handle(
                        messageCommandMapper.toEditMessageCommand(chatRoomId, messageId, request, authentication)
                )
        );
    }

    @DeleteMapping("/chat-rooms/{chatRoomId}/messages/{messageId}")
    public DeleteMessageResponse deleteMessage(
            @PathVariable UUID chatRoomId,
            @PathVariable UUID messageId,
            Authentication authentication
    ) {
        return messageCommandMapper.toDeleteMessageResponse(
                deleteMessageCommandHandler.handle(
                        messageCommandMapper.toDeleteMessageCommand(chatRoomId, messageId, authentication)
                )
        );
    }

    @PutMapping("/chat-rooms/{chatRoomId}/messages/{messageId}/reactions/{emoji}")
    public ResponseEntity<Void> addReaction(
            @PathVariable UUID chatRoomId,
            @PathVariable UUID messageId,
            @PathVariable String emoji,
            Authentication authentication
    ) {
        setMessageReactionCommandHandler.handle(
                messageCommandMapper.toSetMessageReactionCommand(chatRoomId, messageId, emoji, true, authentication)
        );
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/chat-rooms/{chatRoomId}/messages/{messageId}/reactions/{emoji}")
    public ResponseEntity<Void> removeReaction(
            @PathVariable UUID chatRoomId,
            @PathVariable UUID messageId,
            @PathVariable String emoji,
            Authentication authentication
    ) {
        setMessageReactionCommandHandler.handle(
                messageCommandMapper.toSetMessageReactionCommand(chatRoomId, messageId, emoji, false, authentication)
        );
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/chat-rooms/{chatRoomId}/read-state")
    public ResponseEntity<Void> markRead(
            @PathVariable UUID chatRoomId,
            @Valid @RequestBody MarkReadRequest request,
            Authentication authentication
    ) {
        markReadCommandHandler.handle(
                messageCommandMapper.toMarkReadCommand(chatRoomId, request, authentication)
        );
        return ResponseEntity.noContent().build();
    }
}
