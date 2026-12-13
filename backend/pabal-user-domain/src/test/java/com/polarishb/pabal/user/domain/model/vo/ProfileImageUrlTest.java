package com.polarishb.pabal.user.domain.model.vo;

import com.polarishb.pabal.common.exception.InvalidInputException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProfileImageUrlTest {

    @Test
    void accepts_http_urls_and_treats_blank_as_absent() {
        assertThat(ProfileImageUrl.ofNullable(" https://cdn.example.com/a.png ").value())
                .isEqualTo("https://cdn.example.com/a.png");
        assertThat(ProfileImageUrl.ofNullable(null)).isNull();
        assertThat(ProfileImageUrl.ofNullable("  ")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"javascript:alert(1)", "data:image/png;base64,AAAA", "/a.png", "https://", "not a url"})
    void rejects_values_that_are_not_http_urls(String value) {
        assertThatThrownBy(() -> ProfileImageUrl.ofNullable(value)).isInstanceOf(InvalidInputException.class);
    }
}
