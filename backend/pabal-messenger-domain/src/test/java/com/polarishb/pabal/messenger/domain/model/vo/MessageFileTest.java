package com.polarishb.pabal.messenger.domain.model.vo;

import com.polarishb.pabal.common.exception.InvalidInputException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MessageFileTest {

    @Test
    void of_keeps_only_the_file_name() {
        assertThat(nameOf("회의록.pdf")).isEqualTo("회의록.pdf");
        assertThat(nameOf("C:\\Users\\me\\회의록.pdf")).isEqualTo("회의록.pdf");
        assertThat(nameOf("../../etc/passwd")).isEqualTo("passwd");
        assertThat(nameOf("a\r\nb.txt")).isEqualTo("ab.txt");
        assertThat(nameOf("폴더/")).isEqualTo("file");
        assertThat(nameOf(null)).isEqualTo("file");
    }

    @Test
    void of_shortens_long_names_without_losing_the_extension() {
        assertThat(nameOf("가".repeat(300) + ".pdf")).hasSize(255).endsWith("가.pdf");
    }

    @Test
    void of_treats_unknown_types_as_plain_files() {
        assertThat(MessageFile.of("a", "application/pdf", 1).contentType()).isEqualTo("application/pdf");
        assertThat(MessageFile.of("a", null, 1).contentType()).isEqualTo("application/octet-stream");
        assertThat(MessageFile.of("a", "text/html\r\nX: 1", 1).contentType()).isEqualTo("application/octet-stream");
    }

    @Test
    void of_rejects_files_over_twenty_five_megabytes() {
        long limit = 25L * 1024 * 1024;

        assertThat(MessageFile.of("a", null, limit).size()).isEqualTo(limit);
        assertThatThrownBy(() -> MessageFile.of("a", null, limit + 1)).isInstanceOf(InvalidInputException.class);
    }

    private static String nameOf(String originalName) {
        return MessageFile.of(originalName, null, 1).name();
    }
}
