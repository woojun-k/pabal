package com.polarishb.pabal.messenger.application.query.handler;

import com.polarishb.pabal.common.cqrs.QueryHandler;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageFileReadRepository;
import com.polarishb.pabal.messenger.application.query.input.ReadMessageFileQuery;
import com.polarishb.pabal.messenger.application.service.ChatRoomReadAccessSupport;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageFileData;
import com.polarishb.pabal.messenger.domain.exception.MessageFileNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class ReadMessageFileHandler implements QueryHandler<ReadMessageFileQuery, MessageFileData> {

    private final MessageFileReadRepository messageFileReadRepository;
    private final ChatRoomReadAccessSupport chatRoomReadAccessSupport;

    @Override
    @Transactional(readOnly = true)
    public MessageFileData handle(ReadMessageFileQuery query) {
        chatRoomReadAccessSupport.loadReadableActiveMember(
                query.tenantId(),
                query.chatRoomId(),
                query.userId()
        );

        return messageFileReadRepository.findData(query.tenantId(), query.chatRoomId(), query.fileId())
                .orElseThrow(() -> new MessageFileNotFoundException(query.fileId()));
    }
}
