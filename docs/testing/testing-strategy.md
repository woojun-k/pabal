# 테스트 전략

실행 방법은 [로컬 개발](../architecture/local-runtime.md#테스트-실행)에 있다. 아직 없는 테스트는 [보강 목록](../architecture/technical-debt.md)에서 관리한다.

## 무엇을 어디서 검증하는가

| 위치 | 검증하는 것 | 방식 |
| --- | --- | --- |
| `*-domain` | 상태 전이, value object 규칙, 예외 조건 | 순수 unit test |
| `*-contract` | domain과 persistence 모델의 변환, wrapper의 식별자 검사 | 순수 unit test |
| `*-application` | handler의 처리 순서, 권한 거부, event 발행 요청 | port를 mock으로 대체 |
| `*-api` | 입력 검증, 인증 정보 변환, response 형식, 오류 응답 | controller test |
| `*-infrastructure` | JPA mapping, 제약 위반 변환, version 충돌, tenant 조건, STOMP 전송 | DB 관련 테스트는 실제 PostgreSQL |
| `pabal-security`, `pabal-authorization` | JWT 변환, 발급 방식별 bean 구성, refresh token 회전, 권한 비교 | unit test와 application context test |
| `pabal-app` | 모듈 연결, event 전달, WebSocket 송수신, 동시성, 모듈 의존 규칙 | 전체 애플리케이션 통합 테스트 |

규칙을 확인할 수 있는 가장 안쪽 모듈에 테스트를 둔다. 예를 들어 채널 이름 규칙은 `ChannelNameTest`에서 검증하고, 통합 테스트에서 반복하지 않는다.

프론트엔드에는 단위 테스트가 없다. [Playwright 통합 테스트](../../frontend/e2e/chat.spec.ts)는 두 사용자가 첫 메시지로 대화를 시작하고 답글, 본문 이미지, 첨부파일, 멘션, 반응을 주고받는 과정을 확인한다. 검색과 이전 메시지 조회, 읽음 처리, 재연결, 여러 탭의 알림과 방별 음소거도 검증한다. 실행 방법은 [프론트엔드 통합 테스트](../../frontend/README.md#통합-테스트)에 있다.

## CI가 검사하는 시점

| Workflow | PR에서 실행하는 경우 | 검사 |
| --- | --- | --- |
| [backend.yml](../../.github/workflows/backend.yml) | `backend` 또는 루트 `LICENSE` 변경 | 빌드, 전체 테스트, 모듈 의존, migration, 실행 JAR의 라이선스와 고지문 |
| [frontend.yml](../../.github/workflows/frontend.yml) | `frontend` 또는 루트 `LICENSE` 변경 | lint, 타입 검사, 빌드, `dist`의 고지문 |
| [integration.yml](../../.github/workflows/integration.yml) | 계약 경로, `frontend/e2e`, `frontend/playwright.config.ts` 변경 | 실제 백엔드와 Chrome으로 Playwright 통합 테스트 실행 |

계약 경로는 백엔드의 `*-api` 모듈, messenger의 realtime 계약과 구현, `pabal-security/src/main`과 프론트엔드의 `src/shared` 아래 `api`, `config`, `realtime`, `types`다. 새 경로가 생기면 `integration.yml`의 목록에 추가한다.

`dev`에 합친 뒤에는 `backend`나 `frontend`에서 Markdown 이외의 파일이 바뀌면 통합 테스트도 실행한다. 각 workflow 파일 자체를 바꿔도 해당 workflow가 실행된다. 문서만 바꾸면 자동 실행하지 않는다. 필요하면 GitHub에서 통합 테스트를 직접 실행할 수 있다.

## 작성 기준

- DB 제약, native query, lock은 H2나 mock이 아니라 Flyway migration을 적용한 PostgreSQL에서 검증한다.
- 다른 tenant의 데이터에 접근하지 못하는 경우를 함께 검증한다.
- 동시성 문제는 실제 transaction 두 개를 겹쳐 실행해 재현한다.
- domain 테스트는 시각을 인자로 넘긴다.
- 내부 호출 순서보다 반환값, 저장된 상태, 발행된 event를 확인한다.

## 통합 테스트 환경

전체 애플리케이션을 띄우는 테스트에는 `@PabalSpringBootIntegrationTest`를 붙인다. `test` profile을 적용하고 PostgreSQL, Redis, OpenTelemetry Collector를 Testcontainers로 실행한다. WebSocket endpoint는 `/ws`다.

repository만 검증할 때는 각 infrastructure 모듈의 `Abstract*PostgresDataJpaTest`를 상속한다.

## 구조를 지키는 테스트

다음 테스트가 실패하면 테스트를 고치기 전에, 의도한 구조 변경인지 먼저 확인한다.

| 테스트 | 지키는 규칙 |
| --- | --- |
| `PabalArchitectureTest` | layer 방향, JPA 누출, `ThreadLocal` 금지, 대화방 참여와 메시지 전송의 우회 금지 |
| `MessageSendConnectionUsageIntegrationTest` | 메시지 전송은 DB connection을 하나만 쓴다 |
| `DirectMessageIntegrationTest` | 두 사용자가 동시에 첫 메시지를 보내도 방은 하나다. 같은 첫 메시지를 동시에 다시 보내도 한 번만 저장한다 |
| `MessageAttachmentIntegrationTest` | 자신이 올렸고 아직 쓰지 않은 이미지와 파일만 보낼 수 있다. 방별로 접근을 제한한다. 본문을 수정하면 뺀 이미지를, 메시지를 삭제하면 이미지와 파일을 모두 지운다. 보내지 않은 것은 하루 뒤에 지운다 |
| `RefreshTokenReuseConnectionUsageIntegrationTest` | refresh token 폐기는 connection을 중첩해 쓰지 않는다 |
| `RealtimeOutboxDispatcherTest` | 전달에 실패한 event를 잃거나 순서를 바꾸지 않는다 |
| `MessengerConsistencyIntegrationTest` | 동시에 나가거나 삭제를 예약해도 sequence와 멤버십이 어긋나지 않는다. 읽음 처리가 겹치면 가장 뒤의 위치가 남는다. 한 채널의 삭제 실패가 다른 채널에 영향을 주지 않는다 |
| `JwtIssuerModeContractTest` | `test`와 `prod`가 같은 JWT 발급 규칙을 쓴다 |
| `RequiredPropertiesValidatorTest` | `prod`의 필수 환경 변수가 빠지면 시작하지 않는다. 필수 변수를 바꾸면 목록도 고친다 |
| `MessageSearchIntegrationTest` | 조사가 붙은 한국어와 단어 중간의 글자를 찾는다. 지금 읽을 수 없는 방, 다른 tenant, 삭제된 메시지는 나오지 않는다. 시각이 같은 메시지도 page 사이에서 빠지거나 겹치지 않는다 |
| `ProdProfileStompConnectIntegrationTest` | `prod` profile에서 bearer token만으로 STOMP에 연결된다 |
| `ChatWebSocketMvpIntegrationTest` | 새 메시지가 `sequence` 순서로 도착한다. 한 방의 event를 막아도 같은 연결의 다른 방은 계속 받는다. 구독과 해제를 연달아 보내도 해제한 구독으로 event가 오지 않는다 |
| `ChatWebSocketRabbitMqRelayIntegrationTest` | 실제 RabbitMQ에서도 `ChatWebSocketMvpIntegrationTest`가 통과한다 |
