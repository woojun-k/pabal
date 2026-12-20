package com.polarishb.pabal.messenger.application.port.out.persistence;

import com.polarishb.pabal.messenger.contract.persistence.message.MessageImageData;

import java.util.Optional;
import java.util.UUID;

public interface MessageImageReadRepository {

    Optional<MessageImageData> findData(UUID tenantId, UUID chatRoomId, UUID imageId);
}
