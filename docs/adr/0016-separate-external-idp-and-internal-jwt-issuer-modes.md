# ADR-0016: External IdP와 Internal JWT Issuer 모드 분리

## Status

Accepted

## Context

Pabal은 Spring Security OAuth2 Resource Server로 외부 IdP가 발급한 JWT를 검증할 수 있어야 한다. 동시에 local/test와 일부 운영 배포에서는 Pabal이 access token과 opaque refresh token을 직접 발급하고 rotate하는 internal issuer가 필요하다.

또한 `test` profile이 `prod`와 다른 JWT 경로(local secret, issuer 검증 생략)를 사용하면, 운영에서만 나타나는 issuer 분기, signing material 검증, IdP discovery 실패를 테스트가 재현하지 못한다.

이 두 모드를 하나의 production 경로에 섞으면 운영 external IdP resource-server mode에서 `JwtEncoder`가 없는 상태로 `/api/v1/auth/tokens/refresh`가 노출될 수 있다. 그러면 Pabal이 실제로 발급할 수 없는 refresh endpoint가 runtime `503`으로 실패하고, local/test ephemeral JWT secret이 production issuer처럼 오해될 위험도 생긴다.

## Decision

`local`이 아닌 모든 profile(`test`, `prod`)은 `pabal.security.jwt.internal-issuer.enabled` 하나로 같은 분기를 사용한다.

- `false`(prod 기본값)는 external IdP resource-server mode다. `IssuerJwtDecoderConfig`가 issuer location 기반 `JwtDecoder`를 만들고 discovery에 실패하면 startup에서 실패한다. Pabal-managed `RefreshTokenController`, `RefreshTokenService`, refresh token store/replay cache, family revocation service는 등록하지 않는다. `SecurityConfig`도 token endpoint를 `permitAll`하지 않는다.
- `true`(test 기본값)는 internal issuer mode다. `InternalJwtIssuerConfig`가 signing material로 matching `JwtEncoder`와 `JwtDecoder`를 만들고, `RefreshTokenIssuanceCondition`이 refresh/revoke endpoint와 service를 등록한다. Signing material이 없거나, 32 bytes 미만이거나, 잘못된 base64이거나, 문서 예시 placeholder이거나, `kid`가 중복되면 startup/configuration 단계에서 실패한다.
- Internal issuer key rotation은 `kid`로 처리한다. 현재 `signing-key-id`/`signing-material`로만 서명하고, `previous-verification-keys`는 검증에만 쓴다.

`local` profile만 `LocalJwtConfig`의 개발용 signing key(비어 있으면 ephemeral)를 사용하고, switch 값과 무관하게 issuance를 켠다. `/dev/token`은 `local`/`test` profile이면서 issuance가 켜졌을 때만 등록한다. 이 경로는 external IdP mode나 internal issuer mode의 fallback이 아니다.

Mode와 무관하게 호출할 수 있는 `UserRefreshTokenRevoker`를 둔다. External IdP mode에서는 no-op(`false`)이다. 처음 token pair를 발급하는 login/credential 인증 endpoint는 이 결정의 범위에 넣지 않는다.

## Consequences

### Positive

- Production external IdP mode에서 Pabal-managed refresh issuance가 broken endpoint로 노출되지 않는다.
- Internal issuer mode에서 `RefreshTokenService.issueTokenPair`가 발급한 access token은 같은 `JwtDecoder`로 검증된다.
- `test`와 `prod`가 같은 분기와 fail-fast 규칙을 사용하므로, 잘못된 IdP나 signing key 설정을 테스트에서 그대로 재현할 수 있다.
- Signing key를 교체할 때 이전 `kid`로 발급된 access token이 만료될 때까지 계속 검증된다.
- Production signing material은 명시 설정으로만 사용되며 local/test ephemeral secret이 production path로 흘러가지 않는다.
- Refresh token hash persistence, rotation, replay/idempotency semantics는 internal issuer path에 유지된다.

### Negative

- Production에서 Pabal-managed refresh token을 쓰려면 별도 signing material 운영 절차가 필요하다.
- External IdP mode의 refresh token lifecycle은 Pabal API가 아니라 IdP integration 또는 client-side IdP flow로 별도 설계해야 한다.
- `internal-issuer.enabled` 값에 따라 auth token endpoint surface가 달라지므로 운영 배포 문서와 health checks가 이 차이를 알아야 한다.
- `test` profile도 유효한 signing material이 필요하다. `application-test.yaml`에는 test 전용 기본값을 두고, `scripts/run-test.sh`는 random 값을 주입한다.
- Internal issuer mode는 아직 첫 token 발급 경로(login)가 없어서 refresh/revoke만으로는 운영 사용이 완결되지 않는다.

### Follow-up

- [ ] Internal issuer mode의 첫 token pair 발급(login/credential 인증) contract와 endpoint ownership을 설계한다.
- [ ] External IdP refresh-token integration이 필요하면 별도 contract와 endpoint ownership을 설계한다.
- [ ] Internal issuer refresh/revoke endpoint에 운영 rate limiting을 gateway/filter 계층에서 적용한다.
- [x] Signing key rotation(`kid`, previous verification keys, `base64:` material)과 운영 교체 절차를 문서화한다. Secret manager는 env var 주입으로 연동한다.

## Alternatives Considered

| Option | 장점 | 단점 | 결론 |
| --- | --- | --- | --- |
| 항상 refresh endpoint를 노출하고 `JwtEncoder` 없으면 runtime error 반환 | endpoint shape가 고정된다 | 운영 external IdP mode에서 broken public endpoint가 생긴다 | 거부 |
| External IdP mode에서도 Pabal이 refresh token을 직접 발급 | session lifecycle을 한 곳에서 볼 수 있다 | 외부 IdP token lifecycle과 source of truth가 충돌한다 | 거부 |
| Local/test secret을 production fallback signing key로 사용 | 설정이 단순하다 | production signing material invariant를 깨고 ephemeral secret 의존을 만든다 | 거부 |
| `test` profile은 local secret 경로 유지 | test 설정이 단순하다 | prod의 issuer 분기와 fail-fast 검증을 테스트가 재현하지 못한다 | 거부 |
| Explicit internal issuer switch와 production signing material 요구 | 모드가 명확하고 fail-fast 가능하다 | 운영 설정이 하나 늘어난다 | 채택 |
