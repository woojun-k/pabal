package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.messenger.domain.model.vo.ImageToken;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageReadRepository;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomState;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.domain.model.type.MessageStatus;
import com.polarishb.pabal.messenger.domain.policy.MentionToken;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/** 여러 방의 마지막 메시지 미리보기를 한 번에 만든다. */
@Component
@RequiredArgsConstructor
public class LastMessagePreviewSupport {

    private static final int MAX_PREVIEW_LENGTH = 100;

    private final MessageReadRepository messageReadRepository;
    private final MentionNameSupport mentionNameSupport;

    /** 마지막 메시지가 없거나 삭제된 방은 결과에 없다. */
    public Map<UUID, String> findPreviews(UUID tenantId, List<ChatRoomState> rooms) {
        List<UUID> lastMessageIds = rooms.stream()
                .map(ChatRoomState::lastMessageId)
                .filter(Objects::nonNull)
                .toList();

        List<MessageState> lastMessages = messageReadRepository.findAllByTenantIdAndIds(tenantId, lastMessageIds).stream()
                .filter(message -> message.status() != MessageStatus.DELETED)
                .toList();
        Map<UUID, String> mentionedNames = mentionNameSupport.findNames(
                tenantId,
                lastMessages.stream().map(MessageState::content).toList()
        );

        return lastMessages.stream().collect(Collectors.toMap(
                MessageState::chatRoomId,
                message -> toPreview(ImageToken.replaceWithLabel(
                        MentionToken.replaceWithNames(message.content(), mentionedNames)
                ))
        ));
    }

    private static String toPreview(String content) {
        if (content.codePointCount(0, content.length()) <= MAX_PREVIEW_LENGTH) {
            return content;
        }
        return content.substring(0, content.offsetByCodePoints(0, MAX_PREVIEW_LENGTH));
    }
}
