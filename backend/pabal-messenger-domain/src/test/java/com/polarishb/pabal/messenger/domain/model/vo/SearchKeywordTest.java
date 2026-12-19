package com.polarishb.pabal.messenger.domain.model.vo;

import com.polarishb.pabal.common.exception.InvalidInputException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SearchKeywordTest {

    @Test
    void surrounding_spaces_are_removed_before_checking_the_length() {
        assertThat(new SearchKeyword("  회의 자료 ").value()).isEqualTo("회의 자료");
        assertThat(new SearchKeyword(" " + "가".repeat(100) + " ").value()).hasSize(100);
        assertThatThrownBy(() -> new SearchKeyword("가".repeat(101))).isInstanceOf(InvalidInputException.class);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " \n", "a\0b"})
    void unusable_keyword_is_rejected(String value) {
        assertThatThrownBy(() -> new SearchKeyword(value)).isInstanceOf(InvalidInputException.class);
    }
}
