package com.polarishb.pabal.messenger.application.query.input;

import com.polarishb.pabal.common.cqrs.Query;

import java.util.UUID;

public record ReadMessageImageQuery(
        UUID tenantId,
        UUID chatRoomId,
        UUID imageId,
        UUID userId
) implements Query {}
