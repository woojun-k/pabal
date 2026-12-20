package com.polarishb.pabal.messenger.api.query.http;

import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ContentDisposition;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageFileData;
import com.polarishb.pabal.messenger.application.query.handler.ReadMessageFileHandler;
import java.time.Duration;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.http.CacheControl;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageImageData;
import com.polarishb.pabal.messenger.application.query.handler.ReadMessageImageHandler;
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
    private final ReadMessageImageHandler readMessageImageHandler;
    private final ReadMessageFileHandler readMessageFileHandler;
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

    /** 이미지는 바뀌지 않으므로 브라우저가 다시 요청하지 않게 한다. 다른 사용자와 나누는 cache에는 두지 않는다. */
    @GetMapping("/chat-rooms/{chatRoomId}/images/{imageId}")
    public ResponseEntity<byte[]> readMessageImage(
            @PathVariable UUID chatRoomId,
            @PathVariable UUID imageId,
            Authentication authentication
    ) {
        MessageImageData image = readMessageImageHandler.handle(
                chatQueryMapper.toReadMessageImageQuery(chatRoomId, imageId, authentication)
        );
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.contentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePrivate().immutable())
                .body(image.data());
    }

    /** 어떤 파일이든 올릴 수 있으므로 브라우저가 열지 않고 내려받게 한다. */
    @GetMapping("/chat-rooms/{chatRoomId}/files/{fileId}")
    public ResponseEntity<byte[]> readMessageFile(
            @PathVariable UUID chatRoomId,
            @PathVariable UUID fileId,
            Authentication authentication
    ) {
        MessageFileData file = readMessageFileHandler.handle(
                chatQueryMapper.toReadMessageFileQuery(chatRoomId, fileId, authentication)
        );
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.name(), StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .body(file.data());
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
