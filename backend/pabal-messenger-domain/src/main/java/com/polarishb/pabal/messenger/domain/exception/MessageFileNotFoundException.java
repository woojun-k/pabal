package com.polarishb.pabal.messenger.domain.exception;

import com.polarishb.pabal.messenger.domain.exception.code.MessengerErrorCode;
import java.util.UUID;

public class MessageFileNotFoundException extends MessengerException {

    public MessageFileNotFoundException(UUID fileId) {
        super(
                MessengerErrorCode.MESSAGE_FILE_NOT_FOUND,
                MessengerErrorCode.MESSAGE_FILE_NOT_FOUND.getMessage(),
                payload(entry("fileId", fileId))
        );
    }
}
