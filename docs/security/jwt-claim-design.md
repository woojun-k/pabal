---
tags:
  - pabal
  - security
  - jwt
---

# Pabal 보안과 JWT Claim 설계

> 상위 문서: [Pabal 상세 설계 허브](../design/design-hub.md)
> 관련 문서: [Pabal Authorization Governance와 RBAC Permission 모델](authorization-governance.md), [Pabal 인가 경계와 멀티테넌시 체크포인트](authorization-and-multitenancy.md), [Pabal STOMP 연동 가이드](../realtime/stomp-guide.md), [Websocket 설정](../realtime/websocket-configuration.md), [ADR-0016](../adr/0016-separate-external-idp-and-internal-jwt-issuer-modes.md)

## 개요

Layer: Security
Status: Implemented

Pabal은 JWT를 `PabalPrincipal(userId, tenantId, subject)`로 정규화한다. 이 principal이 HTTP command/query와 STOMP 인증/인가의 기준이며, role/permission authority는 application `PermissionPort` 구현에서 RBAC 판단의 입력으로만 사용한다. JWT converter는 authority normalization만 담당하고, role-permission matrix와 persisted user-role assignment는 [Authorization Governance 문서](authorization-governance.md)와 `rbac_*` 테이블을 기준으로 관리한다.

`PabalPrincipal`은 Spring Messaging 타입을 노출하지 않는다. STOMP user destination에 필요한 `DestinationUserNameProvider` 구현은 messenger infrastructure의 adapter 타입이 담당한다.

## 설정 속성

Code: `JwtSecurityProperties`

Prefix: `pabal.security.jwt`

| Property | 기본/현재 값 | 의미 |
| --- | --- | --- |
| `issuer-uri` | env 또는 local-dev | issuer 검증 |
| `audience` | `pabal-api` | audience 검증 |
| `user-id-claim` | `uid` | `PabalPrincipal.userId` source |
| `tenant-id-claim` | `tenant_id` | `PabalPrincipal.tenantId` source |
| `principal-claim` | `sub` | `PabalPrincipal.subject` source |
| `clock-skew` | `30s` | token validation skew |
| `access-token-min-ttl` | `60m` | 내부 issuer/local access token의 최소 TTL |
| `access-token-max-ttl` | `90m` | 내부 issuer/local access token의 최대 TTL |
| `refresh-token-ttl` | `7d` | 내부 issuer/local refresh token TTL |
| `internal-issuer.enabled` | `false` in prod, `true` in test | `local`이 아닌 모든 profile(`test`, `prod`)에서 Pabal-managed internal issuer와 refresh/revoke endpoint를 명시적으로 활성화. `false`이면 external IdP resource-server mode |
| `internal-issuer.signing-key-id` | `pabal-internal-hs256` | 현재 signing key의 JWS `kid`. 발급 token header에 들어가고 decoder는 `kid`로 verification key를 고른다 |
| `internal-issuer.signing-material` | env only | 현재 HS256 signing material. raw UTF-8 문자열 또는 `base64:` prefix가 붙은 base64 값. 32 bytes 이상이어야 하며 누락/부족/잘못된 base64/문서 예시 placeholder이면 startup 실패 |
| `internal-issuer.previous-verification-keys[n].key-id` / `.material` | 없음 | key rotation 중 이전 `kid`로 서명된 token을 계속 검증하기 위한 verification-only key. 서명에는 쓰지 않으며 같은 검증 규칙과 `kid` 중복 금지를 적용 |
| `refresh-token.reuse-grace-period` | `3s` | used refresh token replay 허용 시간 |
| `refresh-token.request-idempotency-ttl` | `30s` | `X-Request-ID` refresh 응답 Redis cache TTL |
| `local-secret` | env 또는 process 내 random | `local` profile 전용 HS256 token secret |

## principal mapping

Code:

- `PabalJwtAuthenticationConverter`
- `PabalPrincipal`
- `PabalJwtAuthenticationToken`

흐름:

```text
Jwt
→ PabalJwtAuthenticationConverter
→ PabalPrincipal(userId, tenantId, subject)
→ PabalJwtAuthenticationToken
```

필수 claim 중 하나라도 없으면 JWT conversion은 실패한다.

## authority mapping

Code:

- `PabalJwtAuthenticationConverter`
- `AuthorityNormalizer`

기본 Spring scope mapping에 더해 다음 claim을 authority로 병합한다.

