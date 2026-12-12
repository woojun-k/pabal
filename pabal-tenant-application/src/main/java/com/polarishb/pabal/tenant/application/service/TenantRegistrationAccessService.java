package com.polarishb.pabal.tenant.application.service;

import com.polarishb.pabal.tenant.application.port.out.persistence.TenantRegistrationAccessRepository;
import com.polarishb.pabal.tenant.application.port.out.time.ClockPort;
import com.polarishb.pabal.tenant.application.port.out.token.TenantVerificationTokenGeneratorPort;
import com.polarishb.pabal.tenant.domain.exception.TenantRegistrationAccessDeniedException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;

/**
 * 등록 관리 토큰 발급과 검증.
 *
 * <p>tenant 등록 API는 로그인 이전 단계라 JWT를 쓸 수 없다. 대신 등록 생성 시 한 번만 내려주는
 * 비밀 토큰을 조회/갱신/활성화/재검증의 접근 조건으로 삼는다. 등록 ID는 URL과 로그에 노출되므로
 * 자격으로 쓰지 않는다. 저장소에는 SHA-256 해시만 남긴다(토큰은 256bit 난수라 salt가 필요 없다).
 */
@Service
@RequiredArgsConstructor
public class TenantRegistrationAccessService {

    private final TenantRegistrationAccessRepository accessRepository;
    private final TenantVerificationTokenGeneratorPort tokenGeneratorPort;
    private final ClockPort clockPort;

    /**
     * 등록 생성과 같은 트랜잭션에서 호출해야 한다. 토큰 없는 등록이 남으면 누구도 관리할 수 없다.
     *
     * @return 원문 관리 토큰. 호출자는 이 값을 응답으로 한 번만 전달하고 저장하지 않는다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public String issue(UUID registrationId) {
        Objects.requireNonNull(registrationId, "registrationId must not be null");
        String managementToken = tokenGeneratorPort.generate();
        accessRepository.save(registrationId, hash(managementToken), clockPort.now());
        return managementToken;
    }

    @Transactional(readOnly = true)
    public void requireAccess(UUID registrationId, String managementToken) {
        Objects.requireNonNull(registrationId, "registrationId must not be null");
        if (managementToken == null || managementToken.isBlank()) {
            throw new TenantRegistrationAccessDeniedException(registrationId);
        }
        byte[] presented = hash(managementToken.strip()).getBytes(StandardCharsets.US_ASCII);
        boolean granted = accessRepository.findManagementTokenHash(registrationId)
                .map(stored -> MessageDigest.isEqual(stored.getBytes(StandardCharsets.US_ASCII), presented))
                .orElse(false);
        if (!granted) {
            throw new TenantRegistrationAccessDeniedException(registrationId);
        }
    }

    private String hash(String managementToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(managementToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }
}
