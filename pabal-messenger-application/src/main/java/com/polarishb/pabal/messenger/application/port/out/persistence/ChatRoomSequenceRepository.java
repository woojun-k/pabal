package com.polarishb.pabal.messenger.application.port.out.persistence;

import java.time.Instant;
import java.util.UUID;

public interface ChatRoomSequenceRepository {

    /**
     * 방 행을 잠근 채 다음 순번을 할당하고 그 메시지를 마지막 메시지로 기록한다.
     * 호출자는 같은 transaction에서 반환된 순번으로 메시지를 저장해야 한다.
     * 사전 검사 이후 방이 비활성화됐으면 전송을 거부한다.
     */
    long appendMessageSequence(UUID tenantId, UUID chatRoomId, UUID messageId, Instant messageAt);
}
