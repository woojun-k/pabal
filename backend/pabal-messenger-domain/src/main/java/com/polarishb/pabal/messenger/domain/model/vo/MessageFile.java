package com.polarishb.pabal.messenger.domain.model.vo;

import com.polarishb.pabal.common.exception.InvalidInputException;

import java.util.regex.Pattern;

/** 메시지에 첨부할 파일의 정보. 형식은 가리지 않으므로 받은 쪽에서는 열지 않고 내려받게만 한다. */
public record MessageFile(String name, String contentType, long size) {

    private static final long MAX_BYTES = 25L * 1024 * 1024;
    private static final int MAX_NAME_LENGTH = 255;
    private static final int MAX_CONTENT_TYPE_LENGTH = 100;
    private static final String DEFAULT_NAME = "file";
    private static final String DEFAULT_CONTENT_TYPE = "application/octet-stream";
    private static final Pattern CONTENT_TYPE = Pattern.compile("[\\w.+-]+/[\\w.+-]+");

    public MessageFile {
        if (size > MAX_BYTES) {
            throw new InvalidInputException("파일은 한 개에 25MB 이하여야 합니다");
        }
    }

    /** 보낸 쪽이 알려 준 이름에서 경로와 제어 문자를 뺀다. 알 수 없는 형식은 일반 파일로 다룬다. */
    public static MessageFile of(String originalName, String contentType, long size) {
        return new MessageFile(toSafeName(originalName), toSafeContentType(contentType), size);
    }

    private static String toSafeName(String originalName) {
        if (originalName == null) {
            return DEFAULT_NAME;
        }
        String name = originalName
                .substring(Math.max(originalName.lastIndexOf('/'), originalName.lastIndexOf('\\')) + 1)
                .replaceAll("\\p{Cntrl}", "")
                .strip();
        if (name.isEmpty()) {
            return DEFAULT_NAME;
        }
        if (name.length() <= MAX_NAME_LENGTH) {
            return name;
        }
        int dot = name.lastIndexOf('.');
        String extension = dot > 0 && name.length() - dot <= 20 ? name.substring(dot) : "";
        int end = MAX_NAME_LENGTH - extension.length();
        return name.substring(0, Character.isHighSurrogate(name.charAt(end - 1)) ? end - 1 : end) + extension;
    }

    private static String toSafeContentType(String contentType) {
        return contentType != null
                && contentType.length() <= MAX_CONTENT_TYPE_LENGTH
                && CONTENT_TYPE.matcher(contentType).matches()
                ? contentType
                : DEFAULT_CONTENT_TYPE;
    }
}
