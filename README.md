# Pabal Messenger

Pabal Messenger는 Java 25와 Spring Boot 4.2.0 기반의 멀티테넌트 메시징 백엔드입니다. 현재 코드는 DDD, 헥사고날 아키텍처, CQRS 스타일의 command/query 분리, JWT 인증, WebSocket/STOMP realtime 전달, PostgreSQL 기반 영속성 경계를 중심으로 구성되어 있습니다.

핵심 설계 방향은 도메인 모델을 HTTP, WebSocket, JPA 같은 기술 구현에서 분리하고, 계층 경계는 request/response DTO, command/query, domain snapshot, persistence `State`, `Persisted*` wrapper, realtime payload/envelope로 명시적으로 넘기는 것입니다.

## 현재 구현 범위

- 방 생성: direct, group, channel
- participant 검증: `RoomParticipantPolicy`가 direct/group은 tenant member, channel은 workspace member 여부를 `RoomParticipantDirectoryPort`로 확인
- direct 방 조회 또는 생성: 같은 tenant의 두 사용자 조합을 정렬한 unique mapping으로 중복 생성 방지
- group 방 이름: 요청 이름이 없으면 요청자와 참여자 UUID 앞 8자리 기반 fallback 이름 자동 생성
- channel 방 생성: application과 DB 모두 lower-case 기준으로 workspace별 채널명 unique 보장
- 방 참여/재참여/나가기: active membership과 last-read baseline 관리
- 채널 권한: RBAC role과 fine-grained permission 기반 channel 생성, 삭제 예약, 즉시 삭제 인가
- 메시지 전송/답장: 방 상태, active membership, reply target 검증 후 room-local sequence 할당
- 메시지 idempotency: `tenantId + chatRoomId + senderId + clientMessageId` 기준 선조회와 DB unique constraint로 중복 전송 방어
- 메시지 수정/삭제: active membership과 room 상태를 재검증하고 작성자 본인만 가능, 삭제 메시지는 재수정/재삭제 방지
- 읽음 처리: 메시지 sequence 기반 read cursor 전진, cursor가 실제로 전진할 때만 read event 발행
- 조회 API: 내 방 목록, 메시지 cursor page, 단건 메시지, unread count
- realtime: 메시지/멤버/읽음 이벤트를 transaction commit 이후 STOMP로 발행
- typing command: STOMP inbound command로 start/stop 발행
- 인증/인가: HTTP JWT Resource Server, STOMP CONNECT bearer token 인증, room topic subscribe 인가
- 개발 지원: local/test profile용 JWT 발급 endpoint, `.env.local`/`.env.test`, local Docker Compose, Flyway + PostgreSQL Testcontainers
- 공통 오류 응답: `ApiError` record, validation/security/domain/persistence 예외 매핑, trace id 포함

## 기술 스택

- Java 25
- Spring Boot 4.2.0
- Gradle Wrapper 9.9.4
- Spring Web MVC
- Spring WebSocket / STOMP
- Spring Security, OAuth2 Resource Server, Spring Security Messaging
- Spring Data JPA, Hibernate
- Flyway
- PostgreSQL runtime driver
- Redis dependency, Redis local Docker Compose service
- Spring Boot Actuator, OpenTelemetry starter
- JUnit 5, AssertJ, Mockito Java Agent, ArchUnit
- Testcontainers: PostgreSQL, generic container 기반 Redis 테스트 지원
- Lombok

## Gradle 멀티모듈 구조

루트 프로젝트명은 `pabal`이며, Gradle 멀티모듈 구조로 애플리케이션 실행 모듈, 공통/지원 모듈, bounded context별 레이어 모듈을 분리합니다.

