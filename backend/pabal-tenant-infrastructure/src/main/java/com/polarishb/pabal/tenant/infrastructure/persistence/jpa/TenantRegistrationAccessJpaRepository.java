package com.polarishb.pabal.tenant.infrastructure.persistence.jpa;

import com.polarishb.pabal.tenant.infrastructure.persistence.jpa.entity.TenantRegistrationAccessEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface TenantRegistrationAccessJpaRepository extends JpaRepository<TenantRegistrationAccessEntity, UUID> {
}
