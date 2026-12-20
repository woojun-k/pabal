package com.polarishb.pabal.messenger.api.command.mapper;

import com.polarishb.pabal.messenger.domain.model.vo.MessageFile;
import java.io.InputStream;
import com.polarishb.pabal.common.exception.InvalidInputException;
import com.polarishb.pabal.messenger.domain.model.vo.MessageImage;
import java.util.Base64;
import com.polarishb.pabal.messenger.api.command.http.request.*;
import com.polarishb.pabal.messenger.api.command.http.response.*;
import com.polarishb.pabal.messenger.application.command.input.*;
import com.polarishb.pabal.messenger.application.command.output.*;
import com.polarishb.pabal.security.authentication.PabalPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class MessageCommandMapper {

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
                request.content(),
                request.fileIds()
        );
    }

    public GetOrCreateDirectRoomCommand toGetOrCreateDirectRoomCommand(
            SendDirectMessageRequest request,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new GetOrCreateDirectRoomCommand(
                principal.tenantId(),
                principal.userId(),
                request.participantId()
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
                request.content(),
                request.fileIds()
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

    public UploadMessageImageCommand toUploadMessageImageCommand(
            UploadMessageImageRequest request,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new UploadMessageImageCommand(
                principal.tenantId(),
                principal.userId(),
                MessageImage.of(decode(request.data()))
        );
    }

    public UploadMessageFileCommand toUploadMessageFileCommand(
            MessageFile file,
            InputStream data,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new UploadMessageFileCommand(principal.tenantId(), principal.userId(), file, data);
    }

    private static byte[] decode(String base64) {
        try {
            return Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException ex) {
            throw new InvalidInputException("이미지는 base64 형식이어야 합니다");
        }
    }

    public SendMessageResponse toSendMessageResponse(SendMessageResult result) {
        return new SendMessageResponse(
                result.chatRoomId(),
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
}