| Claim | 입력 예 | Authority |
| --- | --- | --- |
| `scope`, `scp` | `messenger:channel:create` | `SCOPE_messenger:channel:create` |
| `permissions` | `["messenger:channel:create"]` | `messenger:channel:create` |
| `roles` | `["tenant_admin"]` | `ROLE_TENANT_ADMIN` |
| `roles` | `["tenant:{tenantId}:admin"]` | `ROLE_TENANT_{NORMALIZED_TENANT_ID}_ADMIN` |
| `roles` | `["workspace:{workspaceId}:owner"]` | `ROLE_WORKSPACE_{NORMALIZED_WORKSPACE_ID}_OWNER` |
| `realm_access.roles` | Keycloak realm role | `ROLE_*` |
| `resource_access.*.roles` | Keycloak client role | `ROLE_*` |

role은 대문자와 underscore로 정규화하고 `ROLE_` prefix가 없으면 추가한다. `:`와 `-`도 `_`로 바꿔 scoped role을 안정적으로 비교한다. permission 값은 bounded context application의 `FineGrainedPermission.value()`와 맞춰야 한다.

JWT claim 관리 원칙:

- JWT는 tenant/user identity와 authority input을 전달한다.
- JWT는 permission source of truth가 아니다. 운영 권한 변경 반영은 `RbacPermissionStore`의 DB/cache 조회 경로가 담당한다.
- JWT converter는 role-permission mapping을 알지 않는다.
- role은 coarse-grained RBAC 입력이고, use case에서는 fine-grained permission으로 판정한다.
- 가능하면 `tenant:{tenantId}:{permission}`, `workspace:{workspaceId}:{permission}`, `room:{chatRoomId}:{permission}` 같은 scoped authority를 사용한다.
- workspace owner/admin 같은 업무 role source는 JWT만 신뢰하지 않고 `WorkspaceContract`로도 조회한다.

## access token / refresh token lifecycle

Layer: Security / App

Status: Implemented for internal/local issuer path; external IdP refresh remains provider-owned

Pabal의 권장 운영 모델은 짧은 access token, opaque refresh token, DB/Redis-backed RBAC permission check 조합이다.

```text
Access Token
  - JWT
  - 발급 시 TTL을 60~90분 사이에서 무작위로 할당
  - tenant/user identity와 최소 authority input만 포함

Refresh Token
  - opaque random token
  - DB에는 SHA-256 hash만 저장
  - 기본 TTL 7일
  - refresh 시 rotate: 기존 token에 used_at/revoked_at/replaced_by_token_id 기록, 새 token 저장
  - used token replay가 3초 grace period 안이면 Redis cache의 기존 token pair 반환
  - X-Request-ID가 같으면 30초 TTL 동안 Redis cache에서 동일 응답 반환

Authorization Check
  - JWT identity 확인
  - RbacPermissionStore가 DB/Redis에서 current permission 조회
```

Code:

- `RefreshTokenService`
- `RefreshTokenStore`
- `JdbcRefreshTokenStore`
- `RedisRefreshTokenReplayCache`
- `RefreshTokenController`
- Flyway `V9__security_refresh_tokens.sql`

HTTP endpoint:

```text
POST /api/v1/auth/tokens/refresh
POST /api/v1/auth/tokens/revoke
```

이 endpoint는 `RefreshTokenIssuanceCondition`에 따라 `local` profile 또는 `pabal.security.jwt.internal-issuer.enabled=true`(`test`/`prod` 공통)에서만 노출된다. External IdP resource-server mode(`test`/`prod`에서 `internal-issuer.enabled=false`)에서는 Pabal이 refresh token을 발급/회전하지 않으므로 `RefreshTokenController`, `RefreshTokenService`, `JdbcRefreshTokenStore`, `RedisRefreshTokenReplayCache`를 등록하지 않고, `SecurityConfig`도 token endpoint를 `permitAll`하지 않는다. 따라서 이 mode의 token endpoint 요청은 access token 없이 `401`이 되며, `JwtEncoder` 없이 runtime `503`으로 실패하는 public 경로가 생기지 않는다. `RefreshTokenService`는 `JwtEncoder`를 직접 주입받으므로 issuance가 켜졌는데 encoder가 없으면 startup에서 실패한다.

Internal issuer mode에서 처음 token pair를 받는 login/credential 인증 endpoint는 아직 없다. `RefreshTokenService.issueTokenPair`는 security module 안의 발급 진입점이며, 사용자 인증 방식과 endpoint ownership은 별도 contract로 설계한다(ADR-0016 Follow-up).

