package com.polarishb.pabal.messenger.domain.policy;

import com.polarishb.pabal.messenger.domain.model.vo.ImageToken;
import com.polarishb.pabal.messenger.domain.model.vo.SearchKeyword;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 긴 본문에서 검색어가 있는 곳의 앞뒤만 남긴다. 멘션과 이미지 표기는 중간에서 자르지 않는다.
 */
public final class MessageExcerpt {

    private static final int MAX_LENGTH = 160;
    private static final int LEADING_LENGTH = 30;
    private static final String ELLIPSIS = "…";

    private MessageExcerpt() {
    }

    public static String around(String content, SearchKeyword keyword) {
        if (content.length() <= MAX_LENGTH) {
            return content;
        }

        String masked = ImageToken.mask(MentionToken.mask(content), MentionToken.MASK);
        Matcher match = Pattern.compile(
                keyword.value(),
                Pattern.LITERAL | Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
        ).matcher(masked);

        int start = match.find() ? Math.max(0, match.start() - LEADING_LENGTH) : 0;
        int end = Math.min(content.length(), start + MAX_LENGTH);
        while (splitsCharacterOrMention(masked, start)) {
            start--;
        }
        while (splitsCharacterOrMention(masked, end)) {
            end++;
        }

        return (start > 0 ? ELLIPSIS : "")
                + content.substring(start, end)
                + (end < content.length() ? ELLIPSIS : "");
    }

    private static boolean splitsCharacterOrMention(String masked, int index) {
        if (index == 0 || index == masked.length()) {
            return false;
        }
        char before = masked.charAt(index - 1);
        char after = masked.charAt(index);
        return Character.isSurrogatePair(before, after)
                || (before == MentionToken.MASK && after == MentionToken.MASK);
    }
}
