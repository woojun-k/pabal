package com.polarishb.pabal.messenger.application.query.handler;

import java.util.UUID;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageFileReadRepository;
import com.polarishb.pabal.common.cqrs.QueryHandler;
import com.polarishb.pabal.messenger.application.query.input.ListMessagesQuery;
import com.polarishb.pabal.messenger.application.query.mapper.MessageQueryMapper;
import com.polarishb.pabal.messenger.application.query.output.MessageDto;
import com.polarishb.pabal.messenger.application.query.output.MessagePageDto;
import com.polarishb.pabal.messenger.application.service.ChatRoomReadAccessSupport;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageReactionReadRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageReadRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
@RequiredArgsConstructor
public class ListMessagesHandler implements QueryHandler<ListMessagesQuery, MessagePageDto> {

    private final MessageReadRepository messageReadRepository;
    private final MessageReactionReadRepository messageReactionReadRepository;
    private final MessageFileReadRepository messageFileReadRepository;
    private final MessageQueryMapper messageQueryMapper;
    private final ChatRoomReadAccessSupport chatRoomReadAccessSupport;

    @Override
    @Transactional(readOnly = true)
    public MessagePageDto handle(ListMessagesQuery query) {
        chatRoomReadAccessSupport.loadReadableActiveMember(
                query.tenantId(),
                query.chatRoomId(),
                query.userId()
        );

        int fetchSize = query.size() + 1;

        List<MessageState> fetched = messageReadRepository.findByTenantIdAndChatRoomIdBeforeSequence(
                query.tenantId(),
                query.chatRoomId(),
                query.cursor(),
                fetchSize
        );

        boolean hasNext = fetched.size() > query.size();
        List<MessageState> page = hasNext
                ? fetched.subList(0, query.size())
                : fetched;

        Long nextCursor = null;
        if (hasNext && !page.isEmpty()) {
            nextCursor = page.get(page.size() - 1).sequence();
        }

        List<UUID> messageIds = page.stream().map(MessageState::id).toList();
        List<MessageDto> messages = messageQueryMapper.toMessageDtosOldestFirst(
                page,
                messageReactionReadRepository.findAllByTenantIdAndMessageIds(query.tenantId(), messageIds),
                messageFileReadRepository.findAllByTenantIdAndMessageIds(query.tenantId(), messageIds)
        );

        return new MessagePageDto(messages, nextCursor, hasNext);
    }
}
