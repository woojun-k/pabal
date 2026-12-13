-- 삭제 예정 시각이 지난 채널을 찾는 주기 작업이 chat_room 전체를 읽지 않게 한다.
CREATE INDEX idx_chat_room_deletion_queue
    ON chat_room (scheduled_deletion_at)
    WHERE status = 'PENDING_DELETION';