| Module | 역할 |
| --- | --- |
| `pabal-app` | Spring Boot executable application, runtime 설정, Flyway migration, local/test profile 리소스 |
| `pabal-common` | 예외 코드, CQRS marker, domain event publisher abstraction, authorization/context contract, UUIDv7 utility |
| `pabal-web` | 공통 `ApiError`, `GlobalExceptionHandler`, Spring 기반 `SpringDomainEventPublisher` 구현 |
| `pabal-security` | HTTP JWT Resource Server 설정, JWT principal 변환, access/refresh token lifecycle, local/test token 발급, WebSocket endpoint property |
| `pabal-authorization` | Authority normalization/matching, RBAC permission 조회/cache, persisted authorization policy access |
| `pabal-infra-redis` | Redis starter dependency boundary for authorization cache and future module cache layers |
| `pabal-persistence-support` | JPA entity base field와 UUID v7 Hibernate generator |
| `pabal-tenant-domain` | Tenant 순수 도메인 모델, value object, domain exception |
| `pabal-tenant-application` | Tenant command/query handler, repository port, `TenantContract` 구현 |
| `pabal-tenant-contract` | Tenant persistence contract, state, persisted wrapper, mapper |
| `pabal-tenant-api` | Tenant HTTP controller, request/response DTO, API mapper |
| `pabal-tenant-infrastructure` | Tenant JPA adapter, repository adapter, system clock adapter |
| `pabal-workspace-domain` | Workspace 순수 도메인 모델, member/role/status invariant, domain exception |
| `pabal-workspace-application` | Workspace command/query handler, repository port, `WorkspaceContract` 구현 |
| `pabal-workspace-contract` | Workspace persistence contract, state, persisted wrapper, mapper |
| `pabal-workspace-api` | Workspace HTTP controller, request/response DTO, API mapper |
| `pabal-workspace-infrastructure` | Workspace JPA adapter, repository adapter, system clock adapter |
| `pabal-user-domain` | User 순수 도메인 모델, value object, domain exception |
| `pabal-user-application` | User command/query handler, repository port, `UserContract` 구현 |
| `pabal-user-contract` | User persistence contract, state, persisted wrapper, mapper |
| `pabal-user-api` | User HTTP controller, request/response DTO, API mapper |
| `pabal-user-infrastructure` | User JPA adapter, repository adapter, system clock adapter |
| `pabal-messenger-domain` | Messenger 순수 도메인 모델, value object, domain event, domain exception, policy |
| `pabal-messenger-application` | command/query handler, use case orchestration, transaction boundary, outbound port |
| `pabal-messenger-contract` | domain과 infrastructure 사이의 persistence/realtime contract, state, wrapper, payload, envelope |
| `pabal-messenger-api` | HTTP controller, STOMP inbound controller, request/response DTO, API mapper |
| `pabal-messenger-infrastructure` | JPA adapter, read/write repository adapter, STOMP adapter, WebSocket broker/security config, system clock adapter |

공통 빌드 설정은 `buildSrc`의 convention plugin이 담당합니다. 라이브러리 모듈은 `pabal.java-library-conventions`를, `pabal-app`은 `pabal.java-conventions`를 적용합니다.

- Java toolchain은 version catalog의 `java = 25`를 사용합니다.
- Spring Boot BOM은 `implementation`, `compileOnly`, `annotationProcessor`, test configuration에 공통 적용합니다.
- Lombok, JUnit Jupiter, AssertJ, JUnit Platform Launcher를 공통 테스트 기반으로 제공합니다.
- Mockito inline mock maker의 self-attach 경고를 피하기 위해 `mockitoAgent` configuration을 만들고 모든 `Test` task에 `-javaagent:{mockito-core.jar}`를 주입합니다.
- `JavaCompile`에는 `-parameters`를 추가해 Spring validation, reflection 기반 parameter name 해석을 안정화합니다.

모듈 경계는 두 겹으로 검증합니다. 루트 `build.gradle.kts`의 `checkProjectDependencyBoundaries` task가 Gradle project dependency를 allowlist 기준으로 검사하고(`check`에 포함), `pabal-app`의 ArchUnit test(`PabalArchitectureTest`)가 package 단위 레이어 규칙과 라이브러리 의존 금지(JPA 누출, spring-messaging, `ThreadLocal`)를 검사합니다.

## 아키텍처

기본 패키지는 `com.polarishb.pabal`입니다. 모듈별 대표 패키지 구조는 다음과 같습니다.

