package com.polarishb.pabal.tenant.application.port.out.persistence;

import com.polarishb.pabal.tenant.contract.persistence.PersistedTenantRegistration;
import com.polarishb.pabal.tenant.contract.persistence.TenantRegistrationState;
import com.polarishb.pabal.tenant.domain.model.vo.TenantDomainName;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TenantRegistrationRepository {
    PersistedTenantRegistration append(PersistedTenantRegistration registration);
    PersistedTenantRegistration update(PersistedTenantRegistration registration);
    Optional<PersistedTenantRegistration> findById(UUID registrationId);
    Optional<TenantRegistrationState> findStateById(UUID registrationId);
    Optional<PersistedTenantRegistration> findByIdForUpdate(UUID registrationId);
    boolean existsOpenByDomainName(TenantDomainName domainName);
    /**
     * DNS 검증을 기다리는 등록을 가장 오래 시도하지 않은 순서로 선점하고 시도 시각을 기록한다.
     * 동시에 실행된 다른 인스턴스가 선점 중인 등록은 건너뛴다.
     */
    List<UUID> claimPendingVerifications(Instant now, int limit);
    int expirePendingRegistrations(Instant now);
    List<UUID> findLapsedDomainVerifiedIds(Instant now, int limit);

    /**
     * Bulk-expires REVERIFICATION_REQUIRED rows whose
     * {@code activationExpiresAt + graceMs <= now}. DOMAIN_VERIFIED rows are
     * never touched by this method - they must lapse through
     * {@link #findLapsedDomainVerifiedIds(Instant, int)} first.
     *
     * @return the number of rows transitioned to EXPIRED
     */
    int expireLapsedReverificationRegistrations(Instant now, long graceMs);
}
