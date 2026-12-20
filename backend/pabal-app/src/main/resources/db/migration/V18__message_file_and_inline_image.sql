-- 이미지는 본문의 자리표시자로 가리키고, 첨부파일은 따로 둔다. 둘 다 메시지보다 먼저 올리므로 보내기 전에는 메시지가 없다.
CREATE TABLE message_file (
    id           UUID         NOT NULL,
    tenant_id    UUID         NOT NULL,
    uploader_id  UUID         NOT NULL,
    chat_room_id UUID,
    message_id   UUID,
    position     INTEGER,
    name         VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    size         BIGINT       NOT NULL,
    data         BYTEA        NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,

    CONSTRAINT pk_message_file
        PRIMARY KEY (id),

    CONSTRAINT uq_message_file_position
        UNIQUE (message_id, position),

    CONSTRAINT chk_message_file_sent_consistency
        CHECK (num_nulls(chat_room_id, message_id, position) IN (0, 3)),

    CONSTRAINT fk_message_file_message
        FOREIGN KEY (tenant_id, chat_room_id, message_id)
            REFERENCES message (tenant_id, chat_room_id, id)
            ON DELETE RESTRICT
);

ALTER TABLE message_file ALTER COLUMN data SET STORAGE EXTERNAL;

CREATE INDEX idx_message_file_unsent ON message_file (created_at) WHERE message_id IS NULL;

-- 지금까지 메시지에 붙여 보낸 이미지는 첨부파일로 옮긴다.
INSERT INTO message_file
    (id, tenant_id, uploader_id, chat_room_id, message_id, position, name, content_type, size, data, created_at)
SELECT image.id,
       image.tenant_id,
       message.sender_id,
       image.chat_room_id,
       image.message_id,
       image.position,
       'image-' || (image.position + 1) || '.' || split_part(image.content_type, '/', 2),
       image.content_type,
       octet_length(image.data),
       image.data,
       message.created_at
  FROM message_image image
  JOIN message ON message.id = image.message_id;

DELETE FROM message_image;

ALTER TABLE message_image
    DROP COLUMN position,
    DROP COLUMN width,
    DROP COLUMN height,
    ADD COLUMN uploader_id UUID NOT NULL,
    ADD COLUMN created_at TIMESTAMPTZ NOT NULL,
    ALTER COLUMN chat_room_id DROP NOT NULL,
    ALTER COLUMN message_id DROP NOT NULL,
    ADD CONSTRAINT chk_message_image_sent_consistency
        CHECK (num_nulls(chat_room_id, message_id) IN (0, 2));

CREATE INDEX idx_message_image_message ON message_image (message_id);
CREATE INDEX idx_message_image_unsent ON message_image (created_at) WHERE message_id IS NULL;

-- 글자 수는 application이 이미지 자리표시자를 빼고 센다. DB는 자리표시자를 포함한 전체 길이만 막는다.
ALTER TABLE message
    DROP CONSTRAINT chk_message_content_length,
    ADD CONSTRAINT chk_message_content_length CHECK (char_length(content) <= 50000);
