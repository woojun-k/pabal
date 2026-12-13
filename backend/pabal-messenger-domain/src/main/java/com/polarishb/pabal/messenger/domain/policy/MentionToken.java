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

    private static final Pattern PATTERN = Pattern.compile(
            "<@([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})>"
    );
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

    public static String replaceWithNames(String content, Map<UUID, String> namesByUserId) {
        return PATTERN.matcher(content).replaceAll(match -> Matcher.quoteReplacement(
                "@" + namesByUserId.getOrDefault(UUID.fromString(match.group(1)), UNKNOWN_USER_NAME)
        ));
    }
}
