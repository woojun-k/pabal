package com.polarishb.pabal.tenant.infrastructure.persistence.jpa.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tenant_registration_access")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TenantRegistrationAccessEntity implements Persistable<UUID> {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID registrationId;

    @Column(nullable = false, updatable = false, length = 64)
    private String managementTokenHash;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    // registrationId를 직접 할당하므로 Spring Data가 merge(SELECT 후 INSERT) 대신 persist를 쓰도록 알려준다.
    @Transient
    private boolean newEntity;

    public static TenantRegistrationAccessEntity create(
            UUID registrationId,
            String managementTokenHash,
            Instant createdAt
    ) {
        TenantRegistrationAccessEntity entity = new TenantRegistrationAccessEntity();
        entity.registrationId = registrationId;
        entity.managementTokenHash = managementTokenHash;
        entity.createdAt = createdAt;
        entity.newEntity = true;
        return entity;
    }

    @Override
    public UUID getId() {
        return registrationId;
    }

    @Override
    public boolean isNew() {
        return newEntity;
    }

    @PostPersist
    @PostLoad
    void markNotNew() {
        this.newEntity = false;
    }
}
