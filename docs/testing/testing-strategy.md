---
tags:
  - pabal
  - testing
  - strategy
---

# Pabal 테스트 전략

> 상위 문서: [Pabal 상세 설계 허브](../design/design-hub.md)
> 관련 문서: [Pabal 테스트 케이스 카탈로그](test-case-catalog.md), [Pabal 에러 코드와 예외 매핑표](../use-cases/error-code-exception-mapping.md), [Pabal Authorization Governance와 RBAC Permission 모델](../security/authorization-governance.md), [Pabal 인가 경계와 멀티테넌시 체크포인트](../security/authorization-and-multitenancy.md), [Pabal 멀티모듈 전환 전략](../architecture/multi-module-transition.md), [Pabal 로컬 개발과 런타임 구성](../architecture/local-runtime.md), [Pabal 데이터베이스 스키마와 제약](../architecture/database-schema-and-constraints.md), [Pabal 이벤트 발행과 트랜잭션 경계](../architecture/event-and-transaction-boundary.md)

## 개요

현재 테스트는 멀티모듈 구조에 맞춰 `pabal-common`, `pabal-integration-contract`, `pabal-web`, `pabal-security`, `pabal-authorization`, `pabal-infra-redis`, `pabal-persistence-support`, `pabal-tenant-*`, `pabal-workspace-*`, `pabal-user-*`, `pabal-messenger-*`, `pabal-app`로 분산되어 있다.

## 실행 환경

Layer: Testing / App

- 전체 테스트 실행: `scripts/run-test.sh`
- 환경 파일: `.env.test`
- Gradle 명령: `./gradlew test`
- test profile resource: `pabal-app/src/test/resources/application-test.yaml`
- test WebSocket endpoint: `/ws`
- PostgreSQL Testcontainers image: `postgres:18.3`
- Redis Testcontainers image: `redis:8.6-alpine`

로컬 실행과 test profile 차이는 [Pabal 로컬 개발과 런타임 구성](../architecture/local-runtime.md)을 기준으로 본다.

## 현재 테스트 파일 맵

### Common / Web / App support

- `pabal-web/src/test/java/com/polarishb/pabal/web/api/GlobalExceptionHandlerTest.java`
- `pabal-app/src/test/java/com/polarishb/pabal/web/event/SpringDomainEventPublisherIntegrationTest.java`
- `pabal-app/src/test/java/com/polarishb/pabal/support/AbstractPostgresIntegrationTest.java`
- `pabal-app/src/test/java/com/polarishb/pabal/support/AbstractRedisIntegrationTest.java`

### Security

- `pabal-security/src/test/java/com/polarishb/pabal/security/authentication/PabalJwtAuthenticationTokenTest.java`
- `pabal-security/src/test/java/com/polarishb/pabal/security/authentication/PabalJwtAuthenticationConverterTest.java`
- `pabal-authorization/src/test/java/com/polarishb/pabal/authorization/PermissionAuthorityMatcherTest.java`
- `pabal-security/src/test/java/com/polarishb/pabal/security/config/JwtIssuerModeContractTest.java`
- `pabal-security/src/test/java/com/polarishb/pabal/security/token/RefreshTokenServiceTest.java`
- `pabal-security/src/test/java/com/polarishb/pabal/security/token/RefreshTokenFamilyRevocationTransactionTest.java`
- `pabal-app/src/test/java/com/polarishb/pabal/security/RefreshTokenIssuerIntegrationTest.java`
- `pabal-security/src/test/java/com/polarishb/pabal/security/context/SecurityContextCurrentAuthenticationProviderTest.java`

### User

- `pabal-user-domain/src/test/java/.../UserTest.java`
- `pabal-user-domain/src/test/java/.../UserNameTest.java`
- `pabal-user-application/src/test/java/.../CreateUserCommandHandlerTest.java`
- `pabal-user-application/src/test/java/.../UserContractServiceTest.java`
- `pabal-user-infrastructure/src/test/java/.../UserRepositoryImplTest.java`
- `pabal-app/src/test/java/com/polarishb/pabal/user/integration/UserMessengerIntegrationTest.java`

### Tenant

- `pabal-tenant-application/src/test/java/.../CreateTenantCommandHandlerTest.java`
- `pabal-tenant-infrastructure/src/test/java/.../TenantRepositoryImplTest.java`

### Workspace

