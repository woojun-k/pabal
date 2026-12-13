# 문서 작성 가이드

## 원칙

- 코드와 문서는 같은 PR에서 바꾼다.
- 한 주제는 한 문서에서만 설명한다. 다른 문서에는 링크를 둔다.
- 현재 동작만 쓴다. 변경 과정은 git과 [ADR](../adr/README.md)에 남긴다.
- 아직 구현하지 않은 것은 [기술 부채](../architecture/technical-debt.md)에 쓴다.
- 코드를 보면 바로 알 수 있는 목록은 옮겨 적지 않는다. 클래스 이름으로 찾을 수 있게 안내한다.

## 무엇을 바꾸면 어떤 문서를 고치는가

| 변경 | 문서 |
| --- | --- |
| 프로젝트 소개, 기술 스택 | 루트 `README.md`. 실행 방법과 코드 설명은 넣지 않는다 |
| 백엔드 명령과 소스 위치 | [`backend/README.md`](../../backend/README.md) |
| 프론트엔드의 명령과 구조, 화면에서 할 수 없는 것 | [`frontend/README.md`](../../frontend/README.md) |
| 모듈과 의존 규칙 | [모듈 구조와 의존 규칙](../architecture/package-structure-and-layers.md) |
| 요청 처리, transaction, event 발행 | [런타임 흐름](../architecture/runtime-flow.md) |
| domain과 JPA 사이의 변환 | [Persistence 경계](../architecture/persistence-boundary-and-mapping.md) |
| table, 제약, migration | [데이터베이스 스키마](../architecture/database-schema-and-constraints.md) |
| 로컬 실행, profile | [로컬 개발](../architecture/local-runtime.md) |
| 운영 환경 변수, metric, 로그 | [관측과 운영 설정](../architecture/observability-and-operations.md) |
| 도메인 규칙 | [도메인 모델](../domain/messenger-domain-model.md) |
| 새 command나 query | [유스케이스 카탈로그](../use-cases/command-query-catalog.md) |
| HTTP request와 response | [HTTP API](../use-cases/http-api-and-error-mapping.md) |
| 오류 코드 | [오류 코드](../use-cases/error-code-exception-mapping.md) |
| STOMP destination과 payload | [STOMP 연동 가이드](../realtime/stomp-guide.md) |
| WebSocket 서버 설정 | [WebSocket 설정](../realtime/websocket-configuration.md) |
| JWT claim, token | [인증과 JWT](../security/jwt-claim-design.md) |
| 권한, tenant 격리 | [권한 모델](../security/authorization-governance.md) |
| 테스트 기준 | [테스트 전략](../testing/testing-strategy.md) |

## ADR을 쓰는 경우

다음 중 하나에 해당하면 [템플릿](../adr/template.md)을 복사해 ADR을 쓴다.

- 되돌리기 어려운 구조를 정한다.
- 여러 선택지를 비교해 하나를 고른다.
- 코드만 보고는 이유를 알기 어렵다.

승인된 ADR의 결정은 고치지 않는다. 결정을 바꿀 때는 새 ADR을 쓰고, 기존 ADR의 상태를 `Superseded`로 바꾼 뒤 서로 연결한다. 다른 ADR로 일부만 바뀌었으면 "이후 변경" 메모를 추가한다. 문서 링크와 후속 작업의 완료 표시는 고쳐도 된다.
