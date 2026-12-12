package com.polarishb.pabal.tenant.api.query.http;

import com.polarishb.pabal.tenant.api.TenantRegistrationHeaders;
import com.polarishb.pabal.tenant.application.service.TenantRegistrationAccessService;
import org.springframework.web.bind.annotation.RequestHeader;
import com.polarishb.pabal.tenant.api.query.http.response.TenantRegistrationDetailResponse;
import com.polarishb.pabal.tenant.api.query.mapper.TenantRegistrationQueryMapper;
import com.polarishb.pabal.tenant.application.query.handler.GetTenantRegistrationQueryHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class TenantRegistrationQueryController {

    private final TenantRegistrationQueryMapper tenantRegistrationQueryMapper;
    private final GetTenantRegistrationQueryHandler getTenantRegistrationQueryHandler;
    private final TenantRegistrationAccessService tenantRegistrationAccessService;

    @GetMapping("/tenant-registrations/{registrationId}")
    public TenantRegistrationDetailResponse getTenantRegistration(
            @PathVariable UUID registrationId,
            @RequestHeader(name = TenantRegistrationHeaders.MANAGEMENT_TOKEN, required = false) String managementToken
    ) {
        tenantRegistrationAccessService.requireAccess(registrationId, managementToken);
        return tenantRegistrationQueryMapper.toTenantRegistrationDetailResponse(
                getTenantRegistrationQueryHandler.handle(
                        tenantRegistrationQueryMapper.toGetTenantRegistrationQuery(registrationId)
                )
        );
    }
}
