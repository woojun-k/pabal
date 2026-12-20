package com.polarishb.pabal.messenger.domain.exception;

import com.polarishb.pabal.messenger.domain.exception.code.MessengerErrorCode;
import java.util.UUID;

public class MessageImageNotFoundException extends MessengerException {

    public MessageImageNotFoundException(UUID imageId) {
        super(
                MessengerErrorCode.MESSAGE_IMAGE_NOT_FOUND,
                MessengerErrorCode.MESSAGE_IMAGE_NOT_FOUND.getMessage(),
                payload(entry("imageId", imageId))
        );
    }
}
