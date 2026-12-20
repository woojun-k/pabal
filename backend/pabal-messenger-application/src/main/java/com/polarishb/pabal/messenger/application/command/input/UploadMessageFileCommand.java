package com.polarishb.pabal.messenger.application.command.input;

import com.polarishb.pabal.common.cqrs.Command;
import com.polarishb.pabal.messenger.domain.model.vo.MessageFile;

import java.io.InputStream;
import java.util.UUID;

/** @param data 파일이 커서 한꺼번에 메모리에 올리지 않는다. 길이는 {@code file.size()}와 같아야 한다 */
public record UploadMessageFileCommand(
    UUID tenantId,
    UUID uploaderId,
    MessageFile file,
    InputStream data
) implements Command {}
