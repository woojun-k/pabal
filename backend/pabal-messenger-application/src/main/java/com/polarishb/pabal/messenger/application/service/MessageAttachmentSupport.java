package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.common.exception.InvalidInputException;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageFileReadRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageFileRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageImageRepository;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageFileState;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.domain.model.vo.ImageToken;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** 먼저 올려 둔 본문 이미지와 첨부파일을 메시지에 연결한다. */
@Component
@RequiredArgsConstructor
public class MessageAttachmentSupport {

    private final MessageImageRepository messageImageRepository;
    private final MessageFileRepository messageFileRepository;
    private final MessageFileReadRepository messageFileReadRepository;

    /** 본문에 있는 이미지를 메시지에 연결하고, 본문에서 빠진 이미지를 지운다. */
    public void syncImages(MessageState message) {
        Set<UUID> imageIds = ImageToken.findImageIds(message.content());
        if (!messageImageRepository.attachAll(message, imageIds)) {
            throw new InvalidInputException("본문에 넣을 수 없는 이미지가 있습니다");
        }
        messageImageRepository.deleteAllExcept(message, imageIds);
    }

    public List<MessageFileState> attachFiles(MessageState message, List<UUID> fileIds) {
        if (fileIds.isEmpty()) {
            return List.of();
        }
        if (!messageFileRepository.attachAll(message, fileIds)) {
            throw new InvalidInputException("첨부할 수 없는 파일이 있습니다");
        }
        return messageFileReadRepository.findAllByTenantIdAndMessageIds(message.tenantId(), List.of(message.id()));
    }

    public void deleteAll(MessageState message) {
        messageImageRepository.deleteAllExcept(message, Set.of());
        messageFileRepository.deleteAllByMessage(message);
    }
}
