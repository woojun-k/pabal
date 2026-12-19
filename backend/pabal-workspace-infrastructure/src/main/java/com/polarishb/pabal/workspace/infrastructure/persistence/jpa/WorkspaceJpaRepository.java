package com.polarishb.pabal.workspace.infrastructure.persistence.jpa;

import com.polarishb.pabal.workspace.domain.model.type.WorkspaceStatus;
import com.polarishb.pabal.workspace.infrastructure.persistence.jpa.entity.WorkspaceEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface WorkspaceJpaRepository extends JpaRepository<WorkspaceEntity, UUID> {
    Optional<WorkspaceEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    @Query(value = """
            SELECT id
              FROM workspace
             WHERE tenant_id = :tenantId
               AND id = :id
               AND status = 'ACTIVE'
               FOR NO KEY UPDATE
            """, nativeQuery = true)
    Optional<UUID> lockActive(@Param("tenantId") UUID tenantId, @Param("id") UUID id);
    boolean existsByTenantIdAndIdAndStatus(UUID tenantId, UUID id, WorkspaceStatus status);
}
