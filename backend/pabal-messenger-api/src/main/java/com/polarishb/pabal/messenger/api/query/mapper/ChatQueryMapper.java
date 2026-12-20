package com.polarishb.pabal.messenger.api.query.mapper;

import com.polarishb.pabal.messenger.application.query.input.ReadMessageFileQuery;
import com.polarishb.pabal.messenger.api.query.http.response.MessageFileResponse;
import com.polarishb.pabal.messenger.application.query.input.ReadMessageImageQuery;
import com.polarishb.pabal.messenger.api.query.http.response.FoundMessageResponse;
import com.polarishb.pabal.messenger.api.query.http.response.MessageReactionResponse;
import com.polarishb.pabal.messenger.api.query.http.response.MessageResponse;
import com.polarishb.pabal.messenger.api.query.http.response.MessagePageResponse;
import com.polarishb.pabal.messenger.api.query.http.response.MessageSearchPageResponse;
import com.polarishb.pabal.messenger.api.query.http.response.RoomMemberResponse;
import com.polarishb.pabal.messenger.api.query.http.response.RoomResponse;
import com.polarishb.pabal.messenger.api.query.http.response.UnreadCountResponse;
import com.polarishb.pabal.messenger.application.query.input.GetUnreadCountQuery;
import com.polarishb.pabal.messenger.application.query.input.ListMessagesQuery;
import com.polarishb.pabal.messenger.application.query.input.ListRoomMembersQuery;
import com.polarishb.pabal.messenger.application.query.input.ListRoomsQuery;
import com.polarishb.pabal.messenger.application.query.input.ReadMessageQuery;
import com.polarishb.pabal.messenger.application.query.input.SearchMessagesQuery;
import com.polarishb.pabal.messenger.application.query.output.MessageDto;
import com.polarishb.pabal.messenger.application.query.output.MessagePageDto;
import com.polarishb.pabal.messenger.application.query.output.MessageSearchPageDto;
import com.polarishb.pabal.messenger.application.query.output.RoomDto;
import com.polarishb.pabal.messenger.application.query.output.RoomMemberDto;
import com.polarishb.pabal.messenger.application.query.output.UnreadCountResult;
import com.polarishb.pabal.messenger.domain.model.vo.SearchKeyword;
import com.polarishb.pabal.security.authentication.PabalPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class ChatQueryMapper {

    public ListRoomsQuery toListRoomsQuery(Authentication authentication) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new ListRoomsQuery(principal.tenantId(), principal.userId());
    }

    public ListRoomMembersQuery toListRoomMembersQuery(UUID chatRoomId, Authentication authentication) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new ListRoomMembersQuery(principal.tenantId(), chatRoomId, principal.userId());
    }

    public RoomMemberResponse toRoomMemberResponse(RoomMemberDto member) {
        return new RoomMemberResponse(member.userId(), member.name());
    }

    public ListMessagesQuery toListMessagesQuery(
            UUID chatRoomId,
            Long cursor,
            Integer size,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new ListMessagesQuery(
                principal.tenantId(),
                chatRoomId,
                principal.userId(),
                cursor,
                size != null ? size : 50
        );
    }

    public ReadMessageQuery toReadMessageQuery(UUID chatRoomId, UUID messageId, Authentication authentication) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new ReadMessageQuery(principal.tenantId(), chatRoomId, messageId, principal.userId());
    }

    public ReadMessageImageQuery toReadMessageImageQuery(UUID chatRoomId, UUID imageId, Authentication authentication) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new ReadMessageImageQuery(principal.tenantId(), chatRoomId, imageId, principal.userId());
    }

    public ReadMessageFileQuery toReadMessageFileQuery(UUID chatRoomId, UUID fileId, Authentication authentication) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new ReadMessageFileQuery(principal.tenantId(), chatRoomId, fileId, principal.userId());
    }

    public SearchMessagesQuery toSearchMessagesQuery(
            String keyword,
            UUID chatRoomId,
            UUID cursor,
            int size,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new SearchMessagesQuery(
                principal.tenantId(),
                principal.userId(),
                chatRoomId,
                new SearchKeyword(keyword),
                cursor,
                size
        );
    }

    public GetUnreadCountQuery toGetUnreadCountQuery(UUID chatRoomId, Authentication authentication) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new GetUnreadCountQuery(principal.tenantId(), chatRoomId, principal.userId());
    }

    public RoomResponse toRoomResponse(RoomDto room) {
        return new RoomResponse(
                room.roomId(),
                room.name(),
                room.type(),
                room.directPartnerId(),
                room.status(),
                room.lastMessageId(),
                room.lastMessageSequence(),
                room.lastMessageAt(),
                room.lastMessagePreview(),
                room.unreadCount(),
                room.hasUnreadMention(),
                room.joinedAt()
        );
    }

    public MessageResponse toMessageResponse(MessageDto message) {
        return new MessageResponse(
                message.messageId(),
                message.chatRoomId(),
                message.senderId(),
                message.clientMessageId(),
                message.sequence(),
                message.content(),
                message.status(),
                message.replyToMessageId(),
                message.createdAt(),
                message.updatedAt(),
                message.deletedAt(),
                message.reactions().stream()
                        .map(reaction -> new MessageReactionResponse(reaction.emoji(), reaction.userIds()))
                        .toList(),
                message.files().stream()
                        .map(file -> new MessageFileResponse(
                                file.fileId(), file.name(), file.contentType(), file.size()
                        ))
                        .toList()
        );
    }

    public MessagePageResponse toMessagePageResponse(MessagePageDto page) {
        return new MessagePageResponse(
                page.messages().stream()
                        .map(this::toMessageResponse)
                        .toList(),
                page.nextCursor(),
                page.hasNext()
        );
    }

    public MessageSearchPageResponse toMessageSearchPageResponse(MessageSearchPageDto page) {
        return new MessageSearchPageResponse(
                page.messages().stream()
                        .map(message -> new FoundMessageResponse(
                                message.messageId(),
                                message.chatRoomId(),
                                message.senderId(),
                                message.sequence(),
                                message.preview(),
                                message.createdAt()
                        ))
                        .toList(),
                page.nextCursor(),
                page.hasNext()
        );
    }

    public UnreadCountResponse toUnreadCountResponse(UnreadCountResult result) {
        return new UnreadCountResponse(result.unreadCount());
    }
}
