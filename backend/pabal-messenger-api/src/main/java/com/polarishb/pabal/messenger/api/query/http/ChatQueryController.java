package com.polarishb.pabal.messenger.api.query.http;

import com.polarishb.pabal.messenger.api.query.http.response.MessagePageResponse;
import com.polarishb.pabal.messenger.api.query.http.response.MessageResponse;
import com.polarishb.pabal.messenger.api.query.http.response.MessageSearchPageResponse;
import com.polarishb.pabal.messenger.api.query.http.response.RoomMemberResponse;
import com.polarishb.pabal.messenger.api.query.http.response.RoomResponse;
import com.polarishb.pabal.messenger.api.query.http.response.UnreadCountResponse;
import com.polarishb.pabal.messenger.api.query.mapper.ChatQueryMapper;
import com.polarishb.pabal.messenger.application.query.handler.GetUnreadCountHandler;
import com.polarishb.pabal.messenger.application.query.handler.ListMessagesHandler;
import com.polarishb.pabal.messenger.application.query.handler.ListRoomMembersHandler;
import com.polarishb.pabal.messenger.application.query.handler.ListRoomsHandler;
import com.polarishb.pabal.messenger.application.query.handler.ReadMessageHandler;
import com.polarishb.pabal.messenger.application.query.handler.SearchMessagesHandler;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ChatQueryController {

    private final ChatQueryMapper chatQueryMapper;
    private final ListRoomsHandler listRoomsHandler;
    private final ListRoomMembersHandler listRoomMembersHandler;
    private final ListMessagesHandler listMessagesHandler;
    private final ReadMessageHandler readMessageHandler;
    private final SearchMessagesHandler searchMessagesHandler;
    private final GetUnreadCountHandler getUnreadCountHandler;

    @GetMapping("/chat-rooms")
    public List<RoomResponse> listRooms(Authentication authentication) {
        return listRoomsHandler.handle(chatQueryMapper.toListRoomsQuery(authentication)).stream()
                .map(chatQueryMapper::toRoomResponse)
                .toList();
    }

    @GetMapping("/chat-rooms/{chatRoomId}/members")
    public List<RoomMemberResponse> listRoomMembers(
            @PathVariable UUID chatRoomId,
            Authentication authentication
    ) {
        return listRoomMembersHandler.handle(chatQueryMapper.toListRoomMembersQuery(chatRoomId, authentication)).stream()
                .map(chatQueryMapper::toRoomMemberResponse)
                .toList();
    }

    @GetMapping("/chat-rooms/{chatRoomId}/messages")
    public MessagePageResponse listMessages(
            @PathVariable UUID chatRoomId,
            @RequestParam(required = false) Long cursor,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) Integer size,
            Authentication authentication
    ) {
        return chatQueryMapper.toMessagePageResponse(
                listMessagesHandler.handle(
                        chatQueryMapper.toListMessagesQuery(chatRoomId, cursor, size, authentication)
                )
        );
    }

    @GetMapping("/chat-rooms/{chatRoomId}/messages/{messageId}")
    public MessageResponse readMessage(
            @PathVariable UUID chatRoomId,
            @PathVariable UUID messageId,
            Authentication authentication
    ) {
        return chatQueryMapper.toMessageResponse(
                readMessageHandler.handle(
                        chatQueryMapper.toReadMessageQuery(chatRoomId, messageId, authentication)
                )
        );
    }

    @GetMapping("/messages/search")
    public MessageSearchPageResponse searchMessages(
            @RequestParam String keyword,
            @RequestParam(required = false) UUID chatRoomId,
            @RequestParam(required = false) UUID cursor,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) Integer size,
            Authentication authentication
    ) {
        return chatQueryMapper.toMessageSearchPageResponse(
                searchMessagesHandler.handle(
                        chatQueryMapper.toSearchMessagesQuery(keyword, chatRoomId, cursor, size, authentication)
                )
        );
    }

    @GetMapping("/chat-rooms/{chatRoomId}/unread-count")
    public UnreadCountResponse getUnreadCount(
            @PathVariable UUID chatRoomId,
            Authentication authentication
    ) {
        return chatQueryMapper.toUnreadCountResponse(
                getUnreadCountHandler.handle(
                        chatQueryMapper.toGetUnreadCountQuery(chatRoomId, authentication)
                )
        );
    }
}
