package com.polarishb.pabal.messenger.domain.model.vo;

import com.polarishb.pabal.messenger.domain.policy.MessageExcerpt;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ImageTokenTest {

    private static final UUID FIRST = UUID.fromString("018f0000-0000-7000-8000-000000000001");
    private static final UUID SECOND = UUID.fromString("018f0000-0000-7000-8000-000000000002");

    @Test
    void findImageIds_reads_each_image_once_in_order() {
        String content = "앞 " + ImageToken.of(SECOND, 640, 480) + ImageToken.of(FIRST, 1, 99999) + ImageToken.of(SECOND, 640, 480);

        assertThat(ImageToken.findImageIds(content)).containsExactly(SECOND, FIRST);
    }

    @Test
    void text_that_only_looks_like_an_image_stays_text() {
        String content = "<image:1:2x3> <image:" + FIRST + "> <image:" + FIRST + ":0x10>";

        assertThat(ImageToken.findImageIds(content)).isEmpty();
        assertThat(ImageToken.replaceWithLabel(content)).isEqualTo(content);
    }

    @Test
    void replaceWithLabel_and_remove_leave_the_surrounding_text() {
        String content = "앞" + ImageToken.of(FIRST, 10, 20) + "뒤";

        assertThat(ImageToken.replaceWithLabel(content)).isEqualTo("앞[사진]뒤");
        assertThat(ImageToken.remove(content)).isEqualTo("앞뒤");
    }

    @Test
    void excerpt_does_not_match_or_cut_an_image_token() {
        String token = ImageToken.of(FIRST, 640, 480);
        String content = "가".repeat(200) + token + "회의" + "나".repeat(300);

        assertThat(MessageExcerpt.around(content, new SearchKeyword("회의"))).contains(token + "회의");
        assertThat(MessageExcerpt.around(token + "가".repeat(500) + " image", new SearchKeyword("image")))
                .endsWith("image").doesNotContain(token);
    }
}
