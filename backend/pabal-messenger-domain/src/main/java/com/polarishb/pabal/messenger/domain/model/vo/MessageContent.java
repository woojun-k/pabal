package com.polarishb.pabal.messenger.domain.model.vo;

import com.polarishb.pabal.common.exception.InvalidInputException;

public record MessageContent(String value) {

    public static final String DELETED_TOMBSTONE_VALUE = "[deleted]";

    private static final int MAX_LENGTH = 5000;

    /** 이미지 자리표시자를 포함한 길이. 이미지 개수를 따로 제한하지 않으므로 넉넉하게 둔다. */
    private static final int MAX_STORED_LENGTH = 50_000;

    public MessageContent {
        if (value == null || (value.isBlank() && !value.isEmpty())) {
            throw new InvalidInputException("메시지 내용은 필수입니다");
        }
        if (!isWithinLimit(value)) {
            throw new InvalidInputException(
                    String.format("메시지 내용은 %d자 이하여야 합니다", MAX_LENGTH)
            );
        }
    }

    public static boolean isWithinLimit(String value) {
        return value.length() <= MAX_STORED_LENGTH && ImageToken.remove(value).length() <= MAX_LENGTH;
    }

    /** 사용자가 쓴 본문. 파일을 첨부했으면 본문을 비울 수 있다. */
    public static MessageContent written(String value, boolean hasFiles) {
        if (hasFiles && (value == null || value.isBlank())) {
            return new MessageContent("");
        }
        if (value == null || value.isBlank()) {
            throw new InvalidInputException("메시지 내용은 필수입니다");
        }
        return new MessageContent(value);
    }

    public static MessageContent deletedTombstone() {
        return new MessageContent(DELETED_TOMBSTONE_VALUE);
    }
}
