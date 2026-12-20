package com.polarishb.pabal.messenger.application.query.handler;

import com.polarishb.pabal.messenger.domain.model.vo.ImageToken;
import com.polarishb.pabal.common.cqrs.QueryHandler;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageReadRepository;
import com.polarishb.pabal.messenger.application.query.input.SearchMessagesQuery;
import com.polarishb.pabal.messenger.application.query.output.FoundMessageDto;
import com.polarishb.pabal.messenger.application.query.output.MessageSearchPageDto;
import com.polarishb.pabal.messenger.application.service.ChatRoomReadAccessSupport;
import com.polarishb.pabal.messenger.application.service.MentionNameSupport;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.domain.exception.MessageNotFoundException;
import com.polarishb.pabal.messenger.domain.policy.MentionToken;
import com.polarishb.pabal.messenger.domain.policy.MessageExcerpt;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class SearchMessagesHandler implements QueryHandler<SearchMessagesQuery, MessageSearchPageDto> {

    private final ChatRoomReadAccessSupport chatRoomReadAccessSupport;
    private final MessageReadRepository messageReadRepository;
    private final MentionNameSupport mentionNameSupport;

    @Override
    @Transactional(readOnly = true)
    public MessageSearchPageDto handle(SearchMessagesQuery query) {
        Set<UUID> roomIds = findRoomIdsToSearch(query);
        MessageState cursor = query.cursor() == null
                ? null
                : messageReadRepository.findByTenantIdAndId(query.tenantId(), query.cursor())
                        .orElseThrow(() -> new MessageNotFoundException(query.cursor()));

        List<MessageState> fetched = messageReadRepository.searchLatest(
                query.tenantId(),
                roomIds,
                query.keyword(),
                cursor,
                query.size() + 1
        );
        boolean hasNext = fetched.size() > query.size();
        List<MessageState> page = hasNext ? fetched.subList(0, query.size()) : fetched;

        return new MessageSearchPageDto(
                toFoundMessages(query, page),
                hasNext ? page.getLast().id() : null,
                hasNext
        );
    }

    private Set<UUID> findRoomIdsToSearch(SearchMessagesQuery query) {
        if (query.chatRoomId() == null) {
            return chatRoomReadAccessSupport.findReadableRoomIds(query.tenantId(), query.userId());
        }
        chatRoomReadAccessSupport.loadReadableActiveMember(query.tenantId(), query.chatRoomId(), query.userId());
        return Set.of(query.chatRoomId());
    }

    private List<FoundMessageDto> toFoundMessages(SearchMessagesQuery query, List<MessageState> messages) {
        Map<UUID, String> excerpts = new HashMap<>();
        messages.forEach(message ->
                excerpts.put(message.id(), MessageExcerpt.around(message.content(), query.keyword())));
        Map<UUID, String> mentionedNames = mentionNameSupport.findNames(query.tenantId(), excerpts.values());

        return messages.stream()
                .map(message -> new FoundMessageDto(
                        message.id(),
                        message.chatRoomId(),
                        message.senderId(),
                        message.sequence(),
                        ImageToken.replaceWithLabel(
                                MentionToken.replaceWithNames(excerpts.get(message.id()), mentionedNames)
                        ),
                        message.createdAt()
                ))
                .toList();
    }
}