```text
pabal-app
└── com.polarishb.pabal
    └── PabalApplication

pabal-common
└── com.polarishb.pabal.common
    ├── authorization
    ├── contract
    ├── cqrs
    ├── event
    ├── exception
    └── util

pabal-web
└── com.polarishb.pabal.web
    ├── api
    └── event

pabal-security
└── com.polarishb.pabal.security
    ├── authentication
    ├── config
    ├── context
    ├── dev
    └── token

pabal-authorization
└── com.polarishb.pabal.authorization

pabal-infra-redis
└── Redis dependency boundary module

pabal-persistence-support
└── com.polarishb.pabal.persistence
    ├── entity.base
    └── jpa

pabal-tenant-domain / pabal-tenant-application / pabal-tenant-contract / pabal-tenant-api / pabal-tenant-infrastructure
└── com.polarishb.pabal.tenant
    ├── domain
    ├── application
    ├── contract
    ├── api
    └── infrastructure

pabal-workspace-domain / pabal-workspace-application / pabal-workspace-contract / pabal-workspace-api / pabal-workspace-infrastructure
└── com.polarishb.pabal.workspace
    ├── domain
    ├── application
    ├── contract
    ├── api
    └── infrastructure

pabal-user-domain / pabal-user-application / pabal-user-contract / pabal-user-api / pabal-user-infrastructure
└── com.polarishb.pabal.user
    ├── domain
    ├── application
    ├── contract
    ├── api
    └── infrastructure

pabal-messenger-domain
└── com.polarishb.pabal.messenger.domain
    ├── event
    ├── exception
    ├── model
    └── policy

pabal-messenger-application
└── com.polarishb.pabal.messenger.application
    ├── command
    ├── event
    ├── port
    ├── query
    └── service

pabal-messenger-contract
└── com.polarishb.pabal.messenger.contract
    ├── persistence
    └── realtime

pabal-messenger-api
└── com.polarishb.pabal.messenger.api
    ├── command
    └── query

pabal-messenger-infrastructure
└── com.polarishb.pabal.messenger.infrastructure
    ├── application
    ├── config
    ├── identity
    ├── persistence
    ├── realtime
    ├── security
    └── time
```

### Layer Rules

- `api`는 request/authentication/principal을 command/query로 매핑하고 handler에 위임합니다.
- `application`은 transaction boundary, use case orchestration, port 호출, after-commit event 발행을 담당합니다.
- `domain`은 business invariant와 state transition을 담당합니다.
- `contract`는 persistence/realtime boundary shape를 담습니다.
- `infrastructure`는 JPA, JDBC/JPA repository, STOMP, WebSocket security channel, clock 같은 기술 구현을 담당합니다.
- `web`은 공통 API 오류 응답과 Spring 기반 event publisher 구현을 담당합니다.
- `security`는 messenger 전용 모듈이 아니라 애플리케이션 공통 보안 모듈입니다.
- `common`은 특정 도메인에 종속되지 않는 공통 기반 코드만 둡니다.

일반 HTTP command 흐름:

```mermaid
flowchart LR
    A["Client Request"] --> B["Controller"]

    subgraph API["API Module"]
        B --> C["API Mapper"]
    end

    subgraph APP["Application Module"]
        C --> D["Command"]
        D --> E["Command Handler"]
        E --> F["Domain Event Publisher"]
    end

    subgraph DOMAIN["Domain Module"]
        E --> G["Domain Model"]
    end

    subgraph PORT["Application Port"]
        E --> H["Repository Port"]
    end

    subgraph CONTRACT["Contract Module"]
        H --> I["State / Persisted Wrapper"]
    end

    subgraph INFRA["Infrastructure Module"]
        I --> J["Persistence Adapter"]
        J --> K["Database"]
    end

    K --> L["Result"]
    L --> M["API Mapper"]
    M --> N["Response"]
```

일반 query 흐름:

```mermaid
flowchart LR
    A["Client Request"] --> B["Controller"]

    subgraph API["API Module"]
        B --> C["API Mapper"]
    end

    subgraph APP["Application Module"]
        C --> D["Query"]
        D --> E["Query Handler"]
    end

    subgraph PORT["Application Port"]
        E --> F["Read Repository Port"]
    end

    subgraph INFRA["Infrastructure Module"]
        F --> G["Read Adapter"]
        G --> H["Persistence Contract"]
    end

    H --> I["DTO / Response"]
```

Realtime 흐름:

```mermaid
flowchart LR
    A["Domain Event"] --> B["publishAfterCommit"]

    subgraph APP["Application Module"]
        B --> C["Application Event Listener"]
        C --> D["Realtime Port"]
        C --> E["RoomEventEnvelope / Payload"]
    end

    subgraph INFRA["Infrastructure Module"]
        E --> F["STOMP Adapter"]
        F --> G["STOMP Destination"]
    end

    G --> H["Realtime Client"]
```

## Configuration Ownership

설정 클래스의 위치는 “누가 그 설정을 소비하는가”를 기준으로 나눕니다.

