package com.polarishb.pabal.messenger.domain.policy;

import com.polarishb.pabal.messenger.domain.model.vo.SearchKeyword;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class MessageExcerptTest {

    private static final SearchKeyword KEYWORD = new SearchKeyword("회의");

    @Test
    void around_keeps_short_content() {
        assertThat(MessageExcerpt.around("내일 회의를 합니다", KEYWORD)).isEqualTo("내일 회의를 합니다");
    }

    @Test
    void around_shows_the_keyword_in_the_middle_of_long_content() {
        String excerpt = MessageExcerpt.around("가".repeat(1000) + "회의" + "나".repeat(1000), KEYWORD);

        assertThat(excerpt).startsWith("…가").contains("가회의나").endsWith("나…").hasSize(162);
    }

    @Test
    void around_ignores_case_like_the_search_does() {
        String excerpt = MessageExcerpt.around("가".repeat(1000) + "Release", new SearchKeyword("rELEASE"));

        assertThat(excerpt).startsWith("…가").endsWith("가Release");
    }

    @Test
    void around_does_not_split_characters_or_mentions() {
        String mention = MentionToken.of(UUID.fromString("018f0000-0000-7000-8000-000000000001"));
        String content = "가".repeat(100) + mention + "나".repeat(10) + "회의" + "다".repeat(117) + mention + "라".repeat(100);

        assertThat(MessageExcerpt.around(content, KEYWORD))
                .isEqualTo("…" + mention + "나".repeat(10) + "회의" + "다".repeat(117) + mention + "…");
        assertThat(MessageExcerpt.around("가" + "😀".repeat(100) + "회의" + "😀".repeat(100), KEYWORD))
                .isEqualTo("…" + "😀".repeat(15) + "회의" + "😀".repeat(64) + "…");
    }

    @Test
    void around_does_not_point_at_characters_inside_a_mention() {
        String mention = MentionToken.of(UUID.fromString("018f0000-0000-7000-8000-000000000001"));

        assertThat(MessageExcerpt.around(mention + "가".repeat(500) + " 018f", new SearchKeyword("018f")))
                .endsWith(" 018f");
    }
}