- `pabal-workspace-domain/src/test/java/.../WorkspaceTest.java`
- `pabal-workspace-domain/src/test/java/.../WorkspaceMemberTest.java`
- `pabal-workspace-domain/src/test/java/.../WorkspaceMemberChangeRoleTest.java`
- `pabal-workspace-domain/src/test/java/.../WorkspaceMemberSnapshotTest.java`
- `pabal-workspace-domain/src/test/java/.../WorkspaceDomainArchitectureTest.java`
- `pabal-workspace-application/src/test/java/.../CreateWorkspaceCommandHandlerTest.java`
- `pabal-workspace-infrastructure/src/test/java/.../WorkspaceRepositoryImplTest.java`
- `pabal-workspace-infrastructure/src/test/java/.../WorkspaceMemberRepositoryImplTest.java`

### Domain

- `ChatRoomTest`
- `ChatRoomMemberTest`
- `MessageTest`
- `DirectChatMappingTest`
- `ChannelNameTest`
- `ChannelSettingsTest`
- `MessageContentTest`
- `OptionalNameTest`
- `RoomNameTest`
- `RoomNameFormatterTest`
- `RoomMembershipPolicyTest`

### Application

- `SendMessageCommandHandlerTest`
- `SendReplyCommandHandlerTest`
- `MarkReadCommandHandlerTest`
- `CreateGroupRoomCommandHandlerTest`
- `GetOrCreateDirectRoomCommandHandlerTest`
- `JoinRoomCommandHandlerTest`
- `CreateChannelRoomCommandHandlerTest`
- `EditMessageCommandHandlerTest`
- `DeleteMessageCommandHandlerTest`
- `ChatRoomAuthorizationServiceTest`
- `DirectRoomCreationServiceTest`
- `ListRoomsHandlerTest`
- `ReadMessageHandlerTest`
- `GetUnreadCountHandlerTest`
- `MemberLeftEventListenerTest`

### API / Infrastructure

- `ChatCommandControllerTest`
- `ChatQueryControllerTest`
- `MessageWriteRepositoryImplTest`
- `DirectChatMappingWriteRepositoryImplTest`
- `RbacPermissionAdapterTest`
- `StompChatRealtimeAdapterTest`
- `StompAuthenticationTokenTest`
- `StompConnectAuthenticationInterceptorTest`
- `RoomSubscriptionAuthorizationManagerTest`
- `PabalApplicationTests`

### Architecture

- `pabal-app/src/test/java/com/polarishb/pabal/architecture/PabalArchitectureTest.java`: ArchUnit package 규칙(레이어 방향, JPA 누출, `pabal-persistence-support` 의존, spring-messaging, `ThreadLocal` 금지)
- 루트 `build.gradle.kts`의 `checkProjectDependencyBoundaries`: Gradle project dependency allowlist 검사(`check`에 포함)

## 추천 테스트 피라미드

1. Domain unit test
2. Application handler test
3. API controller slice/contract test
4. Infrastructure persistence/realtime adapter test
5. App integration test

## 레이어별 책임

### Domain Test

Layer: Domain

- entity/VO invariant
- 상태 전이
- 예외 발생 조건
- persistence 또는 Spring 없이 테스트
- workspace member leave/changeRole처럼 application이 evidence를 제공하고 domain이 상태 전이만 판단하는 규칙을 repository 없이 테스트
- domain model은 transition time을 caller parameter로 받고 `Instant.now()`를 직접 호출하지 않는지 보호

### Application Test

Layer: Application

- command/query orchestration
- repository port interaction
- transaction/event publication intent
- tenant/member access support 사용 여부
- permission port 호출과 권한 거부 예외

### API Test

Layer: API

- request validation
- authentication principal mapping
- command/query mapper 호출
- response shape
- error mapping
- `/api/v1` resource path와 `sequence` response contract

### Infrastructure Test

Layer: Infrastructure

- JPA Entity ↔ State 변환
- unique constraint translation
- optimistic locking
- native query와 tenant filter
- STOMP destination 전송
- security context adapter와 RBAC authority/DB permission mapping
- JWT role, persisted RBAC permission, scoped permission, module-owned role source mapping
- JWT issuer mode split, asserted identically for `test` and `prod`: external IdP mode validates IdP tokens with no Pabal-managed issuance beans/endpoints/permitAll and fails fast on unreachable issuer; internal issuer mode has matching `kid`-aware `JwtEncoder`/`JwtDecoder` with key rotation, and invalid signing material fails fast
- refresh token family revocation commits in a separate transaction after the refresh transaction has rolled back (fake transaction manager + Postgres integration test)
- refresh token rotation, revoke, short access token TTL

