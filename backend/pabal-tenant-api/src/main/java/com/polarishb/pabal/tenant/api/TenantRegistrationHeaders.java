package com.polarishb.pabal.tenant.api;

public final class TenantRegistrationHeaders {

    /** 등록 생성 응답의 managementToken을 그대로 담아 보내는 헤더. */
    public static final String MANAGEMENT_TOKEN = "X-Registration-Token";

    private TenantRegistrationHeaders() {
    }
}
