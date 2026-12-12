package com.polarishb.pabal.tenant.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.tenant.application.command.input.ActivateTenantRegistrationCommand;
import com.polarishb.pabal.tenant.application.command.output.ActivateTenantRegistrationResult;
import com.polarishb.pabal.tenant.application.port.out.persistence.TenantRegistrationRepository;
import com.polarishb.pabal.tenant.application.port.out.persistence.TenantRepository;
import com.polarishb.pabal.tenant.application.port.out.time.ClockPort;
import com.polarishb.pabal.tenant.contract.persistence.PersistedTenant;
import com.polarishb.pabal.tenant.contract.persistence.PersistedTenantRegistration;
import com.polarishb.pabal.tenant.contract.persistence.TenantPersistenceMapper;
import com.polarishb.pabal.tenant.domain.exception.TenantRegistrationNotFoundException;
import com.polarishb.pabal.tenant.domain.model.Tenant;
import com.polarishb.pabal.tenant.domain.model.TenantRegistration;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
@RequiredArgsConstructor
public class ActivateTenantRegistrationCommandHandler
        implements CommandHandler<ActivateTenantRegistrationCommand, ActivateTenantRegistrationResult> {

    private final TenantRegistrationRepository tenantRegistrationRepository;
    private final TenantRepository tenantRepository;
    private final ClockPort clockPort;

    @Override
    @Transactional
    public ActivateTenantRegistrationResult handle(ActivateTenantRegistrationCommand command) {
        PersistedTenantRegistration persistedRegistration = tenantRegistrationRepository.findByIdForUpdate(command.registrationId())
                .orElseThrow(() -> new TenantRegistrationNotFoundException(command.registrationId()));
        TenantRegistration registration = persistedRegistration.registration();

        Instant now = clockPort.now();
        // activate()는 tenantId가 있어야 호출할 수 있다. 실패할 활성화가 Tenant row를 만들지 않도록 먼저 검증한다.
        registration.validateActivationAllowed(now);

        Tenant tenant = Tenant.create(registration.getTenantName().value(), now);
        PersistedTenant savedTenant = tenantRepository.append(
                TenantPersistenceMapper.toDraft(tenant)
        );

        TenantRegistration activatedRegistration = registration.activate(savedTenant.state().id(), now);
        TenantRegistration savedRegistration = tenantRegistrationRepository.update(
                persistedRegistration.withRegistration(activatedRegistration)
        ).registration();

        return new ActivateTenantRegistrationResult(
                savedRegistration.getId(),
                savedRegistration.getTenantId(),
                savedRegistration.getTenantName().value(),
                savedRegistration.getDomainName().value(),
                savedRegistration.getStatus().name(),
                savedRegistration.getVerifiedAt(),
                savedRegistration.getActivatedAt()
        );
    }
}
