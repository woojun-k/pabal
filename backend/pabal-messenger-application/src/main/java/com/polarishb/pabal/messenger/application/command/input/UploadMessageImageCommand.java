package com.polarishb.pabal.messenger.application.command.input;

import com.polarishb.pabal.common.cqrs.Command;
import com.polarishb.pabal.messenger.domain.model.vo.MessageImage;

import java.util.UUID;

public record UploadMessageImageCommand(
    UUID tenantId,
    UUID uploaderId,
    MessageImage image
) implements Command {}
