# 로컬 개발과 런타임 구성

## 빠른 시작

JDK 25와 실행 중인 Docker, Docker Compose가 필요하다. 각 절차의 첫 `cd backend`는 저장소 최상위에서 실행한다. 이후 백엔드 명령은 `backend` 폴더에서 실행한다.

1. `.env.example`을 복사해 `.env.local`을 만든다.

   ```bash
   cd backend && cp .env.example .env.local
   ```

2. `local` profile로 실행한다. PostgreSQL, Redis, OpenTelemetry Collector 컨테이너는 애플리케이션과 함께 시작된다.

   ```bash
   ./scripts/run-local.sh
   ```

   로그에 `Started PabalApplication`이 나오는지 확인한다. 시작에 실패해도 Gradle은 `BUILD SUCCESSFUL`로 끝날 수 있다.

   port가 겹치면 `.env.local`의 `PABAL_POSTGRES_PORT`, `PABAL_REDIS_PORT`, `PABAL_OTEL_HTTP_PORT`, `PABAL_OTEL_GRPC_PORT`를 바꾼다. 컨테이너를 이미 만들었으면 지우고 다시 실행한다.

   ```bash
   docker compose --env-file .env.local -f compose.local.yaml down
   ```

3. 서버를 실행한 터미널은 열어 두고, 새 터미널에서 개발용 tenant를 만든다. 응답의 `tenantId`를 다음 단계에서 쓸 `TENANT_ID` 변수에 저장한다.

   ```bash
   curl -X POST -H "Content-Type: application/json" -d '{"name":"Acme"}' "http://localhost:8080/dev/tenants"
   export TENANT_ID='응답의 tenantId'
   ```

4. 그 tenant의 access token을 발급받는다. 사용자 ID는 모든 tenant에서 유일하므로 새 사용자를 만들 때마다 새 UUID를 쓴다. `uuidgen`이 없으면 브라우저 콘솔에서 `crypto.randomUUID()`를 실행해 결과를 `USER_ID`에 넣는다.

   ```bash
   USER_ID=$(uuidgen)
   curl "http://localhost:8080/dev/token?userId=${USER_ID}&tenantId=${TENANT_ID}"
   ```

5. 응답의 `accessToken`을 `ACCESS_TOKEN` 변수에 저장하고 자신의 user를 만든다. `/dev/token`은 user를 만들지 않으므로, 이 단계를 건너뛰면 채팅 API가 `403`을 반환한다.

   ```bash
   export ACCESS_TOKEN='응답의 accessToken'
   curl -X POST -H "Authorization: Bearer ${ACCESS_TOKEN}" -H "Content-Type: application/json" -d '{"name":"Woo"}' "http://localhost:8080/api/v1/users/me"
   ```

6. 채팅 API를 호출한다. STOMP `CONNECT`에도 같은 `Authorization` header를 넣는다.

   ```bash
   curl -H "Authorization: Bearer ${ACCESS_TOKEN}" "http://localhost:8080/api/v1/chat-rooms"
   ```

## 화면과 함께 실행

