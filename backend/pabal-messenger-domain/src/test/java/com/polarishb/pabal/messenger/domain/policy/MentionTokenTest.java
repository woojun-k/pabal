package com.polarishb.pabal.messenger.domain.policy;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class MentionTokenTest {

    private static final UUID NARAE = UUID.fromString("018f0000-0000-7000-8000-000000000001");
    private static final UUID GAON = UUID.fromString("018f0000-0000-7000-8000-000000000002");

    @Test
    void findUserIds_reads_only_complete_tokens() {
        String content = "<@018f0000-0000-7000-8000-000000000001> a@b.com @나래 <@not-a-uuid> <@018f0000>";

        assertThat(MentionToken.findUserIds(content)).containsExactly(NARAE);
        assertThat(MentionToken.findUserIds(MentionToken.of(GAON))).containsExactly(GAON);
    }

    @Test
    void replaceWithNames_uses_current_names_and_marks_unknown_users() {
        String content = MentionToken.of(NARAE) + MentionToken.of(GAON) + " 확인";

        assertThat(MentionToken.replaceWithNames(content, Map.of(NARAE, "나래 $1")))
                .isEqualTo("@나래 $1@알 수 없는 사용자 확인");
    }
}
