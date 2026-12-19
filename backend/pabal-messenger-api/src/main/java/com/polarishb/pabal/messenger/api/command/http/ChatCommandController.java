package com.polarishb.pabal.messenger.api.command.http;

import com.polarishb.pabal.messenger.api.command.http.request.*;
import com.polarishb.pabal.messenger.api.command.http.response.*;
import com.polarishb.pabal.messenger.api.command.mapper.ChatCommandMapper;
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
public class ChatCommandController {

    private final ChatCommandMapper chatCommandMapper;
    private final SendMessageCommandHandler sendMessageCommandHandler;
    private final DirectMessageFacade directMessageFacade;
    private final SendReplyCommandHandler sendReplyCommandHandler;
    private final EditMessageCommandHandler editMessageCommandHandler;
    private final DeleteMessageCommandHandler deleteMessageCommandHandler;
    private final SetMessageReactionCommandHandler setMessageReactionCommandHandler;
    private final MarkReadCommandHandler markReadCommandHandler;
    private final JoinRoomCommandHandler joinRoomCommandHandler;
    private final LeaveRoomCommandHandler leaveRoomCommandHandler;
    private final CreateGroupRoomCommandHandler createGroupRoomCommandHandler;
    private final CreateChannelRoomCommandHandler createChannelRoomCommandHandler;
    private final ScheduleRoomDeletionCommandHandler scheduleRoomDeletionCommandHandler;
    private final DeleteRoomImmediatelyCommandHandler deleteRoomImmediatelyCommandHandler;


    @PostMapping("/chat-rooms/{chatRoomId}/messages")
    public SendMessageResponse sendMessage(
            @PathVariable UUID chatRoomId,
            @Valid @RequestBody SendMessageRequest request,
            Authentication authentication
    ) {
        return chatCommandMapper.toSendMessageResponse(
                sendMessageCommandHandler.handle(
                        chatCommandMapper.toSendMessageCommand(chatRoomId, request, authentication)
                )
        );
    }

    /** 상대에게 메시지를 보낸다. 1:1 대화방이 없으면 함께 만든다. */
    @PostMapping("/chat-rooms/direct")
    public SendMessageResponse sendDirectMessage(
            @Valid @RequestBody SendDirectMessageRequest request,
            Authentication authentication
    ) {
        return chatCommandMapper.toSendMessageResponse(
                directMessageFacade.send(
                        chatCommandMapper.toGetOrCreateDirectRoomCommand(request, authentication),
                        request.clientMessageId(),
                        request.content()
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
        return chatCommandMapper.toSendMessageResponse(
                sendReplyCommandHandler.handle(
                        chatCommandMapper.toSendReplyCommand(chatRoomId, replyToMessageId, request, authentication)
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
        return chatCommandMapper.toEditMessageResponse(
                editMessageCommandHandler.handle(
                        chatCommandMapper.toEditMessageCommand(chatRoomId, messageId, request, authentication)
                )
        );
    }

    @DeleteMapping("/chat-rooms/{chatRoomId}/messages/{messageId}")
    public DeleteMessageResponse deleteMessage(
            @PathVariable UUID chatRoomId,
            @PathVariable UUID messageId,
            Authentication authentication
    ) {
        return chatCommandMapper.toDeleteMessageResponse(
                deleteMessageCommandHandler.handle(
                        chatCommandMapper.toDeleteMessageCommand(chatRoomId, messageId, authentication)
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
                chatCommandMapper.toSetMessageReactionCommand(chatRoomId, messageId, emoji, true, authentication)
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
                chatCommandMapper.toSetMessageReactionCommand(chatRoomId, messageId, emoji, false, authentication)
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
                chatCommandMapper.toMarkReadCommand(chatRoomId, request, authentication)
        );
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/chat-rooms/{chatRoomId}/members/me")
    public ResponseEntity<Void> joinRoom(
            @PathVariable UUID chatRoomId,
            Authentication authentication
    ) {
        joinRoomCommandHandler.handle(
                chatCommandMapper.toJoinRoomCommand(chatRoomId, authentication)
        );
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/chat-rooms/{chatRoomId}/members/me")
    public ResponseEntity<Void> leaveRoom(
            @PathVariable UUID chatRoomId,
            Authentication authentication
    ) {
        leaveRoomCommandHandler.handle(
                chatCommandMapper.toLeaveRoomCommand(chatRoomId, authentication)
        );
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/chat-rooms/groups")
    public CreateRoomResponse createGroupRoom(
            @Valid @RequestBody CreateGroupRoomRequest request,
            Authentication authentication
    ) {
        return chatCommandMapper.toCreateRoomResponse(
                createGroupRoomCommandHandler.handle(
                        chatCommandMapper.toCreateGroupRoomCommand(request, authentication)
                )
        );
    }

    @PostMapping("/chat-rooms/channels")
    public CreateRoomResponse createChannelRoom(
            @Valid @RequestBody CreateChannelRoomRequest request,
            Authentication authentication
    ) {
        return chatCommandMapper.toCreateRoomResponse(
                createChannelRoomCommandHandler.handle(
                        chatCommandMapper.toCreateChannelRoomCommand(request, authentication)
                )
        );
    }

    @PutMapping("/chat-rooms/{chatRoomId}/deletion-schedule")
    public ResponseEntity<Void> scheduleRoomDeletion(
            @PathVariable UUID chatRoomId,
            Authentication authentication
    ) {
        scheduleRoomDeletionCommandHandler.handle(
                chatCommandMapper.toScheduleRoomDeletionCommand(chatRoomId, authentication)
        );
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/chat-rooms/{chatRoomId}")
    public ResponseEntity<Void> deleteRoomImmediately(
            @PathVariable UUID chatRoomId,
            Authentication authentication
    ) {
        deleteRoomImmediatelyCommandHandler.handle(
                chatCommandMapper.toDeleteRoomImmediatelyCommand(chatRoomId, authentication)
        );
        return ResponseEntity.noContent().build();
    }
}
