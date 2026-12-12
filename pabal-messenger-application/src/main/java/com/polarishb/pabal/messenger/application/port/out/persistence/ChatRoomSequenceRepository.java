package com.polarishb.pabal.messenger.application.port.out.persistence;

import java.time.Instant;
import java.util.UUID;

public interface ChatRoomSequenceRepository {

    /**
     * 방 행을 잠근 채 다음 순번을 할당한다. 사전 검사 이후 방이 비활성화됐으면 전송을 거부한다.
     */
    long allocateNextMessageSequence(UUID tenantId, UUID chatRoomId);

    void updateLastMessageSnapshot(
            UUID tenantId,
            UUID chatRoomId,
            UUID messageId,
            long messageSequence,
            Instant messageAt
    );
}