| 설정 | 위치 | 이유 |
| --- | --- | --- |
| `JwtSecurityProperties` | `pabal-security / security.config` | HTTP Resource Server와 JWT principal 변환에서 사용 |
| `WebsocketEndpointProperties` | `pabal-security / security.config` | HTTP `SecurityFilterChain`이 WebSocket handshake path를 permit 처리해야 하므로 공통 보안 모듈에서 소유 |
| `WebsocketRelayProperties` | `pabal-messenger-infrastructure / messenger.infrastructure.config` | STOMP broker relay/simple broker 구성은 messenger realtime infrastructure 구현 세부사항이므로 infrastructure에서 소유 |

즉, endpoint path는 HTTP 보안 필터에서도 알아야 하므로 `security.config`에 있고, relay 접속 정보는 STOMP broker 설정 전용이므로 `messenger.infrastructure.config`에 있습니다.

## Persistence Boundary

이 저장소는 persistence에 세 가지 표현을 둡니다.

1. Domain model
   - 예: `Message`, `ChatRoom`, `ChatRoomMember`, `DirectChatMapping`
   - JPA/Spring/transport annotation을 두지 않습니다.
   - `create(...)`, `join(...)`, `reconstitute(...)`, `snapshot()` 같은 명시적 생성/복원 경로를 사용합니다.

2. Domain snapshot / persistence contract
   - 예: `MessageSnapshot`, `MessageState`, `PersistedMessage`, `MessagePersistenceMapper`
   - domain 상태와 DB metadata를 immutable record로 운반합니다.
   - application/domain과 infrastructure 사이의 persistence boundary입니다.

3. Infrastructure JPA entity
   - 예: `MessageEntity`, `ChatRoomEntity`, `ChatRoomMemberEntity`, `DirectChatMappingEntity`
   - JPA annotation, optimistic lock, index/unique constraint, mutable apply 로직을 포함합니다.
   - API, application, domain으로 직접 새지 않아야 합니다.

Repository는 aggregate-facing repository와 read/write repository로 나뉩니다.

- `MessageRepository`, `ChatRoomRepository`, `ChatRoomMemberRepository`, `DirectChatMappingRepository`: application이 사용하는 aggregate-facing port
- `*ReadRepository`, `*WriteRepository`: CQRS 스타일의 read/write adapter 분리
- `*RepositoryImpl`: read/write repository를 조합하는 infrastructure adapter
- `ChatRoomSequenceRepository`: 메시지 전송 시 room-local sequence를 DB update로 할당하고 last message snapshot을 갱신

DB 제약은 Flyway migration에서 관리합니다.

- 모든 주요 FK/unique 제약에는 `tenant_id`를 포함해 tenant 간 데이터 오염을 방지합니다.
- `message.reply_to_message_id`, `chat_room.last_message_id`, `chat_room_member.last_read_message_id`는 같은 tenant와 같은 room의 message만 참조할 수 있도록 composite FK를 사용합니다.
- channel 이름 unique index는 `tenant_id + workspace_id + lower(name)` 기준이며, 살아있는 channel만 대상으로 합니다.

ID는 infrastructure JPA entity에서 `pabal-persistence-support`의 `@UuidV7Generated`로 생성합니다. 기본 모드는 monotonic UUIDv7이며, Hibernate generator는 assigned identifier도 허용합니다.

## Domain Rules

- `ChatRoom`
  - `ACTIVE` 상태에서만 send/read/subscribe 허용
  - self-join은 `ACTIVE` public channel에만 허용
  - channel만 삭제 예약/즉시 삭제 가능
  - 삭제 예약 시 `PENDING_DELETION`, 즉시 삭제 시 `DELETED`와 `deletedAt`으로 전이
  - 기본 삭제 보존 기간은 30일

- `Message`
  - 본문은 non-blank, 최대 5000자
  - 전송/답장은 `MessageStatus.ACTIVE`
  - 수정 시 `EDITED`, 삭제 시 `DELETED`
  - 삭제된 메시지는 수정/삭제 불가

- `ChatRoomMember`
  - `leftAt == null`이면 active member
  - 재참여 시 `leftAt`, read cursor를 초기화하고 현재 room sequence를 baseline으로 사용
  - read cursor는 더 낮은 sequence로 되돌리지 않음

- `DirectChatMapping`
  - direct room은 서로 다른 두 사용자 간에만 생성 가능
  - 사용자 UUID를 정렬해 `userIdMin/userIdMax`로 저장하고 unique constraint로 중복 방지

- `RoomName`
  - channel 이름은 필수이며 한글, 영문, 숫자, 언더스코어, 하이픈만 허용
  - group/direct 이름은 optional이며 최대 50자
  - group 이름 미지정 시 requester와 participants를 중복 제거/정렬한 뒤 UUID 앞 8자리 fallback으로 생성

