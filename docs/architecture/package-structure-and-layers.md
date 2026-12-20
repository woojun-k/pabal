# 모듈 구조와 의존 규칙

백엔드 모듈은 모두 `backend` 폴더에 있다. 이 문서의 경로와 명령은 그 폴더를 기준으로 한다.

## Context 모듈

tenant, user, workspace, messenger는 각각 같은 구성의 다섯 모듈로 나뉜다. 이름은 `pabal-{context}-{layer}` 형식이다.

| Layer | 하는 일 | 하지 않는 일 |
| --- | --- | --- |
| `domain` | 상태 전이, invariant, policy, domain event | `State`, `Persisted*`, HTTP, STOMP, JPA, Spring 사용 |
| `contract` | persistence 모델(`State`, `Persisted*`, mapper)과 realtime payload 정의 | 비즈니스 판단 |
| `application` | command/query handler, transaction 경계, outbound port, event listener | infrastructure 구현체나 JPA Entity 참조 |
| `api` | request와 인증 정보를 command/query로 변환하고 결과를 response로 변환 | 도메인 규칙 구현 |
| `infrastructure` | JPA, STOMP, WebSocket 인가, DNS, clock adapter, scheduler | 유스케이스 정책 결정 |

## 공통 모듈

| 모듈 | 책임 |
| --- | --- |
| `pabal-app` | 실행 애플리케이션. 모듈 조립, `application*.yaml`, Flyway migration을 소유한다 |
| `pabal-common` | 예외 base와 공통 error code, CQRS marker, event 발행 interface, `FineGrainedPermission`, `AuthorizationScope`, `UuidV7`, `Sha256` |
| `pabal-integration-contract` | context 간 계약 `TenantContract`, `UserContract`, `WorkspaceContract`, `MessengerContract`와 최소 DTO |
| `pabal-web` | `ApiError`, `GlobalExceptionHandler`, `SpringDomainEventPublisher` |
| `pabal-security` | JWT 검증과 발급, `PabalPrincipal`, refresh token의 저장과 재요청 cache, HTTP 보안 설정 |
| `pabal-authorization` | authority 정규화와 비교, DB 기반 RBAC 권한 조회와 cache |
| `pabal-infra-redis` | Redis client 의존성 |
| `pabal-persistence-support` | JPA base entity, UUID v7 generator, version 검증과 제약 위반 판별 |

`pabal-common`에는 여러 context가 함께 쓰고 특정 도메인의 의미가 없는 타입만 둔다. 다음은 넣지 않는다.

- Spring, JPA, Hibernate 구현. `pabal-web`이나 `pabal-persistence-support`에 둔다.
- context 간 계약. `pabal-integration-contract`에 둔다.
- 특정 context의 permission, DTO, 정책.

분리한 이유는 [ADR-0012](../adr/0012-split-jpa-persistence-support-from-common.md)와 [ADR-0015](../adr/0015-split-integration-contract-from-common.md)에 있다.

## 의존 규칙

아래 표에 없는 production 의존을 추가하면 빌드가 실패한다. 기준은 `build.gradle.kts`의 `allowedProjectDependencies`다.

| 모듈 | 의존할 수 있는 모듈 |
| --- | --- |
| `pabal-app` | `common`, `web`, `security`, `authorization`, `infra-redis`, 각 context의 `api`, `application`, `infrastructure` |
| `pabal-common`, `pabal-integration-contract`, `pabal-infra-redis` | 없음 |
| `pabal-web`, `pabal-persistence-support` | `common` |
| `pabal-authorization` | `common`, `infra-redis` |
| `pabal-security` | `common`, `authorization`, `infra-redis` |
| `{context}-domain` | `common` |
| `{context}-contract` | 자기 `domain` |
| `{context}-application` | 자기 `domain`, `contract`, 그리고 `common` |
| `{context}-api` | 자기 `application`, 그리고 `security`, `common` |
| `{context}-infrastructure` | 자기 `application`, `domain`, `contract`, 그리고 `persistence-support`, `common` |

