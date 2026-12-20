package com.polarishb.pabal.messenger.api.command.http.request;

import com.polarishb.pabal.messenger.api.command.validation.MessageLength;
import jakarta.validation.constraints.NotBlank;

public record EditMessageRequest(
    @NotBlank @MessageLength String newContent
) {}