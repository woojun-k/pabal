package com.polarishb.pabal.messenger.api.command.mapper;

import com.polarishb.pabal.messenger.api.command.http.request.*;
import com.polarishb.pabal.messenger.api.command.http.response.*;
import com.polarishb.pabal.messenger.application.command.input.*;
import com.polarishb.pabal.messenger.application.command.output.*;
import com.polarishb.pabal.security.authentication.PabalPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
public class ChatCommandMapper {

    public SendMessageCommand toSendMessageCommand(
            UUID chatRoomId,
            SendMessageRequest request,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new SendMessageCommand(
                principal.tenantId(),
                principal.userId(),
                chatRoomId,
                request.clientMessageId(),
                request.content()
        );
    }

    public SendReplyCommand toSendReplyCommand(
            UUID chatRoomId,
            UUID replyToMessageId,
            SendReplyRequest request,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new SendReplyCommand(
                principal.tenantId(),
                principal.userId(),
                chatRoomId,
                request.clientMessageId(),
                replyToMessageId,
                request.content()
        );
    }

    public EditMessageCommand toEditMessageCommand(
            UUID chatRoomId,
            UUID messageId,
            EditMessageRequest request,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new EditMessageCommand(
                principal.tenantId(),
                chatRoomId,
                messageId,
                principal.userId(),
                request.newContent()
        );
    }

    public SetMessageReactionCommand toSetMessageReactionCommand(
            UUID chatRoomId,
            UUID messageId,
            String emoji,
            boolean reacted,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new SetMessageReactionCommand(
                principal.tenantId(),
                chatRoomId,
                messageId,
                principal.userId(),
                emoji,
                reacted
        );
    }

    public DeleteMessageCommand toDeleteMessageCommand(
            UUID chatRoomId,
            UUID messageId,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new DeleteMessageCommand(
                principal.tenantId(),
                chatRoomId,
                messageId,
                principal.userId()
        );
    }

    public MarkReadCommand toMarkReadCommand(
            UUID chatRoomId,
            MarkReadRequest request,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new MarkReadCommand(
                principal.tenantId(),
                chatRoomId,
                principal.userId(),
                request.lastReadMessageId()
        );
    }

    public JoinRoomCommand toJoinRoomCommand(
            UUID chatRoomId,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new JoinRoomCommand(
                principal.tenantId(),
                chatRoomId,
                principal.userId()
        );
    }

    public LeaveRoomCommand toLeaveRoomCommand(
            UUID chatRoomId,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new LeaveRoomCommand(
                principal.tenantId(),
                chatRoomId,
                principal.userId()
        );
    }

    public CreateGroupRoomCommand toCreateGroupRoomCommand(
            CreateGroupRoomRequest request,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new CreateGroupRoomCommand(
                principal.tenantId(),
                principal.userId(),
                request.participantIds(),
                request.roomName()
        );
    }

    public CreateChannelRoomCommand toCreateChannelRoomCommand(
            CreateChannelRoomRequest request,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new CreateChannelRoomCommand(
                principal.tenantId(),
                principal.userId(),
                request.workspaceId(),
                request.channelName(),
                request.isPrivate(),
                request.description(),
                request.participantIds() != null ? request.participantIds() : List.of()
        );
    }

    public ScheduleRoomDeletionCommand toScheduleRoomDeletionCommand(
            UUID chatRoomId,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new ScheduleRoomDeletionCommand(
                principal.tenantId(),
                chatRoomId,
                principal.userId()
        );
    }

    public DeleteRoomImmediatelyCommand toDeleteRoomImmediatelyCommand(
            UUID chatRoomId,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new DeleteRoomImmediatelyCommand(
                principal.tenantId(),
                chatRoomId,
                principal.userId()
        );
    }

    public GetOrCreateDirectRoomCommand toGetOrCreateDirectRoomCommand(
            GetOrCreateDirectRoomRequest request,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new GetOrCreateDirectRoomCommand(
                principal.tenantId(),
                principal.userId(),
                request.participantId()
        );
    }

    public SendMessageResponse toSendMessageResponse(SendMessageResult result) {
        return new SendMessageResponse(
                result.messageId(),
                result.sequence(),
                result.clientMessageId(),
                result.createdAt(),
                result.isDuplicated()
        );
    }

    public EditMessageResponse toEditMessageResponse(EditMessageResult result) {
        return new EditMessageResponse(
                result.messageId(),
                result.sequence(),
                result.content(),
                result.updatedAt()
        );
    }

    public DeleteMessageResponse toDeleteMessageResponse(DeleteMessageResult result) {
        return new DeleteMessageResponse(
                result.messageId(),
                result.sequence(),
                result.deletedAt()
        );
    }

    public CreateRoomResponse toCreateRoomResponse(CreateRoomResult result) {
        return new CreateRoomResponse(
                result.chatRoomId(),
                result.roomName()
        );
    }

    public GetOrCreateDirectRoomResponse toGetOrCreateDirectRoomResponse(GetOrCreateDirectRoomResult result) {
        return new GetOrCreateDirectRoomResponse(
                result.chatRoomId()
        );
    }
}