### Integration Test

Layer: App

- Spring Boot context
- Flyway migration
- after-commit event publish
- security/resource wiring
- Testcontainers service connection

## DB/Persistence 테스트 기준

Layer: Infrastructure / App

- Flyway migration이 모든 test DB에 적용되는지 확인한다.
- `ddl-auto: validate` 실패가 schema drift를 드러내도록 둔다.
- message content 1~5000 정책은 API/domain/DB 회귀 테스트로 보호한다.
- unique constraint 기반 idempotency는 application 선조회와 DB conflict translation을 모두 검증한다.
- tenant 조건이 포함된 FK/unique/read query를 우선 검증한다.
- `workspace_member`는 tenant + workspace 복합 FK와 tenant/workspace/user unique 제약을 실제 PostgreSQL slice test로 검증한다.
- `WorkspaceRepositoryImpl.update`와 `WorkspaceMemberRepositoryImpl.update`는 tenant-qualified lookup, baseline `state.version()` 기반 optimistic locking, missing/wrong-tenant row no-insert 실패, mutable field apply mapping을 실제 PostgreSQL slice test로 검증한다.
- `WorkspaceMemberRepositoryImplTest`는 leave update 후 `existsActiveMember`, `findActiveRole`, `findActiveUserIds`가 `LEFT` member를 active로 보지 않는지 함께 검증한다.

관련 schema 설명은 [Pabal 데이터베이스 스키마와 제약](../architecture/database-schema-and-constraints.md)에서 본다.

## 이벤트/Realtime 테스트 기준

Layer: Common / Application / Infrastructure

- `publishAfterCommit`은 실제 transaction 안에서만 호출 가능해야 한다.
- commit 이후 listener가 실행되는지 검증한다.
- listener는 contract payload와 `RoomEventEnvelope`를 만든다.
- STOMP adapter는 `ChatRealtimeDestinations` 기준 destination으로 전송한다.
- CONNECT 인증과 SUBSCRIBE 인가는 분리해서 테스트한다.
- STOMP message send MVP는 connect/subscribe/send/receive를 실제 WebSocket endpoint(`/ws`)로 검증한다.
- `/user` destination routing은 `StompAuthenticationToken`과 `RealtimePrincipal.destinationUserName` 규칙을 검증한다.

이벤트 경계는 [Pabal 이벤트 발행과 트랜잭션 경계](../architecture/event-and-transaction-boundary.md)를 기준으로 본다.

## User-Messenger 통합 테스트 기준

Layer: App / Application / Infrastructure

- tenant 생성은 `pabal_tenant` migration과 JPA mapping을 함께 검증한다.
- user 생성/조회는 `tenant_user` migration과 JPA mapping을 함께 검증한다.
- workspace 생성/조회는 `workspace`, `workspace_member` migration과 JPA mapping을 함께 검증한다.
- `TenantContractService`는 active tenant 조회 contract를 보장한다.
- `UserContractService`는 active tenant user 조회 contract를 보장한다.
- `WorkspaceContractService`는 active workspace member 조회 contract를 보장한다.
- `WorkspaceContractService`는 active workspace member role 조회 contract를 보장한다.
- messenger participant validation은 user module의 active tenant user를 `UserContract`로 조회하는 통합 테스트를 둔다.
- messenger workspace participant validation은 workspace module의 active workspace member를 `WorkspaceContract`로 조회하는 통합 테스트를 둔다.
- messenger authorization adapter는 workspace module의 active workspace owner/admin role을 `WorkspaceContract`로 조회해 permission grant로 변환한다.
- messenger application은 tenant/user/workspace repository나 JPA entity에 직접 의존하지 않는다.

## 현재 기준 우선 보강 포인트

Status: Proposed

- WebSocket CONNECT invalid token(만료 외 서명/형식 오류) 실패 테스트
- `RoomSubscriptionAuthorizationManager` inactive(LEFT) member subscribe 실패 테스트
- `StompMessageAuthorizationConfig`의 `/app/**` authenticated only, unknown MESSAGE/SUBSCRIBE deny 테스트
- message content 5000자 정책의 DB constraint(`chk_message_content_length`) 회귀 테스트 (domain 경계는 `MessageContentTest`가 고정)
- private channel invite/admin approval flow test once that flow is implemented
- PostgreSQL 통합 테스트에서 channel immediate delete와 `deleted_at` consistency 고정
