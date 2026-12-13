package com.polarishb.pabal.messenger.application.port.out.persistence;

import com.polarishb.pabal.messenger.contract.persistence.chatroom.PersistedChatRoom;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChatRoomWriteRepository {
    PersistedChatRoom append(PersistedChatRoom persistedChatRoom);
    PersistedChatRoom update(PersistedChatRoom persistedChatRoom);

    /** 삭제 예정 시각이 지난 채널을 오래된 순서로 찾는다. */
    List<UUID> findIdsDueForDeletion(Instant now, int limit);

    /** 채널을 잠근다. 다른 transaction이 이미 잠갔거나 더는 삭제 대상이 아니면 빈 값을 반환한다. */
    Optional<PersistedChatRoom> lockDueForDeletion(UUID id, Instant now);
}
