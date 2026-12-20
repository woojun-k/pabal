# Pabal Backend

조직별로 데이터를 격리하는 메신저 서버입니다. tenant, user, workspace, messenger를 Gradle 멀티모듈로 나누고 하나의 Spring Boot 애플리케이션으로 실행합니다. [프론트엔드](../frontend/README.md)는 HTTP API와 WebSocket(STOMP)으로 이 서버에 연결합니다.

## 개발 환경

JDK 25와 실행 중인 Docker, Docker Compose가 필요합니다. 빌드에는 저장소의 Gradle Wrapper를 사용하므로 Gradle을 따로 설치할 필요가 없습니다.

| 항목 | 설정 위치 |
| --- | --- |
| Java 25, Spring Boot 4.2.0과 라이브러리 | [gradle/libs.versions.toml](gradle/libs.versions.toml) |
| Gradle 9.9.4 | [gradle/wrapper/gradle-wrapper.properties](gradle/wrapper/gradle-wrapper.properties) |
| Java toolchain과 공통 빌드 설정 | [buildSrc](buildSrc) |
| PostgreSQL, Redis, OpenTelemetry Collector | [compose.local.yaml](compose.local.yaml) |

## 실행과 테스트

명령은 모두 `backend` 폴더에서 실행합니다. 환경 파일을 처음 준비하고 개발용 tenant와 user를 만드는 방법은 [로컬 개발](../docs/architecture/local-runtime.md)에 있습니다. 채팅 화면 연결 절차는 같은 문서의 [화면과 함께 실행](../docs/architecture/local-runtime.md#화면과-함께-실행)에 있습니다.

| 목적 | 명령 | 사전 준비 |
| --- | --- | --- |
| 로컬 서버 실행 | `./scripts/run-local.sh` | `.env.example`을 복사한 `.env.local`, 실행 중인 Docker |
| 전체 테스트 | `./scripts/run-test.sh` | `.env.example`을 복사한 `.env.test`, 실행 중인 Docker |
| CI와 같은 빌드·테스트 | `./gradlew build --no-daemon --stacktrace` | 실행 중인 Docker |
| Gradle 모듈 의존 검사 | `./gradlew checkProjectDependencyBoundaries` | JDK 25 |

환경 파일 예시는 [.env.example](.env.example)에 있습니다. 실행 스크립트는 각각 `.env.local`, `.env.test`를 읽습니다. Gradle 명령을 직접 실행하면 이 파일을 읽지 않습니다.

`local` profile은 기본적으로 `http://localhost:8080`에서 실행됩니다. Spring Boot가 Docker Compose로 PostgreSQL, Redis, OpenTelemetry Collector를 함께 시작하고 종료합니다. 데이터는 Docker volume에 남습니다. 포트 충돌과 컨테이너 재시작 방법은 [로컬 개발](../docs/architecture/local-runtime.md#빠른-시작)에 있습니다.

통합 테스트는 Testcontainers를 사용합니다. CI의 `build`는 테스트와 함께 모듈 경계, 아키텍처 규칙, Flyway migration을 검증합니다.

## 소스와 설정 위치

DDD, 헥사고날 아키텍처, CQRS를 바탕으로 구성했습니다. 각 도메인은 `domain`, `application`, `contract`, `api`, `infrastructure`로 나뉩니다. 모듈별 책임과 허용하는 의존 관계는 [모듈 구조와 의존 규칙](../docs/architecture/package-structure-and-layers.md)에 있습니다.

| 경로 | 내용 |
| --- | --- |
| `pabal-app` | 실행 애플리케이션과 모듈 조립 |
| `pabal-app/src/main/resources/application*.yaml` | 공통·로컬·운영 설정 |
| `pabal-app/src/main/resources/db/migration` | Flyway migration |
| `pabal-app/src/test/resources/application-test.yaml` | 테스트 설정 |
| `pabal-tenant-*` | 조직 등록과 활성화 |
| `pabal-user-*` | 조직에 속한 사용자 |
| `pabal-workspace-*` | workspace와 멤버 역할 |
| `pabal-messenger-*` | 대화방, 메시지, 실시간 전달 |
| `pabal-security`, `pabal-authorization` | 인증과 권한 |
| `pabal-integration-contract` | 도메인 간 조회와 [workspace 멤버의 채널 탈퇴](../docs/adr/0018-leave-channels-synchronously-when-workspace-member-is-removed.md) 계약 |
| `pabal-common`, `pabal-web`, `pabal-persistence-support`, `pabal-infra-redis` | 공통 타입과 기술 기반 |
| `scripts`, `docker` | 로컬·테스트 실행 스크립트와 컨테이너 설정 |

모듈 등록은 [settings.gradle.kts](settings.gradle.kts), 모듈 간 의존 검사는 [build.gradle.kts](build.gradle.kts)에서 관리합니다.

## API와 운영 문서

| 주제 | 문서 |
| --- | --- |
| HTTP 요청과 응답 | [HTTP API](../docs/use-cases/http-api-and-error-mapping.md) |
| 실시간 연결과 구독 | [STOMP 연동 가이드](../docs/realtime/stomp-guide.md) |
| JWT와 개발용 token | [인증과 JWT](../docs/security/jwt-claim-design.md) |
| 권한과 tenant 격리 | [권한 모델](../docs/security/authorization-governance.md) |
| 테스트 작성 기준 | [테스트 전략](../docs/testing/testing-strategy.md) |
| 운영 환경 변수와 상태 확인 | [관측과 운영 설정](../docs/architecture/observability-and-operations.md) |
| 설계 결정 | [ADR 목록](../docs/adr/README.md) |

전체 프로젝트 소개는 [루트 README](../README.md), 설계와 API 문서 목록은 [문서 안내](../docs/README.md)에 있습니다.
