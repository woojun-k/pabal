package com.polarishb.pabal.messenger.contract.persistence.message;

public record MessageFileData(
        String name,
        String contentType,
        byte[] data
) {
}
