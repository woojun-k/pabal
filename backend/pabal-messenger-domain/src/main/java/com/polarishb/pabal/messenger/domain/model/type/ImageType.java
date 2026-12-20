package com.polarishb.pabal.messenger.domain.model.type;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;

/** 메시지 본문에 넣을 수 있는 이미지 형식. 스크립트를 담을 수 있는 SVG는 받지 않는다. */
@Getter
@RequiredArgsConstructor
public enum ImageType {

    PNG("image/png") {
        @Override
        boolean matches(byte[] data) {
            return startsWith(data, 0, new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
        }
    },
    JPEG("image/jpeg") {
        @Override
        boolean matches(byte[] data) {
            return startsWith(data, 0, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
        }
    },
    GIF("image/gif") {
        @Override
        boolean matches(byte[] data) {
            return startsWith(data, 0, ascii("GIF87a")) || startsWith(data, 0, ascii("GIF89a"));
        }
    },
    WEBP("image/webp") {
        @Override
        boolean matches(byte[] data) {
            return startsWith(data, 0, ascii("RIFF")) && startsWith(data, 8, ascii("WEBP"));
        }
    };

    private final String contentType;

    abstract boolean matches(byte[] data);

    /** 보낸 쪽이 알려 준 형식은 믿지 않고 파일의 첫 부분으로 판별한다. */
    public static Optional<ImageType> detect(byte[] data) {
        return Arrays.stream(values()).filter(type -> type.matches(data)).findFirst();
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    private static boolean startsWith(byte[] data, int offset, byte[] prefix) {
        return data.length >= offset + prefix.length
                && Arrays.equals(data, offset, offset + prefix.length, prefix, 0, prefix.length);
    }
}
