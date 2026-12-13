package com.polarishb.pabal.tenant.application.port.out.persistence;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * 등록 관리 토큰(해시) 저장소. 접근 자격은 TenantRegistration aggregate 상태가 아니므로 별도로 둔다.
 */
public interface TenantRegistrationAccessRepository {

    void save(UUID registrationId, String managementTokenHash, Instant createdAt);

    Optional<String> findManagementTokenHash(UUID registrationId);
}
