package com.polarishb.pabal.tenant.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.tenant.application.command.input.RequestTenantRegistrationCommand;
import com.polarishb.pabal.tenant.application.command.output.OpenTenantRegistrationResult;
import com.polarishb.pabal.tenant.application.command.output.TenantRegistrationResult;
import com.polarishb.pabal.tenant.application.service.TenantRegistrationAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 외부(API)에서 등록을 여는 진입점. 등록 생성과 관리 토큰 발급을 한 트랜잭션으로 묶는다.
 *
 * <p>{@link RequestTenantRegistrationCommandHandler}는 등록 aggregate만 만든다. 그것만 호출하면
 * 관리 토큰이 없는 등록이 남아 조회/갱신/활성화를 아무도 할 수 없으므로, API는 반드시 이 handler를 쓴다.
 */
@Component
@RequiredArgsConstructor
public class OpenTenantRegistrationCommandHandler
        implements CommandHandler<RequestTenantRegistrationCommand, OpenTenantRegistrationResult> {

    private final RequestTenantRegistrationCommandHandler requestTenantRegistrationCommandHandler;
    private final TenantRegistrationAccessService tenantRegistrationAccessService;

    @Override
    @Transactional
    public OpenTenantRegistrationResult handle(RequestTenantRegistrationCommand command) {
        TenantRegistrationResult registration = requestTenantRegistrationCommandHandler.handle(command);
        String managementToken = tenantRegistrationAccessService.issue(registration.registrationId());
        return new OpenTenantRegistrationResult(registration, managementToken);
    }
}