채팅 화면을 백엔드에 연결해 확인한다. Node.js 26과 npm 11이 필요하다. 다른 major 버전에서는 `npm ci`가 실패한다. 설치 방법은 [프론트엔드 개발 환경](../../frontend/README.md#개발-환경)에 있다.

1. [빠른 시작](#빠른-시작)의 2단계까지 진행해 백엔드를 실행한다.
2. 다른 터미널을 저장소 최상위에서 열고 화면을 실행한다. `VITE_BACKEND_MODE`를 생략하면 백엔드 없이 mock 데이터로 동작한다.

   ```bash
   cd frontend && npm ci && VITE_BACKEND_MODE=real npm run dev
   ```

3. `http://localhost:5173`을 열고 설정 화면에서 **새 tenant**, **Issue local token**을 차례로 누른다. 그 ID의 user가 없으면 **이름**과 **프로필 이미지 URL**에 적은 값으로 user도 함께 만든다. 이미 있는 user의 값은 바뀌지 않는다.
4. 새 탭에서 같은 Tenant ID와 다른 User ID로 token을 발급받는다. 로그인은 탭마다 따로 유지된다.
5. 한쪽 탭의 **메시지** 화면에서 **다이렉트 메시지** 옆의 **새 대화**를 누른다. 상대의 User ID를 넣고 **대화 열기**를 누른다. 첫 메시지를 보내면 상대의 목록에도 방이 나타난다.
6. 상대 탭에서 [이미지를 첨부해 답글](../../frontend/README.md#답글과-이미지)을 보낸다. 첫 탭에서 새로고침 없이 원문과 이미지가 함께 보이는지 확인한다.

`local` profile은 WebSocket 연결을 `localhost`와 `127.0.0.1`의 5173, 3000 포트에서 허용한다. 개발 서버가 다른 포트로 실행되면 이 설정도 맞춰야 한다.

## 테스트 실행

1. `.env.example`을 복사해 `.env.test`를 만든다.

   ```bash
   cd backend && cp .env.example .env.test
   ```

2. 전체 테스트를 실행한다. 통합 테스트는 Testcontainers로 PostgreSQL, Redis, OpenTelemetry Collector, RabbitMQ를 띄우므로 Docker가 필요하다.

   ```bash
   ./scripts/run-test.sh
   ```

## 환경 변수

`run-local.sh`가 `.env.local`을 환경 변수로 내보내고, `local` profile이 다음 값을 사용한다. Gradle이나 jar를 직접 실행하면 `.env.local`을 자동으로 읽지 않으므로 환경 변수를 별도로 설정한다.

| 변수 | 용도 |
| --- | --- |
| `PABAL_POSTGRES_DB`, `PABAL_POSTGRES_USER`, `PABAL_POSTGRES_PASSWORD`, `PABAL_POSTGRES_PORT` | PostgreSQL 접속과 컨테이너 설정 |
| `PABAL_REDIS_PORT` | Redis 컨테이너 port |
| `PABAL_JWT_LOCAL_SECRET` | local JWT 서명 key. 없으면 random key를 사용한다 |
| `PABAL_OTEL_HTTP_PORT`, `PABAL_OTEL_GRPC_PORT` | OpenTelemetry Collector port |

`test` profile은 `PABAL_TEST_OAUTH2_*`, `PABAL_TEST_JWT_*`, `PABAL_TEST_REFRESH_*`, `PABAL_TEST_REDIS_*`, `PABAL_TEST_STOMP_*`로 기본값을 바꿀 수 있다.

운영 환경 변수는 [관측과 운영 설정](observability-and-operations.md#운영-환경-변수)에 있다.

## Profile별 차이

| 항목 | `local` | `test` | `prod` |
| --- | --- | --- | --- |
| JWT claim과 audience | `uid`, `tenant_id`, `sub`, `pabal-api` | `sub`, `tenant_id`, `preferred_username`, `pabal-client` | `uid`, `tenant_id`, `sub`, `pabal-api` |
| 설정 파일 | `application-local.yaml` | `application-test.yaml`(테스트 resource) | `application-prod.yaml` |
| PostgreSQL, Redis | Docker Compose | Testcontainers | 외부 서버 |
| JWT | process 내부 key로 발급 | internal issuer | external IdP(기본) 또는 internal issuer |
| `/dev/**` endpoint | 인증 없이 사용 | internal issuer를 켜면 인증 없이 사용 | 없음 |
| WebSocket endpoint | `/websocket` | `/ws` | `/websocket` |
| STOMP broker | simple broker | simple broker | RabbitMQ relay |

`local` profile은 Spring Boot가 `compose.local.yaml`의 컨테이너를 함께 시작하고 종료한다. PostgreSQL과 Redis 데이터는 `pabal-postgres-data`, `pabal-redis-data` volume에 남는다.

## 개발용 token

`GET /dev/token`은 `accessToken`, `tokenType`, `accessTokenExpiresAt`, `audience`를 반환한다. refresh token은 발급하지 않는다. 권한을 시험할 때는 `role`, `scope`, `permission`을 추가한다. 각 parameter는 여러 번 쓸 수 있다.

```text
GET /dev/token?userId={uuid}&tenantId={uuid}&role=workspace_admin
GET /dev/token?userId={uuid}&tenantId={uuid}&scope=messenger:channel:create
GET /dev/token?userId={uuid}&tenantId={uuid}&permission=messenger:channel:create
```

서명 key는 profile마다 다르게 준비한다.

- `local`: `PABAL_JWT_LOCAL_SECRET`이 비어 있으면 실행할 때마다 임의의 key를 만든다. 재시작한 뒤에도 같은 token을 쓰려면 `openssl rand -hex 32`로 만든 값을 `.env.local`에 저장한다.
- `test`: 운영과 같은 규칙으로 key를 검증한다. `run-test.sh`는 `PABAL_TEST_JWT_INTERNAL_ISSUER_SIGNING_MATERIAL`이 비어 있으면 임의의 key를 넣는다.

token의 claim과 발급 방식은 [인증과 JWT](../security/jwt-claim-design.md)에 있다.