## HTTP API

대부분의 `/api/**` 요청은 JWT bearer token 인증이 필요합니다. 예외는 tenant onboarding용 `/api/v1/tenant-registrations/**`와 refresh token 자체를 credential로 받는 `/api/v1/auth/tokens/refresh`, `/api/v1/auth/tokens/revoke`입니다. 인증된 요청의 JWT는 `PabalPrincipal`로 변환되며 command/query에는 `tenantId`, `userId`가 명시적으로 들어갑니다.

### Chat API

Base path: `/api/v1`

| Method | Path | 설명 | Response |
| --- | --- | --- | --- |
| `POST` | `/chat-rooms/{chatRoomId}/messages` | 메시지 전송 | `SendMessageResponse` |
| `POST` | `/chat-rooms/{chatRoomId}/messages/{replyToMessageId}/replies` | 답장 전송 | `SendMessageResponse` |
| `PATCH` | `/chat-rooms/{chatRoomId}/messages/{messageId}` | 메시지 수정 | `EditMessageResponse` |
| `DELETE` | `/chat-rooms/{chatRoomId}/messages/{messageId}` | 메시지 삭제 | `DeleteMessageResponse` |
| `PUT` | `/chat-rooms/{chatRoomId}/read-state` | 메시지 읽음 처리 | `204 No Content` |
| `PUT` | `/chat-rooms/{chatRoomId}/members/me` | 방 참여 또는 재참여 | `204 No Content` |
| `DELETE` | `/chat-rooms/{chatRoomId}/members/me` | 방 나가기 | `204 No Content` |
| `POST` | `/chat-rooms/groups` | 그룹방 생성 | `CreateRoomResponse` |
| `POST` | `/chat-rooms/channels` | 채널방 생성 | `CreateRoomResponse` |
| `PUT` | `/chat-rooms/{chatRoomId}/deletion-schedule` | 채널 삭제 예약 | `204 No Content` |
| `DELETE` | `/chat-rooms/{chatRoomId}` | 삭제 예약된 채널 즉시 삭제 | `204 No Content` |
| `POST` | `/chat-rooms/direct` | 1:1 방 조회 또는 생성 | `GetOrCreateDirectRoomResponse` |
| `GET` | `/chat-rooms` | 내 active membership 방 목록 조회 | `RoomResponse[]` |
| `GET` | `/chat-rooms/{chatRoomId}/messages?cursor={sequence}&size={1..100}` | 메시지 cursor page 조회 | `MessagePageResponse` |
| `GET` | `/chat-rooms/{chatRoomId}/messages/{messageId}` | 메시지 단건 조회 | `MessageResponse` |
| `GET` | `/chat-rooms/{chatRoomId}/unread-count` | unread count 조회 | `UnreadCountResponse` |

주요 request body:

```json
{
  "clientMessageId": "018f0000-0000-7000-8000-000000000001",
  "content": "hello"
}
```

```json
{
  "participantIds": ["018f0000-0000-7000-8000-000000000002"],
  "roomName": "project room"
}
```

```json
{
  "workspaceId": "018f0000-0000-7000-8000-000000000010",
  "channelName": "general",
  "isPrivate": false,
  "description": "team channel",
  "participantIds": []
}
```

`SendMessageResponse`는 다음 형태입니다.

```json
{
  "messageId": "018f0000-0000-7000-8000-000000000100",
  "sequence": 42,
  "clientMessageId": "018f0000-0000-7000-8000-000000000001",
  "createdAt": "2026-04-23T00:00:00Z",
  "duplicated": false
}
```

메시지 목록 조회는 sequence 내림차순으로 `size + 1`개를 읽은 뒤 응답은 오래된 메시지부터 정렬해 반환합니다. `cursor`가 없으면 최신 페이지를 읽고, `nextCursor`는 다음 페이지 요청 시 사용할 마지막 sequence입니다. 기본 `size`는 50이고 허용 범위는 1에서 100입니다.

방 목록은 마지막 메시지 시간이 최신인 순서로 정렬하고, 마지막 메시지가 없으면 참여 시간이 최신인 순서로 정렬합니다.

## WebSocket / STOMP

기본 endpoint는 `/websocket`이며, SockJS가 활성화되어 있습니다. application destination prefix는 `/app`입니다.

테스트 profile에서는 endpoint가 `/ws`로 오버라이드됩니다.

