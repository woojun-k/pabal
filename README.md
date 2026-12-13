# Pabal Messenger

Pabal Messenger는 여러 조직(tenant)이 함께 사용하는 메신저의 백엔드입니다. 조직별로 데이터를 격리하고, 1:1 대화와 그룹 대화, workspace 채널을 HTTP API와 WebSocket(STOMP)으로 제공합니다.

현재는 하나의 애플리케이션으로 배포하는 멀티모듈 모놀리스이며 개발 중입니다. 운영 투입 전에 남은 작업은 [기술 부채](docs/architecture/technical-debt.md)에서 관리합니다.

## 주요 기능

- **조직과 사용자**: DNS 소유권 검증을 거치는 tenant 등록, tenant 사용자, workspace와 멤버 역할
- **대화방**: 1:1 대화, 그룹 대화, 공개·비공개 채널, 참여와 나가기, 채널 삭제 예약
- **메시지**: 전송, 답장, 수정, 삭제, 중복 전송 방지, 읽음 처리와 읽지 않은 메시지 수
- **실시간 전달**: 메시지, 멤버, 읽음, 입력 중 이벤트를 STOMP로 전달
- **인증과 권한**: 외부 IdP 또는 내부 발급 JWT, refresh token 회전, 역할 기반 권한(RBAC)

## 기술 스택

| 영역 | 사용 기술 |
| --- | --- |
| 언어와 빌드 | Java 25, Gradle 9.9.4 |
| 프레임워크 | Spring Boot 4.2.0, Spring Security, Spring WebSocket, Spring Data JPA |
| 저장소 | PostgreSQL, Redis, Flyway |
| 메시지 브로커 | RabbitMQ STOMP relay(운영), in-memory broker(로컬) |
| 관측 | Spring Boot Actuator, Micrometer, OpenTelemetry |
| 테스트 | JUnit, AssertJ, Mockito, Testcontainers, ArchUnit |

## 프로젝트 구조

| 폴더 | 내용 |
| --- | --- |
| [`backend`](backend) | Spring Boot 서버. Gradle 멀티모듈 |
| [`frontend`](frontend/README.md) | 채팅 화면. React, TypeScript, shadcn/ui |
| [`docs`](docs/README.md) | 설계와 API 문서 |

백엔드는 DDD, 헥사고날 아키텍처, CQRS를 바탕으로 bounded context마다 모듈을 나눕니다. 각 context는 `domain`, `application`, `contract`, `api`, `infrastructure` 모듈로 구성됩니다.

| 모듈 | 역할 |
| --- | --- |
| `pabal-app` | 실행 애플리케이션, 설정, DB migration |
| `pabal-tenant-*` | 조직 등록과 활성화 |
| `pabal-user-*` | 조직에 속한 사용자 |
| `pabal-workspace-*` | workspace와 멤버 역할 |
| `pabal-messenger-*` | 대화방, 메시지, 실시간 전달 |
| `pabal-security`, `pabal-authorization` | 인증과 권한 |
| `pabal-common`, `pabal-web`, `pabal-integration-contract`, `pabal-persistence-support`, `pabal-infra-redis` | 공통 기반과 context 간 계약 |

## 문서

실행 방법과 설계, API 설명은 [docs](docs/README.md)에 있습니다.

| 알고 싶은 것 | 문서 |
| --- | --- |
| 로컬에서 실행하고 테스트하는 방법 | [로컬 개발](docs/architecture/local-runtime.md) |
| 전체 구조와 모듈 경계 | [아키텍처 개요](docs/architecture/overview.md), [모듈 구조와 의존 규칙](docs/architecture/package-structure-and-layers.md) |
| HTTP API | [HTTP API](docs/use-cases/http-api-and-error-mapping.md) |
| 채팅 화면의 구조와 개발 방법 | [frontend](frontend/README.md) |
| 실시간 연동 | [STOMP 연동 가이드](docs/realtime/stomp-guide.md) |
| 인증과 권한 | [인증과 JWT](docs/security/jwt-claim-design.md), [권한 모델과 tenant 격리](docs/security/authorization-governance.md) |
| 운영 설정 | [관측과 운영 설정](docs/architecture/observability-and-operations.md) |
| 설계 결정 기록 | [ADR 목록](docs/adr/README.md) |

기여하기 전에 [문서 작성 가이드](docs/contributing/docs-guide.md)와 [Pull Request 가이드](docs/contributing/pull-request-guide.md)를 확인해 주세요.

## License

This project is licensed under the [Apache License 2.0](LICENSE).

Note: revisions published before this change were released under the MIT License.
