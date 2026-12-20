package com.polarishb.pabal.messenger.domain.model.vo;

import com.polarishb.pabal.common.exception.InvalidInputException;
import com.polarishb.pabal.messenger.domain.model.type.ImageType;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MessageImageTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    @Test
    void of_detects_the_type_from_the_file_itself() {
        assertThat(typeOf(PNG)).isEqualTo(ImageType.PNG);
        assertThat(typeOf(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0})).isEqualTo(ImageType.JPEG);
        assertThat(typeOf(ascii("GIF89a..."))).isEqualTo(ImageType.GIF);
        assertThat(typeOf(ascii("RIFF....WEBPVP8 "))).isEqualTo(ImageType.WEBP);
    }

    @Test
    void of_rejects_files_that_are_not_supported_images() {
        assertThatThrownBy(() -> typeOf(ascii("<svg xmlns='http://www.w3.org/2000/svg'/>")))
                .isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> typeOf(ascii("RIFF....WAVE"))).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> typeOf(new byte[0])).isInstanceOf(InvalidInputException.class);
    }

    @Test
    void of_rejects_files_over_five_megabytes() {
        int limit = 5 * 1024 * 1024;

        assertThat(MessageImage.of(Arrays.copyOf(PNG, limit)).data()).hasSize(limit);
        assertThatThrownBy(() -> MessageImage.of(Arrays.copyOf(PNG, limit + 1)))
                .isInstanceOf(InvalidInputException.class);
    }

    private static ImageType typeOf(byte[] data) {
        return MessageImage.of(data).type();
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }
}