STOMP `CONNECT`는 native header의 `Authorization: Bearer {token}` 또는 `access_token` 값을 사용합니다. 인증된 principal의 tenant와 request payload 또는 subscription destination의 tenant가 다르면 거부됩니다.

Inbound command:

| Destination | Payload |
| --- | --- |
| `/app/chat.message.send` | `{ "tenantId": "...", "chatRoomId": "...", "clientMessageId": "...", "content": "hello" }` |
| `/app/chat.message.edit` | `{ "tenantId": "...", "chatRoomId": "...", "messageId": "...", "newContent": "edited" }` |
| `/app/chat.message.delete` | `{ "tenantId": "...", "chatRoomId": "...", "messageId": "..." }` |
| `/app/chat.typing.start` | `{ "tenantId": "...", "chatRoomId": "..." }` |
| `/app/chat.typing.stop` | `{ "tenantId": "...", "chatRoomId": "..." }` |

Subscriptions:

| Destination | 설명 |
| --- | --- |
| `/topic/tenants/{tenantId}/chat-rooms/{chatRoomId}/events` | `RoomEventEnvelope` room event |
| `/topic/tenants/{tenantId}/chat-rooms/{chatRoomId}/typing` | typing event |
| `/user/queue/chat.control` | subscription revocation 같은 user control event |

Room topic 구독은 `RoomSubscriptionAuthorizationManager`가 다음 조건을 확인합니다.

- STOMP principal 인증 여부
- destination tenant와 JWT tenant 일치 여부
- room 존재 여부와 `canSubscribe()` 상태
- active membership과 참여 자격(active tenant user, channel이면 active workspace member) 여부

구독 이후 탈퇴하거나 비활성화된 사용자에게는 `RoomDeliveryInterceptor`가 room event 전달을 중단합니다.

발행되는 room event type:

- `MESSAGE_SENT`
- `MESSAGE_EDITED`
- `MESSAGE_DELETED`
- `MESSAGE_READ`
- `MEMBER_JOINED`
- `MEMBER_LEFT`

`RoomEventEnvelope`는 클라이언트 reconciliation을 위해 `eventId`, `schemaVersion`, `tenantId`, `chatRoomId`, room-local `sequence`, `occurredAt`을 포함합니다. message/member/read payload에도 같은 `sequence`가 포함됩니다.

```json
{
  "eventId": "018f0000-0000-7000-8000-000000000900",
  "schemaVersion": 1,
  "type": "MESSAGE_SENT",
  "tenantId": "018f0000-0000-7000-8000-000000000100",
  "chatRoomId": "018f0000-0000-7000-8000-000000000300",
  "sequence": 42,
  "aggregateVersion": 7,
  "occurredAt": "2026-04-23T00:00:00Z",
  "payload": {
    "messageId": "018f0000-0000-7000-8000-000000000100",
    "chatRoomId": "018f0000-0000-7000-8000-000000000300",
    "sequence": 42,
    "senderId": "018f0000-0000-7000-8000-000000000001",
    "clientMessageId": "018f0000-0000-7000-8000-000000000001",
    "content": "hello",
    "createdAt": "2026-04-23T00:00:00Z"
  }
}
```

멤버가 방을 나가면 room event와 함께 해당 사용자에게 `/user/queue/chat.control`로 `RoomSubscriptionRevokedRealtimePayload`가 발행됩니다.

## 보안

HTTP 보안은 stateless JWT Resource Server입니다.

- `/actuator/health`: permit all
- WebSocket endpoint: HTTP handshake permit all, STOMP `CONNECT`에서 token 인증
- `/api/v1/tenant-registrations/**`: permit all, tenant onboarding용
- `/api/v1/auth/tokens/refresh`, `/api/v1/auth/tokens/revoke`: Pabal-managed issuance가 켜졌을 때(`local` 또는 `internal-issuer.enabled=true`)만 등록·permit all, refresh token 자체 검증
- `/dev/**`: local/test profile이면서 issuance가 켜졌을 때만 permit all, 개발용
- 그 외 모든 요청: authenticated

JWT 설정은 다음 값을 사용합니다.

