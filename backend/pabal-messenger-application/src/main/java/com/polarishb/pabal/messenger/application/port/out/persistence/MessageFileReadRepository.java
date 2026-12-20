package com.polarishb.pabal.messenger.application.port.out.persistence;

import com.polarishb.pabal.messenger.contract.persistence.message.MessageFileData;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageFileState;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MessageFileReadRepository {

    /** 한 메시지의 파일은 첨부한 순서로 반환한다. */
    List<MessageFileState> findAllByTenantIdAndMessageIds(UUID tenantId, Collection<UUID> messageIds);

    Optional<MessageFileData> findData(UUID tenantId, UUID chatRoomId, UUID fileId);
}
