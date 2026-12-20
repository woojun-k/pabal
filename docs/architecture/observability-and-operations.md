# 관측과 운영 설정

## 상태 확인

| Endpoint | 확인하는 것 | 인증 |
| --- | --- | --- |
| `/actuator/health/liveness` | 애플리케이션 프로세스 | 불필요 |
| `/actuator/health/readiness` | 애플리케이션, PostgreSQL, Redis | 불필요 |
| `/actuator/info`, `/actuator/metrics` | 정보와 metric | 필요 |

readiness 응답은 전체 상태만 보여 준다. PostgreSQL이나 Redis에 연결할 수 없으면 연결 제한 시간까지 기다릴 수 있다. probe의 제한 시간이 더 짧으면 `503`을 받기 전에 요청이 끝난다. `prod`에서 Redis 연결과 명령의 제한 시간은 각각 기본 2초다.

STOMP relay 상태는 readiness에 포함되지 않는다. 별도로 감시해야 한다.

## Metric

`MessageSender`는 HTTP와 STOMP로 보낸 메시지의 처리 결과를 `pabal.messenger.message.send.total` counter로 기록한다. 1:1 대화의 첫 메시지와 답장도 포함한다. 요청 검증 단계에서 거부된 요청과 본문 이미지, 첨부파일을 올리는 요청은 `MessageSender`에 도달하지 않아 집계되지 않는다.

| `outcome` tag | 의미 |
| --- | --- |
| `sent` | 새 메시지를 저장했다 |
| `duplicate` | 이미 전송한 `clientMessageId`라서 기존 메시지를 반환했다 |
| `failed` | 예외로 실패했다 |

`tenantId`, `chatRoomId`, `messageId`처럼 값의 종류가 많은 항목은 tag에 넣지 않는다.

## 로그와 trace

- 오류 응답의 `traceId`로 서버 로그를 찾을 수 있다. 값은 OpenTelemetry span에서 얻고, 없으면 MDC의 `traceId`를 쓴다.
- 5xx 응답에는 공통 메시지만 담는다. 내부 메시지와 stack trace는 서버 로그에만 남긴다.
- `local` profile은 WebSocket, security, Flyway 로그를 `DEBUG`나 `TRACE`로 기록한다. 민감한 정보가 남을 수 있으므로 운영에서 같은 수준을 쓰지 않는다.
- 로컬 OpenTelemetry Collector는 받은 데이터를 컨테이너 로그에 출력한다. 설정은 `backend/docker/otel/otel-collector.local.yaml`에 있다.

## 운영 환경 변수

`prod` profile은 다음 변수가 하나라도 없으면 시작하지 않는다. 없는 변수의 이름은 오류 메시지에 모두 나온다. 값이 올바른지는 검사하지 않는다.

| 범주 | 변수 |
| --- | --- |
| PostgreSQL | `PABAL_DATASOURCE_URL`, `PABAL_DATASOURCE_USERNAME`, `PABAL_DATASOURCE_PASSWORD` |
| JWT | `PABAL_JWT_ISSUER_URI` |
| Redis | `PABAL_REDIS_HOST` |
| STOMP relay | `PABAL_STOMP_RELAY_HOST`, `PABAL_STOMP_CLIENT_LOGIN`, `PABAL_STOMP_CLIENT_PASSCODE`, `PABAL_STOMP_SYSTEM_LOGIN`, `PABAL_STOMP_SYSTEM_PASSCODE` |
| WebSocket | `PABAL_WEBSOCKET_ALLOWED_ORIGIN_PATTERNS` |

자주 바꾸는 선택 값은 다음과 같다. 전체 목록은 `application-prod.yaml`에 있다.

