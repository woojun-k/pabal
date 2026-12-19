package com.polarishb.pabal.messenger.domain.policy;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 메시지 본문에서 사용자를 가리키는 {@code <@userId>} 표기. 이름은 바뀌거나 겹칠 수 있어 본문에 ID를 저장한다.
 */
public final class MentionToken {

    /** SQL에서도 같은 표기를 찾도록 PostgreSQL 정규식과 함께 쓸 수 있는 문법만 쓴다. */
    public static final String REGEX =
            "<@([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})>";
    /** 멘션이 있던 자리를 메우는 글자. 보이지 않는 제어 문자라 검색어와 겹치지 않는다. */
    public static final char MASK = '\u001f';

    private static final Pattern PATTERN = Pattern.compile(REGEX);
    private static final String UNKNOWN_USER_NAME = "알 수 없는 사용자";

    private MentionToken() {
    }

    public static String of(UUID userId) {
        return "<@" + userId + ">";
    }

    public static Set<UUID> findUserIds(String content) {
        return PATTERN.matcher(content).results()
                .map(match -> UUID.fromString(match.group(1)))
                .collect(Collectors.toSet());
    }

    /** 글자 위치를 바꾸지 않고 멘션 표기를 {@link #MASK}로 가린다. */
    public static String mask(String content) {
        return PATTERN.matcher(content).replaceAll(match -> String.valueOf(MASK).repeat(match.group().length()));
    }

    public static String replaceWithNames(String content, Map<UUID, String> namesByUserId) {
        return PATTERN.matcher(content).replaceAll(match -> Matcher.quoteReplacement(
                "@" + namesByUserId.getOrDefault(UUID.fromString(match.group(1)), UNKNOWN_USER_NAME)
        ));
    }
}
