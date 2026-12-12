package com.polarishb.pabal.tenant.application.service;

import com.polarishb.pabal.tenant.application.port.out.dns.DnsTxtLookupPort;
import com.polarishb.pabal.tenant.domain.exception.TenantDomainVerificationFailedException;
import com.polarishb.pabal.tenant.domain.model.TenantRegistration;

public final class TenantDomainOwnership {

    private TenantDomainOwnership() {
    }

    public static void requireVerificationRecord(TenantRegistration registration, DnsTxtLookupPort dnsTxtLookupPort) {
        boolean verified = dnsTxtLookupPort.lookupTxtRecords(registration.verificationDnsName())
                .stream()
                .anyMatch(registration::matchesTxtValue);
        if (!verified) {
            throw new TenantDomainVerificationFailedException(
                    registration.getDomainName(),
                    registration.verificationDnsName()
            );
        }
    }
}
