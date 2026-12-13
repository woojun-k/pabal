package com.polarishb.pabal.tenant.application.command.output;

import java.util.Objects;

/**
 * @param managementToken 원문 관리 토큰. 이 결과에서만 노출되고 이후에는 다시 조회할 수 없다.
 */
public record OpenTenantRegistrationResult(
        TenantRegistrationResult registration,
        String managementToken
) {
    public OpenTenantRegistrationResult {
        Objects.requireNonNull(registration, "registration must not be null");
        Objects.requireNonNull(managementToken, "managementToken must not be null");
    }
}
