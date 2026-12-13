package com.polarishb.pabal.security.authentication;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;

import java.io.Serial;
import java.io.Serializable;
import java.security.Principal;
import java.util.UUID;

public record PabalPrincipal(
    UUID userId,
    UUID tenantId,
    String subject
) implements Principal, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    public static PabalPrincipal require(Principal authentication) {
        if (authentication instanceof Authentication token
                && token.getPrincipal() instanceof PabalPrincipal principal) {
            return principal;
        }
        throw new AccessDeniedException("Missing authenticated principal");
    }

    @Override
    public String getName() {
        return subject;
    }
}
