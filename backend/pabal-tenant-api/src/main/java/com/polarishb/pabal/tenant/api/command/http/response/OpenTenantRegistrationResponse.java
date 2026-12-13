package com.polarishb.pabal.tenant.api.command.http.response;

import java.time.Instant;
import java.util.UUID;

/**
 * @param managementToken 이 응답에서만 내려가는 관리 토큰. 이후 조회/갱신/활성화/재검증 요청의
 *                        X-Registration-Token 헤더로 보내야 하며 다시 조회할 수 없다.
 */
public record OpenTenantRegistrationResponse(
        UUID registrationId,
        String tenantName,
        String domainName,
        String status,
        String verificationDnsName,
        String verificationTxtValue,
        Instant verificationExpiresAt,
        Instant activationExpiresAt,
        Instant createdAt,
        String managementToken
) {
}
