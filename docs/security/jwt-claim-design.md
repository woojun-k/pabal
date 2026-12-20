# 인증과 JWT

HTTP와 STOMP는 같은 JWT로 인증한다. 인증 결과는 항상 `PabalPrincipal(userId, tenantId, subject)`이다. 권한 판정은 [권한 모델](authorization-governance.md)에서 설명한다.

## Claim

| Claim | 쓰임 | 설정 |
| --- | --- | --- |
| `uid` | `PabalPrincipal.userId` | `user-id-claim` |
| `tenant_id` | `PabalPrincipal.tenantId` | `tenant-id-claim` |
| `sub` | `PabalPrincipal.subject` | `principal-claim` |
| `aud` | `audience`(기본 `pabal-api`)와 비교 | `audience` |
| `iss` | `issuer-uri`와 비교. `local`에서는 비교하지 않는다 | `issuer-uri` |

설정 이름은 `pabal.security.jwt` 아래에 있다. 위 claim 이름은 기본값이며 설정으로 바꿀 수 있다. `test` profile은 [다른 이름](../architecture/local-runtime.md#profile별-차이)을 쓴다. 필수 claim이 없거나 사용자와 tenant ID가 UUID가 아니면 인증에 실패한다.

Internal issuer가 허용하는 시계 오차는 `clock-skew`로 정한다. 기본값은 `prod`에서 30초, `test`에서 60초다. External IdP와 `local`은 이 설정을 쓰지 않고 60초를 허용한다.

권한에 쓰는 claim은 다음 authority로 바꾼다.

| Claim | 예 | Authority |
| --- | --- | --- |
| `scope`, `scp` | `messenger:channel:create` | `SCOPE_messenger:channel:create` |
| `permissions` | `messenger:channel:create` | `messenger:channel:create` |
| `roles` | `tenant_admin` | `ROLE_TENANT_ADMIN` |
| `roles` | `workspace:{workspaceId}:owner` | `ROLE_WORKSPACE_{WORKSPACE_ID}_OWNER` |
| `realm_access.roles`, `resource_access.{audience}.roles` | `pabal-admin` | `ROLE_PABAL_ADMIN` |

`resource_access`에서는 `audience` 설정과 ID가 같은 client의 역할만 쓴다. 같은 realm의 다른 client에 부여한 역할은 Pabal 권한이 되지 않는다.

역할 이름은 대문자로 바꾸고 `:`와 `-`를 `_`로 바꾼다. ID의 hyphen도 `_`가 된다.

## 발급 방식

`local`이 아닌 profile은 두 방식 중 하나를 쓴다. 나눈 이유는 [ADR-0016](../adr/0016-separate-external-idp-and-internal-jwt-issuer-modes.md)에 있다.

| | External IdP | Internal issuer |
| --- | --- | --- |
| `internal-issuer.enabled` | `false`(`prod` 기본값) | `true`(`test` 기본값) |
| token 발급과 회전 | IdP | Pabal |
| 서명 검증 | IdP의 공개 key | 설정한 HS256 key |
| refresh, revoke endpoint | 없음. 요청하면 `401` | 있음 |

`local` profile은 이 설정과 관계없이 `local-secret`의 key로 발급하고 검증한다. 값이 비어 있거나 예시 값을 그대로 쓰면 실행할 때마다 임의의 key를 만든다.

Internal issuer에는 아직 로그인 endpoint가 없다. 첫 token pair는 `RefreshTokenService.issueTokenPair`가 발급하지만 이를 호출하는 API가 없다.

## Internal issuer의 서명 key

- `signing-material`은 UTF-8 문자열이나 `base64:`로 시작하는 Base64 값이다. 32 byte 이상이어야 한다.
- 발급한 token의 header에 `signing-key-id`를 `kid`로 넣는다.
- `previous-verification-keys`는 key를 교체하는 동안 이전 token을 검증할 때만 쓴다. 교체 순서는 [운영 문서](../architecture/observability-and-operations.md#jwt-서명-key-교체)에 있다.
- key가 없거나 짧거나, Base64가 잘못됐거나, `kid`가 중복되면 애플리케이션이 시작하지 않는다.

## Access token과 refresh token

| | Access token | Refresh token |
| --- | --- | --- |
| 형식 | JWT | 임의의 32 byte를 Base64 URL로 바꾼 43자 문자열 |
| 수명 | 60~90분 중 임의의 값(`access-token-min-ttl`, `access-token-max-ttl`) | 7일(`refresh-token-ttl`) |
| 저장 | 저장하지 않음 | SHA-256 hash만 DB에 저장 |

`POST /api/v1/auth/tokens/refresh`는 기존 refresh token을 폐기하고 새 token pair를 발급한다.

### 같은 요청이 두 번 올 때

network 재시도를 공격으로 오해하지 않도록 짧은 시간 동안 같은 응답을 다시 준다.

- 사용한 refresh token이 3초(`refresh-token.reuse-grace-period`) 안에 다시 오면 이미 발급한 token pair를 반환한다.
- `X-Request-ID`와 refresh token이 같은 요청은 30초(`refresh-token.request-idempotency-ttl`) 동안 같은 응답을 받는다.

응답은 Redis에 보관한다. Redis를 쓸 수 없으면 다시 보낸 요청은 `401`이 된다. 반환하기 전에 캐시에 담긴 새 refresh token이 DB에서 아직 유효한지 확인하므로, 로그아웃했거나 rollback된 token은 다시 주지 않는다.

### 재사용을 감지할 때

`X-Request-ID`와 token이 같은 요청의 캐시를 먼저 확인한다. 캐시가 남아 있고 새 refresh token이 유효하면 3초가 지난 뒤에도 같은 응답을 반환한다.

이 캐시로 응답할 수 없고 3초의 재사용 유예 기간도 지났다면, 회전으로 폐기된 token의 재사용을 탈취로 본다. 그 token에서 이어진 token을 모두 폐기하고 `401`로 응답한다. 폐기는 회전 transaction이 rollback된 뒤 별도 transaction에서 커밋한다. 회전 없이 만료되거나 폐기된 token은 `401`로 거부하며 token family를 추가로 폐기하지 않는다.

### 권한 claim이 바뀔 때

refresh는 처음 발급할 때의 `scope`, `roles`, `permissions`를 그대로 복사한다. 역할을 회수해도 refresh만으로는 새 token에 반영되지 않는다. 역할을 바꿀 때는 그 사용자의 refresh token을 폐기해야 한다. 절차는 [권한을 변경할 때](authorization-governance.md#권한을-변경할-때)에 있다.

## 인증 없이 접근할 수 있는 경로

| 경로 | 조건 |
| --- | --- |
| `/actuator/health/**` | 항상 |
| WebSocket endpoint | handshake만 허용한다. 인증은 STOMP `CONNECT`에서 한다 |
| `/api/v1/tenant-registrations/**` | 항상. 생성 이후 요청은 등록 관리 토큰이 필요하다 |
| `/api/v1/auth/tokens/refresh`, `/api/v1/auth/tokens/revoke` | `local`이거나 internal issuer를 켠 경우 |
| `/dev/**` | `local`, 또는 internal issuer를 켠 `test`. `prod`에는 이 경로가 없다 |

나머지 요청에는 access token이 필요하다. 서버 session은 만들지 않는다.

## STOMP 인증

STOMP user destination에는 Spring Messaging의 `DestinationUserNameProvider`가 필요하다. `pabal-security`가 Spring Messaging에 의존하지 않도록 messenger infrastructure의 `StompAuthenticationToken`이 이 역할을 맡는다. 이유는 [ADR-0009](../adr/0009-keep-stomp-user-destination-adapter-outside-security.md)에 있다.

## 현재 사용자 조회

`CurrentAuthenticationProvider`로 현재 principal과 authority를 조회한다. `SecurityContextHolder`는 `pabal-security` 안에서만 쓴다. 다른 thread에서 작업을 실행할 때는 `CurrentAuthenticationScope.wrapCurrent`로 인증 문맥을 넘긴다.
