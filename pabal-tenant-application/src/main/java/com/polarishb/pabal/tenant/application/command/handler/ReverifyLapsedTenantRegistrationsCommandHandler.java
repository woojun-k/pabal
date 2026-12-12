package com.polarishb.pabal.tenant.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.tenant.application.command.input.ReverifyLapsedTenantRegistrationsCommand;
import com.polarishb.pabal.tenant.application.port.out.persistence.TenantRegistrationRepository;
import com.polarishb.pabal.tenant.application.port.out.time.ClockPort;
import com.polarishb.pabal.tenant.contract.persistence.PersistedTenantRegistration;
import com.polarishb.pabal.tenant.domain.exception.TenantRegistrationNotPendingException;
import com.polarishb.pabal.tenant.domain.model.TenantRegistration;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 조회와 잠금 사이에 다른 트랜잭션이 상태나 활성화 기한을 바꿀 수 있다. 그런 행은 도메인이 예외로 거부하므로
 * 건너뛰고 나머지 sweep을 계속한다.
 */
@Component
@RequiredArgsConstructor
public class ReverifyLapsedTenantRegistrationsCommandHandler
        implements CommandHandler<ReverifyLapsedTenantRegistrationsCommand, Integer> {

    private static final int FETCH_LIMIT = 100;

    private final TenantRegistrationRepository tenantRegistrationRepository;
    private final ClockPort clockPort;

    @Override
    @Transactional
    public Integer handle(ReverifyLapsedTenantRegistrationsCommand command) {
        Instant now = clockPort.now();
        List<UUID> lapsedIds = tenantRegistrationRepository.findLapsedDomainVerifiedIds(now, FETCH_LIMIT);

        int transitionedCount = 0;
        for (UUID registrationId : lapsedIds) {
            if (reverifyOne(registrationId, now)) {
                transitionedCount++;
            }
        }
        return transitionedCount;
    }

    private boolean reverifyOne(UUID registrationId, Instant now) {
        try {
            PersistedTenantRegistration persisted = tenantRegistrationRepository.findByIdForUpdate(registrationId)
                    .orElse(null);
            if (persisted == null) {
                return false;
            }
            TenantRegistration lapsed = persisted.registration().requireReverification(now);
            tenantRegistrationRepository.update(persisted.withRegistration(lapsed));
            return true;
        } catch (TenantRegistrationNotPendingException | IllegalStateException e) {
            return false;
        }
    }
}