| 변수 | 기본값 |
| --- | --- |
| `PABAL_REDIS_PORT` | `6379` |
| `PABAL_REDIS_PASSWORD` | 빈 값 |
| `PABAL_REDIS_SSL_ENABLED` | `true` |
| `PABAL_STOMP_RELAY_PORT` | `61614` |
| `PABAL_STOMP_RELAY_SSL_ENABLED` | `true` |
| `PABAL_JWT_AUDIENCE` | `pabal-api` |
| `PABAL_JWT_INTERNAL_ISSUER_ENABLED` | `false` |
| `PABAL_JWT_INTERNAL_ISSUER_SIGNING_KEY_ID` | `pabal-internal-hs256` |
| `PABAL_JWT_INTERNAL_ISSUER_SIGNING_MATERIAL` | 빈 값. internal issuer를 켜면 필수 |

## Redis와 STOMP relay의 TLS

`prod`는 Redis와 STOMP relay에 TLS로 접속하고 서버 인증서와 hostname을 검증한다.

사설 CA를 쓰는 경우:

1. `SPRING_SSL_BUNDLE_PEM_{name}_TRUSTSTORE_CERTIFICATE`로 SSL bundle을 정의한다.
2. `SPRING_DATA_REDIS_SSL_BUNDLE`과 `PABAL_WEBSOCKET_RELAY_SSL_BUNDLE`에 bundle 이름을 지정한다.

TLS를 끄면 메시지 내용과 접속 비밀번호가 평문으로 전송된다. broker가 TLS를 지원하지 않을 때만 `PABAL_REDIS_SSL_ENABLED=false`, `PABAL_STOMP_RELAY_SSL_ENABLED=false`로 끈다. relay의 TLS를 끌 때는 port도 평문 port(RabbitMQ 기본값 `61613`)로 바꾼다.

## JWT 서명 key 교체

internal issuer를 쓸 때만 해당한다.

1. 새 key를 `PABAL_JWT_INTERNAL_ISSUER_SIGNING_KEY_ID`와 `PABAL_JWT_INTERNAL_ISSUER_SIGNING_MATERIAL`에 넣는다.
2. 이전 key를 `PABAL_SECURITY_JWT_INTERNALISSUER_PREVIOUSVERIFICATIONKEYS_0_KEYID`와 `PABAL_SECURITY_JWT_INTERNALISSUER_PREVIOUSVERIFICATIONKEYS_0_MATERIAL`에 넣고 배포한다.
3. access token 최대 수명(기본 90분)과 clock skew(기본 30초)가 지나면 이전 key를 제거하고 다시 배포한다.

key 형식과 검증 규칙은 [인증과 JWT](../security/jwt-claim-design.md#internal-issuer의-서명-key)에 있다.

## 외부 의존성이 실패할 때

| 의존성 | 시작할 때 | 실행 중일 때 |
| --- | --- | --- |
| PostgreSQL | 연결, migration, schema 검증에 실패하면 시작하지 않는다 | readiness가 `DOWN`이 된다. 연결 timeout을 기다리므로 응답까지 약 30초가 걸린다 |
| External IdP | issuer 정보를 얻지 못하면 시작하지 않는다 | 새 서명 key를 얻지 못하면 token 검증이 실패할 수 있다 |
| Redis | 시작을 막지 않는다 | 권한은 DB에서 조회한다. refresh token을 다시 보낸 요청은 이전 응답을 받지 못하고 `401`이 된다. readiness가 `DOWN`이 된다 |
| STOMP relay | 시작을 막지 않는다 | 저장은 성공한다. 실시간 event는 `realtime_outbox`에 쌓였다가 다시 연결되면 전달된다 |

장애를 조사하는 순서는 다음과 같다.

1. `/actuator/health/readiness`로 PostgreSQL과 Redis를 확인한다.
2. `pabal.messenger.message.send.total{outcome="failed"}`가 늘었는지 확인한다.
3. client가 받은 `traceId`로 로그를 찾는다.
4. 실시간 전달 문제라면 `Failed to deliver realtime outbox` 로그와 broker 연결 상태를 확인한다. `SELECT count(*), min(created_at) FROM realtime_outbox`로 밀린 메시지를 확인한다. 연결과 구독 단계별 확인 위치는 [WebSocket 설정](../realtime/websocket-configuration.md#문제를-조사할-때)에 있다.