- `pabal.security.jwt.issuer-uri`
- `pabal.security.jwt.audience`
- `pabal.security.jwt.user-id-claim`
- `pabal.security.jwt.tenant-id-claim`
- `pabal.security.jwt.principal-claim`
- `pabal.security.jwt.clock-skew`
- `pabal.security.jwt.access-token-min-ttl`: 기본 60분
- `pabal.security.jwt.access-token-max-ttl`: 기본 90분
- `pabal.security.jwt.refresh-token-ttl`: 기본 7일
- `pabal.security.jwt.internal-issuer.enabled`: `test`/`prod` 공통 issuer 분기. `true`이면 Pabal internal issuer, `false`이면 external IdP resource server (test 기본 `true`, prod 기본 `false`)
- `pabal.security.jwt.internal-issuer.signing-key-id`, `signing-material`, `previous-verification-keys`: internal issuer HS256 key와 rotation용 verification key. material이 32 bytes 미만이거나 잘못되면 startup 실패
- `pabal.security.jwt.local-secret`: `local` profile 전용. 값이 비어 있거나 기존 예시 placeholder이면 process 내 random key로 대체

`local` profile에서는 HS256 local secret 기반 `JwtDecoder`/`JwtEncoder`를 사용합니다. `test` profile은 `prod`와 같은 issuer 분기와 검증 규칙을 사용하며, 기본값인 internal issuer mode로 동작합니다. 두 profile 모두 `/dev/token`으로 개발용 access token을 발급할 수 있습니다. 이 endpoint는 refresh token row를 DB에 저장하지 않습니다. `role`, `scope`, `permission` query parameter로 RBAC 테스트용 authority도 넣을 수 있습니다. 운영 권한 조합은 `rbac_permission`, `rbac_role`, `rbac_role_permission`, `rbac_user_role` 기반 DB RBAC store에서 해석합니다.

Refresh token endpoint:

- `POST /api/v1/auth/tokens/refresh`: opaque refresh token을 검증하고 새 access/refresh token pair로 rotate
- `POST /api/v1/auth/tokens/revoke`: refresh token revoke

Refresh token 원문은 DB에 저장하지 않고 `security_refresh_token.token_hash`로만 저장합니다.

## 오류 응답과 로깅

HTTP 오류는 공통 `ApiError` 형태로 응답합니다.

```json
{
  "timestamp": "2026-04-23T00:00:00Z",
  "status": 400,
  "code": "CMN002",
  "message": "잘못된 입력입니다",
  "path": "/api/v1/chat-rooms/groups",
  "traceId": "...",
  "details": [
    {
      "field": "participantIds",
      "reason": "must not be null"
    }
  ]
}
```

- validation 오류는 `details`를 포함할 수 있습니다.
- domain 예외는 `MessengerErrorCode`의 `MSG...` 코드로 매핑됩니다.
- `AccessDeniedException`은 `403 Forbidden`으로 응답합니다.
- optimistic lock과 `DataIntegrityViolationException`은 `409 Conflict`로 응답합니다.
- 5xx 오류는 클라이언트에는 공통 메시지만 반환하고, 서버 로그에는 stack trace와 내부 메시지를 기록합니다.
- trace id는 OpenTelemetry `Span.current()`가 유효하면 span trace id를 사용하고, 없으면 MDC의 `traceId`를 사용합니다.

## 실행

JDK 25가 필요합니다.

테스트:

```bash
./scripts/run-test.sh
```

로컬 실행:

```bash
./scripts/run-local.sh
```

`local` profile은 Spring Boot Docker Compose 연동으로 `compose.local.yaml`의 PostgreSQL 18.3, Redis 8.6, OpenTelemetry Collector 컨테이너를 사용합니다. Docker가 실행 중이어야 합니다.

실행 전 `.env.example`을 참고해서 `.env.local`, `.env.test`를 준비합니다.

- `scripts/run-local.sh`: `.env.local`을 로드하고 local JWT secret이 없으면 random 값을 생성한 뒤 `local` profile로 애플리케이션 실행
- `scripts/run-test.sh`: `.env.test`를 로드하고 test internal issuer signing material이 없으면 random 값을 생성한 뒤 테스트 실행
- 테스트는 H2를 사용하지 않고 Flyway migration을 그대로 적용한 PostgreSQL Testcontainers 기준으로 검증

`.env.example`의 `PABAL_JWT_LOCAL_SECRET`, `PABAL_TEST_JWT_INTERNAL_ISSUER_SIGNING_MATERIAL`은 의도적으로 비워 둔 예시입니다. 재시작 후에도 기존 local/test token을 유지해야 할 때만 `openssl rand -hex 32`로 생성한 고유 값을 `.env.local` 또는 `.env.test`에 저장합니다.

local/test profile에서는 개발용 JWT를 발급할 수 있습니다.

