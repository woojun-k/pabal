package com.polarishb.pabal.messenger.contract.persistence.chatroom;

import com.polarishb.pabal.common.exception.InvalidInputException;
import com.polarishb.pabal.messenger.domain.model.type.RoomStatus;
import com.polarishb.pabal.messenger.domain.model.type.RoomType;
import com.polarishb.pabal.messenger.domain.model.vo.ChannelName;
import com.polarishb.pabal.messenger.domain.model.vo.OptionalName;
import com.polarishb.pabal.messenger.domain.model.vo.RoomName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChatRoomStateTest {

    @Test
    void snapshot_creates_channel_name_for_channel_rooms() {
        RoomName roomName = roomState(RoomType.CHANNEL, "General").snapshot().name();

        assertThat(roomName).isInstanceOf(ChannelName.class);
        assertThat(roomName.valueOrNull()).isEqualTo("general");
    }

    @Test
    void snapshot_creates_optional_name_for_group_and_direct_rooms() {
        RoomName groupName = roomState(RoomType.GROUP, "  team  ").snapshot().name();
        RoomName directName = roomState(RoomType.DIRECT, null).snapshot().name();

        assertThat(groupName).isInstanceOf(OptionalName.class);
        assertThat(groupName.valueOrNull()).isEqualTo("team");
        assertThat(directName).isInstanceOf(OptionalName.class);
        assertThat(directName.valueOrNull()).isNull();
    }

    @Test
    void snapshot_rejects_null_room_type() {
        ChatRoomState state = roomState(null, "team");

        assertThatThrownBy(state::snapshot)
                .isInstanceOf(InvalidInputException.class);
    }

    private static ChatRoomState roomState(RoomType type, String name) {
        Instant createdAt = Instant.parse("2026-04-02T00:00:00Z");
        return new ChatRoomState(
                UUID.randomUUID(),
                type,
                name,
                UUID.randomUUID(),
                UUID.randomUUID(),
                null,
                RoomStatus.ACTIVE,
                null,
                null,
                0L,
                null,
                createdAt,
                createdAt,
                null,
                0L
        );
    }
}
