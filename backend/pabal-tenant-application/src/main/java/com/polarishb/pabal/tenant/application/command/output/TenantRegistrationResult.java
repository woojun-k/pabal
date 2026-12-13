package com.polarishb.pabal.tenant.application.command.output;

import com.polarishb.pabal.tenant.domain.model.TenantRegistration;

import java.time.Instant;
import java.util.UUID;

public record TenantRegistrationResult(
        UUID registrationId,
        String tenantName,
        String domainName,
        String status,
        String verificationDnsName,
        String verificationTxtValue,
        Instant verificationExpiresAt,
        Instant activationExpiresAt,
        Instant createdAt
) {

    public static TenantRegistrationResult from(TenantRegistration registration) {
        return new TenantRegistrationResult(
                registration.getId(),
                registration.getTenantName().value(),
                registration.getDomainName().value(),
                registration.getStatus().name(),
                registration.verificationDnsName(),
                registration.verificationTxtValue(),
                registration.getVerificationExpiresAt(),
                registration.getActivationExpiresAt(),
                registration.getCreatedAt()
        );
    }
}