추가로 허용하는 의존은 세 가지다.

- tenant, user, workspace의 `application`은 `integration-contract`를 쓴다.
- `messenger-infrastructure`는 `security`, `authorization`, `integration-contract`를 쓴다.
- `workspace-infrastructure`는 `security`, `authorization`을 쓴다.

## 자동 검증

`./gradlew check`와 CI의 `./gradlew build`가 다음을 검사한다.

- `checkProjectDependencyBoundaries`: 위 표의 Gradle 모듈 의존.
- `PabalArchitectureTest`(ArchUnit): layer 방향, domain의 프레임워크 사용, JPA 누출, repository port 위치, 공통 모듈의 context 참조, `pabal-security`의 Spring Messaging 참조, `ThreadLocal` 사용, [한 곳에서만 하는 저장](runtime-flow.md#한-곳에서만-하는-저장).
- `DependencyCycleTest`(ArchUnit): 운영 패키지와 최상위 클래스 사이의 순환. 중첩 클래스는 바깥 클래스와 함께 검사한다. Hibernate의 `UuidV7Generated`에서 `UuidV7IdGenerator`로 향하는 등록 참조만 예외로 둔다.

순환 검사만 실행하려면 `./gradlew :pabal-app:test --tests '*DependencyCycleTest'`를 사용한다. `RoomEventPayload`의 `sealed permits` 선언은 유지하며, ArchUnit의 의존 그래프에는 이 선언이 포함되지 않는다.

Java toolchain, Spring Boot BOM, Lombok, 테스트 설정은 `buildSrc`의 convention plugin이 관리한다. 라이브러리 모듈은 `pabal.java-library-conventions`를, `pabal-app`은 `pabal.java-conventions`를 적용한다.

## 설정 클래스의 위치

설정 클래스는 그 설정을 사용하는 모듈에 둔다.

| 설정 | 모듈 | 이유 |
| --- | --- | --- |
| `JwtSecurityProperties` | `pabal-security` | HTTP Resource Server와 JWT principal 변환이 사용한다 |
| `WebsocketEndpointProperties` | `pabal-security` | HTTP `SecurityFilterChain`이 WebSocket handshake path를 허용해야 한다 |
| `WebsocketRelayProperties`, `WebsocketRoomAccessProperties` | `pabal-messenger-infrastructure` | STOMP relay 접속과 room event 전달은 messenger realtime 구현의 세부사항이다 |

## 코드를 찾는 위치

| 찾는 것 | 시작할 위치 |
| --- | --- |
| 메시지와 답장 전송 | `MessageCommandController`, `MessageSender`, `MessageSendSupport` |
| 본문 이미지와 첨부파일 | 올리기는 `MessageUploadController`, 메시지에 연결하기는 `MessageAttachmentSupport`, 읽기는 `ReadMessageImageHandler`와 `ReadMessageFileHandler` |
| 대화방 접근 검증 | `ChatRoomAccessSupport`, `ChatRoomReadAccessSupport` |
| 초대 대상 검증 | `RoomParticipantPolicy`, `ContractRoomParticipantDirectoryAdapter` |
| 권한 판정 | `ChatRoomAuthorizationService`, `RbacPermissionAdapter`, `WorkspaceAuthorizationService`, `WorkspacePermissionAdapter` |
| STOMP 인증과 구독 인가 | `StompConnectAuthenticationInterceptor`, `RoomSubscriptionAuthorizationManager` |
| realtime 전송 | `MessageSentEventListener`, `StompChatRealtimeAdapter`, `RealtimeOutboxDispatcher` |
| tenant 등록 | `TenantRegistrationCommandController`, `TenantDomainVerificationPollScheduler` |
| repository port와 구현 | `application`의 `port.out.persistence`, `infrastructure`의 `persistence` |
