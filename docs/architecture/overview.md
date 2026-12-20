# 아키텍처 개요

Pabal의 백엔드는 하나의 애플리케이션(`pabal-app`)으로 배포하는 멀티모듈 모놀리스다. bounded context마다 모듈을 나누고, 각 context는 DDD, 헥사고날 아키텍처, CQRS 경계를 따른다. 이 구조를 선택한 이유는 [ADR-0002](../adr/0002-use-modular-monolith-before-msa.md)와 [ADR-0003](../adr/0003-adopt-ddd-hexagonal-cqrs-boundaries.md)에 있다. [프론트엔드](../../frontend/README.md)는 별도의 Vite 프로젝트이며 HTTP와 STOMP로 백엔드에 연결한다.

## Bounded context

| Context | 소유하는 데이터 | 다른 context에 제공하는 계약 |
| --- | --- | --- |
| tenant | 조직 등록과 상태(`pabal_tenant`, `tenant_registration`) | `TenantContract` |
| user | tenant에 속한 사용자(`tenant_user`) | `UserContract` |
| workspace | workspace와 멤버 역할(`workspace`, `workspace_member`) | `WorkspaceContract` |
| messenger | 대화방, 멤버, 메시지, 반응, 본문 이미지와 첨부파일(`chat_room`, `chat_room_member`, `direct_chat_mapping`, `message`, `message_reaction`, `message_image`, `message_file`) | `MessengerContract` |

context는 서로의 repository나 JPA Entity를 참조하지 않는다. `pabal-integration-contract`의 interface로만 조회한다. 상태를 바꾸는 계약은 workspace에서 내보낸 멤버를 채널에서도 내보내는 `MessengerContract` 하나다([ADR-0018](../adr/0018-leave-channels-synchronously-when-workspace-member-is-removed.md)). 데이터 소유권을 나눈 이유는 [ADR-0010](../adr/0010-own-tenant-workspace-membership-in-separate-contexts.md)에 있다.

## 시스템 구성

```mermaid
flowchart LR
    client["Client"] -->|HTTP| api["API 모듈"]
    client -->|STOMP| ws["WebSocket 인증과 인가"]
    ws --> api
    api --> app["Application 모듈<br/>command / query handler"]
    app --> domain["Domain 모듈"]
    app --> port["Outbound port"]
    port --> infra["Infrastructure 모듈"]
    infra --> db[(PostgreSQL)]
    api --> security["인증과 권한 모듈"]
    infra --> security
    security --> db
    security --> redis[(Redis)]
    infra --> broker["Simple broker / RabbitMQ relay"]
    broker --> client
    app -. "TenantContract, UserContract, WorkspaceContract, MessengerContract" .-> other["다른 context"]
```

Messenger만 infrastructure adapter(`ContractRoomParticipantDirectoryAdapter`, `RbacPermissionAdapter`)에서 다른 context의 계약을 호출한다. user와 workspace는 application handler에서 호출한다.

## 지켜야 할 규칙

- **tenant 격리.** tenant와 user는 인증된 `PabalPrincipal`에서만 얻는다. tenant 데이터를 조회할 때는 `tenantId`를 조건에 넣는다. 예외는 [tenant 격리](../security/authorization-governance.md#tenant-격리)에 있다.
- **도메인 순수성.** domain은 HTTP, STOMP, JPA, Spring을 모른다. 상태 전이는 기존 객체를 바꾸지 않고 새 객체를 반환한다.
- **port 위치.** repository와 realtime port는 domain이 아니라 application에 둔다.
- **event 발행.** 외부로 나가는 event는 상태 변경과 같은 transaction에서 outbox에 저장하고, 커밋된 뒤에 보낸다. 저장하지 않는 입력 중 상태는 바로 보낸다.
- **시간.** application은 `ClockPort`로 시각을 얻어 domain에 넘긴다. domain은 `Instant.now()`를 호출하지 않는다.
- **인증 문맥.** `ThreadLocal`을 직접 쓰지 않는다. 인증 정보는 `CurrentAuthenticationScope`가 `ScopedValue`로 전달한다.
- **schema.** Flyway migration이 유일한 기준이다. Hibernate는 검증만 한다.

모듈 의존 방향과 일부 규칙은 `backend`의 `./gradlew check`가 자동으로 검사한다. 검사 항목은 [모듈 구조와 의존 규칙](package-structure-and-layers.md#자동-검증)에 있다.
