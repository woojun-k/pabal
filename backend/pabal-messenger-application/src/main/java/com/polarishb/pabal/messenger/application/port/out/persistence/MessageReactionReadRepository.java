package com.polarishb.pabal.messenger.application.port.out.persistence;

import com.polarishb.pabal.messenger.contract.persistence.message.MessageReactionState;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface MessageReactionReadRepository {

    /** 먼저 남긴 반응부터 반환한다. */
    List<MessageReactionState> findAllByTenantIdAndMessageIds(UUID tenantId, Collection<UUID> messageIds);
}
