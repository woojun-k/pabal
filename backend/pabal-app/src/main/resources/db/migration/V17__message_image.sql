-- 메시지에 첨부한 이미지. 본문은 검색, 미리보기, 실시간 event에 그대로 쓰이므로 이미지는 따로 둔다.
CREATE TABLE message_image (
    id           UUID        NOT NULL,
    tenant_id    UUID        NOT NULL,
    chat_room_id UUID        NOT NULL,
    message_id   UUID        NOT NULL,
    position     SMALLINT    NOT NULL,
    content_type VARCHAR(30) NOT NULL,
    width        INTEGER     NOT NULL,
    height       INTEGER     NOT NULL,
    data         BYTEA       NOT NULL,

    CONSTRAINT pk_message_image
        PRIMARY KEY (id),

    CONSTRAINT uq_message_image_position
        UNIQUE (message_id, position),

    CONSTRAINT fk_message_image_message
        FOREIGN KEY (tenant_id, chat_room_id, message_id)
            REFERENCES message (tenant_id, chat_room_id, id)
            ON DELETE RESTRICT
);

-- 이미 압축된 형식이라 다시 압축해도 줄지 않는다.
ALTER TABLE message_image ALTER COLUMN data SET STORAGE EXTERNAL;

-- 이미지만 보낸 메시지는 본문이 비어 있다. 본문과 이미지가 모두 없는 메시지는 application이 막는다.
ALTER TABLE message
    DROP CONSTRAINT chk_message_content_length,
    ADD CONSTRAINT chk_message_content_length CHECK (char_length(content) <= 5000);
