package com.polarishb.pabal.messenger.domain.model.vo;

import com.polarishb.pabal.common.exception.InvalidInputException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReactionEmojiTest {

    @ParameterizedTest
    @ValueSource(strings = {"👍", "❤️", "👍🏽", "👨‍👩‍👧", "🇰🇷", "1️⃣", "#️⃣", "🏴󠁧󠁢󠁥󠁮󠁧󠁿", "👩🏻‍❤️‍💋‍👨🏽"})
    void accepts_one_emoji(String value) {
        assertThat(new ReactionEmoji(value).value()).isEqualTo(value);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "1", "#", "a", "가", "👍👍", "👍 ", "ok👍", "<b>"})
    void rejects_anything_else(String value) {
        assertThatThrownBy(() -> new ReactionEmoji(value)).isInstanceOf(InvalidInputException.class);
    }
}
