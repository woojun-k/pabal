# 기술 부채와 보강 목록

아직 끝나지 않은 작업만 적는다. 작업을 마치면 항목을 삭제하고, 남겨야 할 결정은 [ADR](../adr/README.md)로 옮긴다.

| 우선순위 | 항목 |
| --- | --- |
| P1 | [Workspace 멤버와 채널 찾기](#workspace-멤버와-채널-찾기) |
| P1 | [역할 관리와 권한 적용](#역할-관리와-권한-적용) |
| P1 | [인증 endpoint 보완](#인증-endpoint-보완) |
| P1 | [WebSocket 보안 테스트](#websocket-보안-테스트) |
| P2 | [저장소 테스트](#저장소-테스트) |
| P2 | [Realtime event 전달](#realtime-event-전달) |
| 미정 | [본문 이미지와 첨부파일](#본문-이미지와-첨부파일) |
| P2 | [프로필과 멘션](#프로필과-멘션) |
| 미정 | [메시지 검색](#메시지-검색) |
| P3 | [운영 관측](#운영-관측) |
| P3 | [프론트엔드 자동 테스트](#프론트엔드-자동-테스트) |
| P3 | [코드 일관성](#코드-일관성) |
| 보류 | [서비스 분리 조건](#서비스-분리-조건) |

## Workspace 멤버와 채널 찾기

- workspace 멤버 목록을 조회하거나, 스스로 나가거나, 멤버의 역할을 바꾸는 API가 없다. 추가한 멤버는 모두 `MEMBER`다.
- 자신이 속한 workspace 목록과 참여할 수 있는 공개 채널 목록을 조회하는 API가 없다.

## 역할 관리와 권한 적용

- tenant를 활성화할 때 첫 tenant owner를 지정하는 절차가 없다.
- 역할을 만들고 할당하는 API가 없다. 구현할 때 [권한 변경 절차](../security/authorization-governance.md#권한을-변경할-때)를 지켜야 한다.
- `TenantPermission`, `UserPermission`은 정의만 있고 use case에서 검사하지 않는다. `WorkspacePermission`은 멤버 추가와 내보내기만 검사한다.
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

- messenger table의 version 충돌
- 삭제한 채널과 같은 이름의 채널 생성
- 본문 길이 제약 `chk_message_content_length`

## Realtime event 전달

- broker의 수신 확인을 요청하지 않는다. 전송한 직후 연결이 끊기면 event를 잃을 수 있다.
- 밀린 outbox 메시지 수와 가장 오래된 시각을 보여 주는 metric이 없다.
- outbox에 보관 기간 제한이 없어 relay가 오래 끊기면 계속 커진다.
- 채널 삭제를 예약할 때는 event를 보내지 않는다. 멤버는 전송이나 조회가 거부된 뒤에야 알 수 있다.
- 알림, 감사, 검색처럼 realtime이 아닌 소비자에게는 event를 전달하지 않는다.

## 본문 이미지와 첨부파일

- 원본을 PostgreSQL에 저장하므로 DB와 백업이 그만큼 커진다. 많이 쌓이면 object storage로 옮겨야 한다.
- 개수와 사용자나 tenant마다 저장할 수 있는 총량에 제한이 없다.
- 내려받을 때는 파일 하나를 통째로 메모리에 올린다. 25 MiB 파일을 동시에 많이 받으면 heap이 부족할 수 있다.
- 첨부파일에 악성 코드가 있는지 검사하지 않는다.
- 작은 크기로 줄인 이미지를 만들지 않아 목록에서도 원본을 내려받는다.

## 프로필과 멘션

- user를 만든 뒤 이름이나 프로필 이미지를 바꾸는 API가 없다. 프로필 사진은 사용자 생성 시 외부 URL로만 지정할 수 있다.
- 사용자를 검색하거나 여러 명을 한 번에 조회하는 API가 없다. 화면은 보낸 사람마다 `GET /api/v1/users/{userId}`를 호출한다.
- 멘션 여부는 읽지 않은 메시지 본문을 검색해 계산한다. 읽지 않은 메시지가 많으면 대화방 목록 조회가 느려질 수 있다.
- `GET /api/v1/chat-rooms/{chatRoomId}/members`는 결과를 page로 나누지 않아 멤버가 많은 채널에서는 응답이 커진다.

## 메시지 검색

- 본문용 index가 없다. 방마다 최신 메시지부터 읽다가 한 page를 채우면 멈춘다. 자주 쓰는 말은 빨리 찾지만, 드물거나 없는 말은 읽을 수 있는 방의 메시지를 모두 읽는다. PostgreSQL 18.3에 메시지 200만 개를 넣고 그중 50만 개가 있는 50개 방을 검색하면 각각 약 7ms와 0.5초가 걸렸다.
- `pg_trgm` index는 세 글자 이상에서만 빨랐다. 두 글자 검색어는 index를 모두 읽어 1초를 넘겼다. 한국어는 두 글자 검색어가 많아 쓰지 않았다. 검색이 느려지면 두 글자 단위 index를 검토한다.
- 멘션한 사용자의 이름으로는 메시지를 찾을 수 없다.

## 운영 관측

- 운영 환경에서 metric과 trace를 보낼 곳을 정하지 않았다.
- `CONNECT`와 `SUBSCRIBE` 실패, 실시간 전송 실패를 세는 metric이 없다.
- 알림 규칙과 dashboard가 없다.

## 프론트엔드 자동 테스트

프론트엔드에는 단위 테스트가 없다. 화면 컴포넌트만 바꾼 PR에서는 [통합 테스트를 자동으로 실행하지 않는다](../testing/testing-strategy.md#ci가-검사하는-시점). 이 경우 화면 동작이 깨져도 `dev`에 합친 뒤에야 CI에서 발견할 수 있다.

## 코드 일관성

- `clock-skew` 설정은 internal issuer에만 적용된다. external IdP와 `local`은 Spring Security 기본값 60초를 쓴다.
- 메시지 전송 응답의 `createdAt`은 나노초까지 나오지만 DB에는 마이크로초까지만 저장한다. 그래서 같은 요청을 다시 보내면 조금 다른 값을 받는다.
- 요청자의 ID만 넣어 이름 없는 그룹을 만들면 생성 응답의 `roomName`이 빈 문자열이다. 대화방 목록에서는 `null`이다.
- handler가 없는 `/app` destination으로 보낸 STOMP 명령은 오류 없이 무시된다.
- `CMN001`, `MSG404003`, `UserContract.getUserInfo`는 정의만 있고 쓰이지 않는다.
- `ConstraintViolations`는 Hibernate가 제약 이름을 주지 않으면 오류 메시지 문자열을 비교한다. 문자열 비교 없이 동작하는지 확인한다.
- collection을 가진 command, query, result record의 방어적 복사 방식이 통일되지 않았다.

## 서비스 분리 조건

현재는 서비스를 나누지 않는다. 이유는 [ADR-0002](../adr/0002-use-modular-monolith-before-msa.md)에 있다. 나중에 분리하려면 먼저 다음을 갖춰야 한다.

- 다른 서비스가 받을 수 있는 event 계약과 전달 방식
- HTTP API와 realtime payload의 version 정책
- context별 schema와 migration 분리
- 서비스 간 인증과 권한 확인 방식
- `TenantContract`, `UserContract`, `WorkspaceContract`를 대신할 조회 방식(동기 API, 복제한 read model, event 기반 projection 중 선택)
- [`MessengerContract.leaveWorkspaceChannels`](../adr/0018-leave-channels-synchronously-when-workspace-member-is-removed.md)를 서비스 간 event로 바꿀 때 채널 탈퇴를 보장하는 방법
- 서비스별 계약 테스트와 로컬 실행 방법
