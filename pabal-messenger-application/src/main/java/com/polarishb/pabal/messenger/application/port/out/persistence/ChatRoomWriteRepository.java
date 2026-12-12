package com.polarishb.pabal.messenger.application.port.out.persistence;

import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;

import java.time.Instant;
import java.util.List;

public interface ChatRoomWriteRepository {
    PersistedChatRoom append(PersistedChatRoom persistedChatRoom);
    PersistedChatRoom update(PersistedChatRoom persistedChatRoom);

    /**
     * 삭제 예정 시각이 지난 채널을 오래된 순서로 잠가 반환한다. 다른 트랜잭션이 잠근 채널은 제외한다.
     */
    List<PersistedChatRoom> lockDueForDeletion(Instant now, int limit);
}
