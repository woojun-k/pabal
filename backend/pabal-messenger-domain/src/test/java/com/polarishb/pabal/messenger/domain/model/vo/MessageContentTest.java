package com.polarishb.pabal.messenger.domain.model.vo;

import java.util.UUID;
import com.polarishb.pabal.common.exception.InvalidInputException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MessageContentTest {

    @Test
    void constructor_accepts_single_character_and_maximum_length_content() {
        assertThatCode(() -> new MessageContent("a")).doesNotThrowAnyException();
        assertThatCode(() -> new MessageContent("a".repeat(5000))).doesNotThrowAnyException();
    }

    @Test
    void constructor_preserves_non_blank_content_as_given() {
        MessageContent content = new MessageContent("  hello  ");

        assertThat(content.value()).isEqualTo("  hello  ");
    }

    @Test
    void constructor_counts_surrounding_whitespace_toward_maximum_length() {
        assertThatCode(() -> new MessageContent(" " + "a".repeat(4999))).doesNotThrowAnyException();
        assertThatThrownBy(() -> new MessageContent(" " + "a".repeat(5000)))
                .isInstanceOf(InvalidInputException.class);
    }

    @Test
    void deletedTombstone_returns_non_blank_tombstone_content() {
        MessageContent content = MessageContent.deletedTombstone();

        assertThat(content.value()).isEqualTo(MessageContent.DELETED_TOMBSTONE_VALUE);
    }

    @Test
    void constructor_rejects_null_blank_and_too_long_content() {
        assertThatThrownBy(() -> new MessageContent(null))
                .isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> new MessageContent("   "))
                .isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> new MessageContent("a".repeat(5001)))
                .isInstanceOf(InvalidInputException.class);
    }

    @Test
    void written_content_can_be_blank_only_with_files() {
        assertThat(MessageContent.written(" ", true).value()).isEmpty();
        assertThat(MessageContent.written("hello", true).value()).isEqualTo("hello");
        assertThatThrownBy(() -> MessageContent.written("", false)).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> MessageContent.written(" ", false)).isInstanceOf(InvalidInputException.class);
    }

    @Test
    void images_do_not_count_toward_the_text_length() {
        String images = ImageToken.of(UUID.randomUUID(), 640, 480).repeat(200);

        assertThatCode(() -> new MessageContent("a".repeat(5000) + images)).doesNotThrowAnyException();
        assertThatThrownBy(() -> new MessageContent("a".repeat(5001) + images)).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> new MessageContent(images.repeat(5))).isInstanceOf(InvalidInputException.class);
    }
}
