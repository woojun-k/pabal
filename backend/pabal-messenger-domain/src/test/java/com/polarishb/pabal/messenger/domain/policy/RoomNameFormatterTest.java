package com.polarishb.pabal.messenger.domain.policy;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RoomNameFormatterTest {

    @Test
    void formatMemberNames_joins_sorted_names() {
        assertThat(RoomNameFormatter.formatMemberNames(List.of("나래", "가온"))).isEqualTo("가온, 나래");
    }

    @Test
    void formatMemberNames_summarizes_members_after_the_third() {
        assertThat(RoomNameFormatter.formatMemberNames(List.of("마루", "라온", "다솜", "나래", "가온")))
                .isEqualTo("가온, 나래, 다솜 외 2명");
    }
}
