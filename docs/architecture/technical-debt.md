# 기술 부채와 보강 목록

아직 끝나지 않은 작업만 적는다. 작업을 마치면 항목을 삭제하고, 남겨야 할 결정은 [ADR](../adr/README.md)로 옮긴다.

| 우선순위 | 항목 |
| --- | --- |
| P1 | [역할 관리와 권한 적용](#역할-관리와-권한-적용) |
| P1 | [인증 endpoint 보완](#인증-endpoint-보완) |
| P1 | [WebSocket 보안 테스트](#websocket-보안-테스트) |
| P2 | [저장소 테스트](#저장소-테스트) |
| P2 | [Realtime event 전달 보장](#realtime-event-전달-보장) |
| P3 | [운영 관측](#운영-관측) |
| P3 | [코드 일관성](#코드-일관성) |
| 보류 | [서비스 분리 조건](#서비스-분리-조건) |

## 역할 관리와 권한 적용

- tenant를 활성화할 때 첫 tenant owner를 지정하는 절차가 없다.
- 역할을 만들고 할당하는 API가 없다. 구현할 때 [권한 변경 절차](../security/authorization-governance.md#권한을-변경할-때)를 지켜야 한다.
- `TenantPermission`, `UserPermission`, `WorkspacePermission`은 정의만 있고 use case에서 검사하지 않는다.
- 비공개 채널에 멤버를 추가하는 초대나 승인 절차가 없다.
- 권한 판정 결과를 남기는 audit log가 없다.
- PostgreSQL Row Level Security를 쓰지 않는다. 적용하려면 요청의 tenant를 DB session에 전달하는 방법을 정해야 한다.

## 인증 endpoint 보완

- internal issuer mode에서 사용자를 인증하고 첫 token pair를 발급하는 로그인 endpoint가 없다.
- `/api/v1/auth/tokens/refresh`와 `/api/v1/auth/tokens/revoke`에 rate limiting이 없다.
- STOMP 입력 중 요청에 rate limiting이 없다.
- Spring Security filter가 거부한 요청은 `ApiError` 형식으로 응답하지 않는다.

## WebSocket 보안 테스트

다음 경우를 검증하는 테스트가 없다.

- 방을 나간 멤버의 새 `SUBSCRIBE`
- 인증하지 않은 session의 `/app/**` 전송
- 허용하지 않은 destination으로 보낸 `SEND`

## 저장소 테스트

다음 경우를 검증하는 테스트가 없다.

- 동시에 실행한 `allocateNextMessageSequence`
- 같은 두 사용자의 1:1 대화방 동시 생성
- messenger table의 version 충돌
- 삭제한 채널과 같은 이름의 채널 생성
- 본문 길이 제약 `chk_message_content_length`

## Realtime event 전달 보장

event는 프로세스 안에서만 전달된다. 커밋 이후 프로세스가 종료되거나 전송에 실패하면 event를 잃는다. client는 메시지 목록을 다시 조회해 복구해야 한다.

다음 상황이 생기면 outbox 도입을 검토한다. 이때 재시도, DLQ, broker 선정을 함께 정한다.

- event 손실을 허용할 수 없는 기능이 생긴다.
- 알림, 감사, 검색처럼 event를 쓰는 곳이 늘어난다.
- messenger를 별도 서비스로 분리한다.

## 운영 관측

- 운영 환경에서 metric과 trace를 보낼 곳을 정하지 않았다.
- `CONNECT`와 `SUBSCRIBE` 실패, 실시간 전송 실패를 세는 metric이 없다.
- 알림 규칙과 dashboard가 없다.

## 코드 일관성

- `clock-skew` 설정은 internal issuer에만 적용된다. external IdP와 `local`은 Spring Security 기본값 60초를 쓴다.
- 답장은 메시지 전송 metric에 포함되지 않는다.
- `CMN001`과 `MSG404003`은 정의만 있고 쓰이지 않는다.
- `ConstraintViolations`는 Hibernate가 제약 이름을 주지 않으면 오류 메시지 문자열을 비교한다. 문자열 비교 없이 동작하는지 확인한다.
- collection을 가진 command, query, result record의 방어적 복사 방식이 통일되지 않았다.

## 서비스 분리 조건

현재는 서비스를 나누지 않는다. 이유는 [ADR-0002](../adr/0002-use-modular-monolith-before-msa.md)에 있다. 나중에 분리하려면 먼저 다음을 갖춰야 한다.

- outbox나 broker 기반 event 전달
- HTTP API와 realtime payload의 version 정책
- context별 schema와 migration 분리
- 서비스 간 인증과 권한 확인 방식
- `TenantContract`, `UserContract`, `WorkspaceContract`를 대신할 조회 방식(동기 API, 복제한 read model, event 기반 projection 중 선택)
- 서비스별 계약 테스트와 로컬 실행 방법
