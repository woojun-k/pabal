# Pabal Messenger

Pabal Messenger는 여러 조직(tenant)이 함께 사용하는 메신저입니다. 조직별로 데이터를 격리하고, 1:1 대화와 그룹 대화, workspace 채널을 제공합니다. 이 저장소는 Spring Boot 백엔드와 React 프론트엔드를 함께 관리합니다.

백엔드는 하나의 애플리케이션으로 배포하는 멀티모듈 모놀리스입니다. 프론트엔드는 로컬 개발용 채팅 화면이며 mock 데이터로 실행하거나 실제 백엔드에 연결할 수 있습니다. 운영에 투입하기 전까지 남은 작업은 [기술 부채](docs/architecture/technical-debt.md)에서 관리합니다.

## 주요 기능

- **조직과 사용자**: DNS로 domain 소유권을 검증하는 tenant 등록, tenant 사용자, workspace 생성
- **대화방**: 1:1 대화, 그룹 대화, 공개·비공개 채널, 참여와 나가기, 채널 삭제 예약
- **메시지**: 전송, 답장, 수정, 삭제, 중복 전송 방지, 읽음 처리와 읽지 않은 메시지 수, 멘션, 이모지 반응
- **실시간 전달**: 메시지, 반응, 멤버, 읽음, 입력 중 이벤트를 STOMP로 전달
- **인증과 권한**: 외부 IdP 또는 내부 발급 JWT, refresh token 회전, 역할 기반 권한(RBAC) 판정
- **채팅 화면**: 1:1 대화 생성, 대화방 목록과 마지막 메시지, 메시지 수정과 삭제, 프로필, 멘션, 이모지 반응, 로컬 tenant 생성과 token 발급

다음 기능은 아직 없습니다.

- 로그인 화면과 로그인 API
- workspace 멤버 추가와 역할 할당. 지금은 workspace를 만든 사용자만 그 채널에 참여할 수 있습니다.
- 그룹과 채널을 만들거나 답장하는 화면. 백엔드 API만 있습니다.

## 기술 스택

| 영역 | 사용 기술 |
| --- | --- |
| 백엔드 | Java 25, Gradle 9.9.4, Spring Boot 4.2.0, Spring Security, Spring WebSocket, Spring Data JPA |
| 프론트엔드 | Node.js 26, npm 11, React 19, TypeScript 6, Vite 8 |
| UI와 상태 관리 | shadcn/ui, Base UI, Tailwind CSS 4, React Router 8, Zustand |
| 저장소 | PostgreSQL, Redis, Flyway |
| 메시지 브로커 | RabbitMQ STOMP relay(`prod` profile), in-memory broker(로컬) |
| 관측 | Spring Boot Actuator, Micrometer, OpenTelemetry |
| 검증과 개발 도구 | JUnit, AssertJ, Mockito, Testcontainers, ArchUnit, ESLint, MSW |

## 프로젝트 구조

| 폴더 | 내용 |
| --- | --- |
| [`backend`](backend/README.md) | HTTP API와 WebSocket(STOMP) 서버. 실행·테스트 명령과 모듈 안내 |
| [`frontend`](frontend/README.md) | 채팅 화면. React, TypeScript, shadcn/ui |
| [`docs`](docs/README.md) | 설계와 API 문서 |

백엔드와 프론트엔드는 각 폴더에서 별도로 실행하고 빌드합니다. [CI](.github/workflows/ci.yml)는 백엔드 빌드·테스트와 프론트엔드 lint·빌드를 검사합니다.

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
