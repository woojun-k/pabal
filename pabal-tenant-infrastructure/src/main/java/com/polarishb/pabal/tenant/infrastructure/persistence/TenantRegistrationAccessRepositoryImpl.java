package com.polarishb.pabal.tenant.infrastructure.persistence;

import com.polarishb.pabal.tenant.application.port.out.persistence.TenantRegistrationAccessRepository;
import com.polarishb.pabal.tenant.infrastructure.persistence.jpa.TenantRegistrationAccessJpaRepository;
import com.polarishb.pabal.tenant.infrastructure.persistence.jpa.entity.TenantRegistrationAccessEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class TenantRegistrationAccessRepositoryImpl implements TenantRegistrationAccessRepository {

    private final TenantRegistrationAccessJpaRepository jpaRepository;

    @Override
    public void save(UUID registrationId, String managementTokenHash, Instant createdAt) {
        jpaRepository.save(TenantRegistrationAccessEntity.create(registrationId, managementTokenHash, createdAt));
    }

    @Override
    public Optional<String> findManagementTokenHash(UUID registrationId) {
        return jpaRepository.findById(registrationId)
                .map(TenantRegistrationAccessEntity::getManagementTokenHash);
    }
}
