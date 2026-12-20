package com.polarishb.pabal.messenger.application.port.out.persistence;

import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.domain.model.vo.MessageImage;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public interface MessageImageRepository {

    /** 아직 메시지에 넣지 않은 이미지로 저장한다. */
    UUID save(UUID tenantId, UUID uploaderId, MessageImage image, Instant createdAt);

    /**
     * 이미지를 메시지에 연결한다. 보낸 사람이 올렸고 다른 메시지에 쓰지 않은 이미지만 연결할 수 있다.
     *
     * @return 모두 연결했으면 {@code true}
     */
    boolean attachAll(MessageState message, Set<UUID> imageIds);

    /** 메시지의 이미지 가운데 {@code imageIds}에 없는 것을 지운다. */
    void deleteAllExcept(MessageState message, Set<UUID> imageIds);

    int deleteUnsentBefore(Instant createdBefore);
}
