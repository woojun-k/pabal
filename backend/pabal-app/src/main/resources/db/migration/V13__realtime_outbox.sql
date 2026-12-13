-- 아직 전달하지 못한 realtime 메시지. 업무 변경과 같은 transaction에서 저장하고 전달에 성공하면 지운다.
CREATE TABLE realtime_outbox (
    id          BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    destination TEXT        NOT NULL,
    payload     TEXT        NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