`/api/v1/auth/tokens/refresh`는 refresh token 자체가 credential이므로 bearer access token 없이 접근 가능하다. 유효한 refresh token이면 새 access token과 새 refresh token을 반환하고, 기존 refresh token은 `used_at`과 함께 revoke한다. 서버는 성공 응답을 Redis에 짧게 저장한다. 같은 `X-Request-ID`와 refresh token hash 조합이 다시 들어오면 동일 응답을 반환하고, 이미 사용된 refresh token이 grace period 안에 다시 들어오면 `used_at` 기준으로 Redis replay cache의 기존 token pair를 반환한다. Replay cache는 DB commit 전에 기록되는 힌트이므로, 두 경로 모두 cached refresh token이 DB에 존재하고 아직 활성 상태일 때만 반환한다. 회전이 rollback됐으면 새로 회전하고, 반환할 token이 logout 등으로 revoke됐으면 재인증을 요구한다. DB `used_at` 기준 grace period는 탈취 replay가 정상 요청처럼 처리되는 시간을 줄이기 위해 3초로 짧게 유지하고, Redis `X-Request-ID` idempotency TTL은 네트워크 재시도 완충을 위해 30초로 둔다. grace period를 지난 재사용이 감지되면 replacement chain을 revoke해 탈취된 token family의 추가 사용을 차단한다. 재사용이 감지되면 refresh transaction을 먼저 rollback해 미리 발급한 replacement token row를 버리고 connection을 반납한 뒤, 별도 transaction에서 family revoke를 commit한다. 두 transaction을 중첩하지 않으므로 connection pool이 포화돼도 revoke가 추가 connection을 기다리지 않는다. Revoke가 실패하면 오류를 호출자에게 전파한다. 서버는 Pabal이 발급하는 Base64 URL opaque token 형식과 맞지 않는 refresh token을 DB 조회 전에 거부한다.

운영 profile에서는 refresh/revoke endpoint에 rate limiting을 적용해야 한다. 현재 repository 구현은 token format 검증과 DB hash 조회만 포함하고, request rate limiting은 gateway/filter 계층 후속 작업으로 남긴다.

권한 변경 반영 규칙:

- access token claim 변경은 token 만료 또는 refresh 이후 반영된다.
- persisted RBAC permission 변경은 `RbacPermissionStore` 조회 경로에서 반영된다.
- role/assignment 변경 use case는 `UserRefreshTokenRevoker.revokeUserTokens(tenantId, userId)`와 `RbacPermissionStore.evictPermissionValues(tenantId, userId)`를 호출해야 한다. `UserRefreshTokenRevoker`는 issuance mode와 무관하게 항상 등록된다. Internal issuer mode에서는 Pabal refresh token을 revoke하고 `true`를 반환한다. External IdP mode에서는 아무것도 하지 않고 `false`를 반환한다. 이 mode의 refresh token 무효화는 IdP 책임이다. 호출자는 조건부 bean인 `RefreshTokenService`를 직접 주입하지 않는다.

외부 IdP를 사용하는 운영 profile에서는 refresh token 발급/회전이 IdP 책임이다. 이 경우 Pabal은 resource server로 access token을 검증하고, application authorization은 동일하게 DB/Redis-backed RBAC check를 사용한다. Pabal-managed internal issuer를 운영에서 사용하려면 `internal-issuer.enabled=true`와 production signing material을 함께 설정해야 한다.

## HTTP security

Code: `SecurityConfig`

허용:

- `/actuator/health`
- websocket endpoint path와 하위 path
- `/api/v1/tenant-registrations/**`
- `/api/v1/auth/tokens/refresh`, `/api/v1/auth/tokens/revoke` only when refresh token issuance is enabled (`local` or `internal-issuer.enabled=true`)
- `/dev/**` only when `local` or `test` profile is active and refresh token issuance is enabled

그 외:

- authenticated
- stateless session
- OAuth2 resource server JWT
- basic/form/csrf disabled

## local/test token

Code:

- `LocalJwtConfig`
- `LocalDevTokenController`

`GET /dev/token?userId={uuid}&tenantId={uuid}`는 `local`/`test` profile이면서 refresh token issuance가 켜져 있을 때만 access token을 발급한다. `test` profile external IdP mode에서는 등록되지 않는다. 이 개발 편의 endpoint는 refresh token row를 DB에 저장하지 않으며, claim은 설정된 claim name에 맞춰 들어간다. `local`에서는 `LocalJwtConfig`의 key로, `test`에서는 `prod`와 같은 `InternalJwtIssuerConfig` key로 서명한다.

`LocalJwtConfig`는 `local` profile 전용이다. `local-secret` 값이 비어 있거나 기존 문서 예시 placeholder이면 process 내 random key를 생성해 `JwtEncoder`와 `JwtDecoder`가 공유한다. `scripts/run-local.sh`는 가능한 경우 `openssl rand -hex 32`로 같은 값을 환경 변수에 먼저 주입한다.

`test` profile은 `prod`와 같은 issuer 분기와 검증 규칙을 사용한다. `application-test.yaml`의 기본값은 `internal-issuer.enabled=true`와 test 전용 signing material이다. `PABAL_TEST_JWT_INTERNAL_ISSUER_ENABLED=false`로 external IdP mode를 검증할 수 있고, 이때 issuer discovery에 실패하면 `prod`와 똑같이 startup에서 실패한다. `scripts/run-test.sh`는 `PABAL_TEST_JWT_INTERNAL_ISSUER_SIGNING_MATERIAL`이 비어 있거나 placeholder이면 `openssl rand -hex 32` 값을 주입한다.

