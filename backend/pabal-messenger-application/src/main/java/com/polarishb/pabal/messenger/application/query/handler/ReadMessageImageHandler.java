package com.polarishb.pabal.messenger.application.query.handler;

import com.polarishb.pabal.common.cqrs.QueryHandler;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageImageReadRepository;
import com.polarishb.pabal.messenger.application.query.input.ReadMessageImageQuery;
import com.polarishb.pabal.messenger.application.service.ChatRoomReadAccessSupport;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageImageData;
import com.polarishb.pabal.messenger.domain.exception.MessageImageNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class ReadMessageImageHandler implements QueryHandler<ReadMessageImageQuery, MessageImageData> {

    private final MessageImageReadRepository messageImageReadRepository;
    private final ChatRoomReadAccessSupport chatRoomReadAccessSupport;

    @Override
    @Transactional(readOnly = true)
    public MessageImageData handle(ReadMessageImageQuery query) {
        chatRoomReadAccessSupport.loadReadableActiveMember(
                query.tenantId(),
                query.chatRoomId(),
                query.userId()
        );

        return messageImageReadRepository.findData(query.tenantId(), query.chatRoomId(), query.imageId())
                .orElseThrow(() -> new MessageImageNotFoundException(query.imageId()));
    }
}
