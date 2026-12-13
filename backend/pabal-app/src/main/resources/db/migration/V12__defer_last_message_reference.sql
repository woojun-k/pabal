-- 순번 할당과 마지막 메시지 기록을 한 UPDATE로 합친다. 메시지는 그 뒤에 저장되므로 참조를 커밋할 때 검사한다.
ALTER TABLE chat_room
    ALTER CONSTRAINT fk_chat_room_last_message DEFERRABLE INITIALLY DEFERRED;
