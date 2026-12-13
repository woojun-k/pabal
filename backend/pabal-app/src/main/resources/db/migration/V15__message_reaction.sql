-- 메시지에 남긴 이모지 반응. 한 사용자는 한 메시지에 같은 이모지를 한 번만 남긴다.
CREATE TABLE message_reaction (
    tenant_id    UUID        NOT NULL,
    chat_room_id UUID        NOT NULL,
    message_id   UUID        NOT NULL,
    user_id      UUID        NOT NULL,
    emoji        VARCHAR(32) NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL,

    CONSTRAINT pk_message_reaction
        PRIMARY KEY (message_id, user_id, emoji),

    CONSTRAINT fk_message_reaction_message
        FOREIGN KEY (tenant_id, chat_room_id, message_id)
            REFERENCES message (tenant_id, chat_room_id, id)
            ON DELETE RESTRICT
);
