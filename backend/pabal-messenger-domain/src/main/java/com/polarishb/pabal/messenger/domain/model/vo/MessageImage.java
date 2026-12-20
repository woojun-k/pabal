package com.polarishb.pabal.messenger.domain.model.vo;

import com.polarishb.pabal.common.exception.InvalidInputException;
import com.polarishb.pabal.messenger.domain.model.type.ImageType;

/** 메시지 본문에 넣을 이미지. */
public record MessageImage(ImageType type, byte[] data) {

    private static final int MAX_BYTES = 5 * 1024 * 1024;

    public MessageImage {
        if (data.length > MAX_BYTES) {
            throw new InvalidInputException("이미지는 한 장에 5MB 이하여야 합니다");
        }
    }

    public static MessageImage of(byte[] data) {
        ImageType type = ImageType.detect(data)
                .orElseThrow(() -> new InvalidInputException("PNG, JPEG, GIF, WebP 이미지만 넣을 수 있습니다"));
        return new MessageImage(type, data);
    }
}
