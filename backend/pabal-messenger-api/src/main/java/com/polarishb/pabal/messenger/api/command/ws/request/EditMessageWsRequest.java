package com.polarishb.pabal.messenger.api.command.ws.request;

import com.polarishb.pabal.messenger.api.command.validation.MessageLength;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record EditMessageWsRequest(
        @NotNull UUID tenantId,
        @NotNull UUID chatRoomId,
        @NotNull UUID messageId,
        @NotBlank @MessageLength String newContent
) {}
