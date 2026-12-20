package com.polarishb.pabal.messenger.application.port.out.persistence;

import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.domain.model.vo.MessageFile;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface MessageFileRepository {

    /** 아직 메시지에 첨부하지 않은 파일로 저장한다. */
    UUID save(UUID tenantId, UUID uploaderId, MessageFile file, InputStream data, Instant createdAt);

    /**
     * 파일을 넘긴 순서대로 메시지에 첨부한다. 보낸 사람이 올렸고 다른 메시지에 쓰지 않은 파일만 첨부할 수 있다.
     *
     * @return 모두 첨부했으면 {@code true}
     */
    boolean attachAll(MessageState message, List<UUID> fileIds);

    void deleteAllByMessage(MessageState message);

    int deleteUnsentBefore(Instant createdBefore);
}
