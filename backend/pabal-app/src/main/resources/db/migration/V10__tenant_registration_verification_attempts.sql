-- DNS 검증을 시도한 시각. 실패한 등록을 대기열 뒤로 보내 오래된 미검증 등록이 다른 등록을 막지 않게 한다.
ALTER TABLE tenant_registration
    ADD COLUMN last_verification_attempt_at timestamptz;

CREATE INDEX idx_tenant_registration_verification_queue
    ON tenant_registration (last_verification_attempt_at NULLS FIRST, created_at)
    WHERE status = 'PENDING_VERIFICATION';
