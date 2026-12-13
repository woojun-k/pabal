package com.polarishb.pabal.tenant.domain.exception;

import com.polarishb.pabal.tenant.domain.exception.code.TenantErrorCode;

import java.util.UUID;

/**
 * 등록 관리 토큰이 없거나 일치하지 않을 때 발생한다.
 * 존재하지 않는 등록 ID에도 같은 예외를 사용해 등록 존재 여부를 노출하지 않는다.
 */
public class TenantRegistrationAccessDeniedException extends TenantException {

    public TenantRegistrationAccessDeniedException(UUID registrationId) {
        super(
                TenantErrorCode.TENANT_REGISTRATION_ACCESS_DENIED,
                TenantErrorCode.TENANT_REGISTRATION_ACCESS_DENIED.getMessage(),
                payload(entry("registrationId", registrationId))
        );
    }
}
