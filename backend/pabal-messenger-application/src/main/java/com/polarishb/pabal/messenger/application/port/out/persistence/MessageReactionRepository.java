package com.polarishb.pabal.messenger.application.port.out.persistence;

import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.domain.model.vo.ReactionEmoji;

import java.time.Instant;
import java.util.UUID;

public interface MessageReactionRepository {

    /** @return 새로 추가했으면 {@code true}, 이미 있었으면 {@code false} */
    boolean add(MessageState message, UUID userId, ReactionEmoji emoji, Instant createdAt);

    /** @return 지웠으면 {@code true}, 없었으면 {@code false} */
    boolean remove(MessageState message, UUID userId, ReactionEmoji emoji);
}
