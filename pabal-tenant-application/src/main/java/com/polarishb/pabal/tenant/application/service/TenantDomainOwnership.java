package com.polarishb.pabal.tenant.application.service;

import java.util.Set;

import com.polarishb.pabal.tenant.domain.exception.TenantDomainVerificationFailedException;
import com.polarishb.pabal.tenant.domain.model.TenantRegistration;

public final class TenantDomainOwnership {

    private TenantDomainOwnership() {
    }

    public static void requireVerificationRecord(TenantRegistration registration, Set<String> txtRecords) {
        if (txtRecords.stream().noneMatch(registration::matchesTxtValue)) {
            throw new TenantDomainVerificationFailedException(
                    registration.getDomainName(),
                    registration.verificationDnsName()
            );
        }
    }
}