```bash
curl "http://localhost:8080/dev/token?userId=018f0000-0000-7000-8000-000000000001&tenantId=018f0000-0000-7000-8000-000000000100"
```

응답의 `accessToken`을 HTTP API 호출 시 bearer token으로 사용합니다.

```bash
curl \
  -X POST \
  -H "Content-Type: application/json" \
  -d "{\"refreshToken\":\"${REFRESH_TOKEN}\"}" \
  "http://localhost:8080/api/v1/auth/tokens/refresh"
```

```bash
curl \
  -H "Authorization: Bearer ${ACCESS_TOKEN}" \
  "http://localhost:8080/api/v1/chat-rooms"
```

STOMP `CONNECT` 예시 header:

```text
Authorization: Bearer ${ACCESS_TOKEN}
```

## 설정 파일

기본 설정 파일은 `pabal-app` 모듈에 있습니다.

- `pabal-app/src/main/resources/application.yaml`
- `pabal-app/src/main/resources/application-local.yaml`
- `pabal-app/src/test/resources/application-test.yaml`

로컬 실행은 `.env.local`, 테스트 실행은 `.env.test`를 사용합니다. 공통 예시는 `.env.example`에 있습니다.

주요 local 환경 변수:

- `PABAL_POSTGRES_DB`
- `PABAL_POSTGRES_USER`
- `PABAL_POSTGRES_PASSWORD`
- `PABAL_POSTGRES_PORT`
- `PABAL_REDIS_PORT`
- `PABAL_JWT_LOCAL_SECRET` (없으면 process 내 random key 사용)
- `PABAL_OTEL_HTTP_PORT`
- `PABAL_OTEL_GRPC_PORT`

`application-test.yaml`은 다음 계열 값을 환경 변수로 오버라이드할 수 있습니다.

- `PABAL_TEST_OAUTH2_*`
- `PABAL_TEST_REDIS_*`
- `PABAL_TEST_JWT_*`
- `PABAL_TEST_STOMP_*`

운영 계열 profile에서는 최소한 다음 값이 필요합니다.

- `ISSUER_URI`
- `pabal.security.jwt.audience`
- `pabal.security.jwt.user-id-claim`
- `pabal.security.jwt.tenant-id-claim`
- `pabal.security.jwt.principal-claim`

STOMP broker relay를 활성화할 경우 다음 환경 변수도 설정해야 합니다.

- `STOMP_CLIENT_LOGIN`
- `STOMP_CLIENT_PASSCODE`
- `STOMP_SYSTEM_LOGIN`
- `STOMP_SYSTEM_PASSCODE`

`pabal.websocket.relay.enabled=false`이면 simple broker를 사용합니다.

## 테스트 구성

현재 테스트는 다음 레이어를 중심으로 구성되어 있습니다.

- domain model invariant test
- domain value object/policy test
- application command/query handler test
- application service test
- application event listener test
- HTTP command controller test
- STOMP realtime adapter test
- persistence write adapter test
- JWT authentication token test
- global exception handler test
- Spring domain event publisher integration test
- architecture 경계 test (ArchUnit package 규칙 + Gradle project dependency boundary check)

테스트 프로필은 Flyway 스키마를 기준으로 PostgreSQL Testcontainers를 사용합니다. Redis가 필요한 테스트는 generic container 기반 Redis 테스트 지원 클래스를 사용합니다.

Mockito inline mock maker는 Gradle test task의 Java agent로 명시 주입합니다. 따라서 최신 JDK에서 발생하는 Mockito self-attach 경고를 피하는 구성을 전제로 합니다.

## 운영 전 보완 필요 항목

현재 구조는 계층 분리를 기준으로 정리되어 있지만, 운영 투입 전에는 다음 항목을 우선 확인해야 합니다.

- persistence unique violation 번역을 constraint metadata 기반으로 더 견고하게 정리
- collection을 포함하는 command/query/result record의 defensive copy 일관화
- validation/security/JWT 예외의 공통 `ApiError` 매핑 추가 검증
- WebSocket typing request validation과 rate limiting 강화
- realtime event 유실 방지를 위한 outbox/retry/DLQ 검토 (event streaming 도입 시 Kafka 등 broker 선정 포함, 미사용 Kafka 의존은 제거된 상태)
- 운영용 security filter에서 dev endpoint 노출 여부 재점검
- STOMP broker relay 운영 시 RabbitMQ/외부 broker 설정과 장애 복구 전략 검증

## License

This project is licensed under the Apache License 2.0.

Note: revisions published before this change were released under the MIT License.
