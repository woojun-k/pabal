package com.polarishb.pabal.messenger.domain.model.vo;

import com.polarishb.pabal.common.exception.InvalidInputException;

public record ReactionEmoji(String value) {

    private static final int MAX_LENGTH = 32;
    private static final int KEYCAP = 0x20E3;

    public ReactionEmoji {
        if (value == null || value.length() > MAX_LENGTH || !isSingleEmoji(value)) {
            throw new InvalidInputException("반응은 이모지 하나여야 합니다");
        }
    }

    private static boolean isSingleEmoji(String value) {
        // 정규식 X는 피부색이나 가족처럼 여러 문자가 합쳐진 이모지를 한 글자로 본다.
        return value.matches("\\X") && value.codePoints().anyMatch(ReactionEmoji::isPictograph);
    }

    /** 숫자와 {@code #}, {@code *}도 이모지 문자로 분류되므로 그림이 되는 문자가 있는지 확인한다. */
    private static boolean isPictograph(int codePoint) {
        return Character.isEmojiPresentation(codePoint)
                || Character.isExtendedPictographic(codePoint)
                || codePoint == KEYCAP;
    }
}
