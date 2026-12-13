package com.polarishb.pabal.tenant.infrastructure.persistence.jpa;

import com.polarishb.pabal.tenant.domain.model.type.TenantRegistrationStatus;
import com.polarishb.pabal.tenant.infrastructure.persistence.jpa.entity.TenantRegistrationEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TenantRegistrationJpaRepository extends JpaRepository<TenantRegistrationEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from TenantRegistrationEntity r where r.id = :id")
    Optional<TenantRegistrationEntity> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByDomainNameAndStatusIn(String domainName, Collection<TenantRegistrationStatus> statuses);

    @Query(value = """
            UPDATE tenant_registration
               SET last_verification_attempt_at = :now
             WHERE id IN (
                   SELECT id
                     FROM tenant_registration
                    WHERE status = 'PENDING_VERIFICATION'
                      AND verification_expires_at > :now
                    ORDER BY last_verification_attempt_at ASC NULLS FIRST, created_at ASC
                    LIMIT :limit
                      FOR UPDATE SKIP LOCKED
             )
            RETURNING id
            """, nativeQuery = true)
    List<UUID> claimPendingVerifications(@Param("now") Instant now, @Param("limit") int limit);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE TenantRegistrationEntity r
               SET r.status = :expiredStatus,
                   r.updatedAt = :now
             WHERE r.status = :pendingStatus
               AND r.verificationExpiresAt <= :now
            """)
    int expirePendingRegistrations(
            @Param("pendingStatus") TenantRegistrationStatus pendingStatus,
            @Param("expiredStatus") TenantRegistrationStatus expiredStatus,
            @Param("now") Instant now
    );

    @Query("""
            SELECT r.id
              FROM TenantRegistrationEntity r
             WHERE r.status = :domainVerifiedStatus
               AND r.activationExpiresAt <= :now
             ORDER BY r.createdAt ASC
            """)
    List<UUID> findLapsedDomainVerifiedIds(
            @Param("domainVerifiedStatus") TenantRegistrationStatus domainVerifiedStatus,
            @Param("now") Instant now,
            Pageable pageable
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE TenantRegistrationEntity r
               SET r.status = :expiredStatus,
                   r.updatedAt = :now
             WHERE r.status = :reverificationRequiredStatus
               AND r.activationExpiresAt <= :graceCutoff
            """)
    int expireLapsedReverificationRegistrations(
            @Param("reverificationRequiredStatus") TenantRegistrationStatus reverificationRequiredStatus,
            @Param("expiredStatus") TenantRegistrationStatus expiredStatus,
            @Param("now") Instant now,
            @Param("graceCutoff") Instant graceCutoff
    );
}