권한 테스트가 필요하면 query parameter를 추가한다.

```text
GET /dev/token?userId={uuid}&tenantId={uuid}&role=workspace_admin
GET /dev/token?userId={uuid}&tenantId={uuid}&scope=messenger:channel:create
GET /dev/token?userId={uuid}&tenantId={uuid}&permission=messenger:channel:create
```

`role`, `scope`, `permission`은 반복 parameter로 여러 개 전달할 수 있다. 응답에는 `accessToken`, `accessTokenExpiresAt`이 포함된다.

## current authentication provider

Code:

- `CurrentAuthenticationProvider`
- `SecurityContextCurrentAuthenticationProvider`

`SecurityContextHolder` 접근은 security module에 둔다. Messenger infrastructure는 이 provider를 통해 현재 `PabalPrincipal`과 authority set을 읽고, application에는 `PermissionPort` 결과만 전달한다.

## test/prod profile issuer/decoder

Code:

- `IssuerJwtDecoderConfig`
- `InternalJwtIssuerConfig`
- `InternalJwtIssuerProperties`
- `InternalJwtSigningKeys`
- `RefreshTokenIssuanceCondition`

`local`이 아닌 모든 profile(`test`, `prod`)은 같은 분기를 사용한다.

- `internal-issuer.enabled=false`(prod 기본값)는 external IdP resource-server mode다. issuer location으로 `JwtDecoder`를 만들고, issuer discovery에 실패하면 startup에서 실패한다.
- `internal-issuer.enabled=true`(test 기본값)이면 external issuer-location decoder 대신 signing material 기반 `JwtEncoder`와 matching `JwtDecoder`를 만든다. `IssuerJwtDecoderConfig`는 등록되지 않으므로 issuer discovery를 시도하지 않는다.
- 두 mode 모두 issuer, audience, required claims를 검증한다. Internal issuer decoder는 timestamp 검증에 `ClockPort`를 사용한다.
- Internal issuer signing material이 없거나, 32 bytes보다 짧거나, base64가 잘못됐거나, 문서 예시 placeholder이거나, `kid`가 중복되면 `InternalJwtSigningKeys` 생성 중 실패해 traffic serving 전에 멈춘다.
- Key rotation: encoder는 현재 `signing-key-id`/`signing-material` 하나로만 서명하고 header에 `kid`를 넣는다. Decoder는 현재 key와 `previous-verification-keys`를 `kid`로 고른다. 교체 절차는 (1) 새 key를 signing key로, 이전 key를 `previous-verification-keys`로 배포하고, (2) 최대 access token TTL(`access-token-max-ttl`)과 clock skew가 지난 뒤 이전 key를 제거하는 것이다. 목록에 없는 `kid`나 `kid`와 맞지 않는 key로 서명한 token은 거부된다.
- `local`의 process 내 random secret은 `LocalJwtConfig`에만 존재하며 `test`/`prod` issuer/decoder 경로에서는 사용하지 않는다.

## WebSocket principal adapter

Code:

- `StompAuthenticationToken`
- `RealtimePrincipal`

`PabalPrincipal`은 security module의 protocol-neutral principal이다. STOMP CONNECT 인증 후 messenger infrastructure가 `PabalJwtAuthenticationToken`을 `StompAuthenticationToken`으로 감싸고, 이 adapter가 `DestinationUserNameProvider`를 구현한다.

```text
RealtimePrincipal.destinationUserName(tenantId, userId)
= {tenantId}:{userId}
```

`StompChatRealtimeAdapter.publishSubscriptionRevocation`은 이 destination user name을 사용해 `/user/queue/chat.control`로 전송한다. 이 경계를 통해 `pabal-security`는 `spring-messaging`에 의존하지 않는다.

## 보안 설계 원칙

- 클라이언트가 제공한 userId/tenantId를 신뢰하지 않는다.
- HTTP command/query는 authentication principal에서 tenant/user를 꺼낸다.
- `pabal-security`는 HTTP/JWT principal 정규화를 담당하고, `pabal-authorization`은 cross-cutting RBAC permission lookup을 담당한다. STOMP 전용 user destination adapter는 어느 쪽도 소유하지 않는다.
- STOMP typing payload의 tenantId는 principal tenant와 일치해야 한다.
- room/topic subscribe는 tenant 일치와 active membership을 모두 확인한다.
- role은 coarse-grained RBAC 입력이고, use case에서는 fine-grained permission으로 판정한다.
