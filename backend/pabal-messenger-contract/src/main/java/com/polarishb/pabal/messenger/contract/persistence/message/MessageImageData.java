package com.polarishb.pabal.messenger.contract.persistence.message;

public record MessageImageData(
        String contentType,
        byte[] data
) {
}
