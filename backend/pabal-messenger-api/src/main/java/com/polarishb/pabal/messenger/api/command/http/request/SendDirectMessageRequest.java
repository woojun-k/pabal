package com.polarishb.pabal.messenger.api.command.http.request;

import com.polarishb.pabal.messenger.api.command.validation.MessageLength;
import jakarta.validation.constraints.AssertTrue;
import java.util.List;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record SendDirectMessageRequest(
    @NotNull UUID participantId,
    @NotNull UUID clientMessageId,
    @MessageLength String content,
    List<@NotNull UUID> fileIds
) {

    public SendDirectMessageRequest {
        content = content == null ? "" : content;
        fileIds = fileIds == null ? List.of() : fileIds;
    }

    @AssertTrue(message = "본문이나 첨부파일이 있어야 합니다")
    public boolean isContentOrFilePresent() {
        return !content.isBlank() || !fileIds.isEmpty();
    }
}
