---
tags:
  - pabal
  - architecture
  - overview
---

# Pabal 아키텍처 개요

> 상위 문서: [Pabal Wiki Home](../README.md)
> 관련 문서: [Pabal 패키지 구조와 레이어](package-structure-and-layers.md), [Pabal 멀티모듈 전환 전략](multi-module-transition.md), [Pabal 런타임 흐름](runtime-flow.md), [Pabal 크로스커팅 관심사](cross-cutting-concerns.md), [Pabal Persistence 경계와 데이터 변환](persistence-boundary-and-mapping.md), [Pabal Messenger 온보딩 가이드](../onboarding/messenger-onboarding.md)

## 한 문장 요약

Pabal은 `tenant`, `workspace`, `user`, `messenger` bounded context를 모듈로 분리하고, Messenger는 **DDD + Hexagonal + CQRS + Realtime(STOMP)**를 결합한 Java 25 / Spring Boot 4.2.0 기반 멀티모듈 모놀리스다.

## 현재 상태

- 현재 상태: 단일 배포 모놀리스
- 구현 상태: 멀티모듈 소스 구조 구현
- 실행 모듈: `pabal-app`
- 전환 목표: 멀티모듈 모놀리스 안정화
- 장기 가능성: MSA 분리 가능성 검토

## 아키텍처에서 먼저 잡아야 할 핵심

1. Layer: Domain
   - 핵심 비즈니스 규칙은 각 bounded context의 domain 모듈에 둔다.
   - domain은 HTTP, STOMP, JPA, `State`, `Persisted*`를 모른다.
2. Layer: Application
   - command/query handler가 유스케이스를 조립한다.
   - repository/realtime/time/identity outbound port는 각 application 모듈에 있다.
3. Layer: Contract
   - persistence `State`, `Persisted*`, `PersistenceMapper`와 realtime payload/envelope을 둔다.
4. Layer: Infrastructure
   - JPA repository, JPA entity, STOMP adapter, WebSocket security, clock adapter를 둔다.
5. Layer: API
   - HTTP/STOMP request를 command/query로 변환하고, result/dto를 response로 변환한다.

## 시스템 구성 맵

```mermaid
flowchart LR
    client["Client"] --> http["HTTP API"]
    client --> ws["WebSocket/STOMP"]

    subgraph API["pabal-messenger-api"]
        http --> commandController["ChatCommandController"]
        http --> queryController["ChatQueryController"]
        ws --> realtimeController["ChatRealtimeCommandController"]
        commandController --> commandMapper["ChatCommandMapper"]
        queryController --> queryMapper["ChatQueryMapper"]
    end

    subgraph APP["pabal-messenger-application"]
        commandMapper --> commandHandler["Command Handler"]
        queryMapper --> queryHandler["Query Handler"]
        commandHandler --> support["Application Support"]
        queryHandler --> readSupport["Read Access Support"]
        commandHandler --> ports["Outbound Ports"]
        support --> userContract["UserContract (pabal-integration-contract)"]
        support --> workspaceContract["WorkspaceContract (pabal-integration-contract)"]
    end

    subgraph TENANT["pabal-tenant-*"]
        tenantApi["TenantRegistrationController"] --> tenantApp["RequestRegistration / VerifyDomain"]
        tenantDevApi["DevTenantController"] --> tenantDevApp["CreateTenant / GetTenant"]
        tenantApp --> tenantTable["pabal_tenant"]
        tenantDevApp --> tenantTable
        tenantApp --> tenantContract["TenantContract (pabal-integration-contract)"]
    end

    subgraph WORKSPACE["pabal-workspace-*"]
        workspaceApi["WorkspaceCommandController / WorkspaceQueryController"] --> workspaceApp["CreateWorkspace / GetWorkspace"]
        workspaceApp --> workspaceTables["workspace / workspace_member"]
        workspaceApp --> workspaceContract
        workspaceApp --> tenantContract
        workspaceApp --> userContract
    end

    subgraph USER["pabal-user-*"]
        userApi["UserCommandController / UserQueryController"] --> userApp["CreateUser / GetUser"]
        userApp --> tenantUser["tenant_user"]
        userApp --> userContract
        userApp --> tenantContract
    end

    subgraph DOMAIN["pabal-messenger-domain"]
        support --> model["Entity / VO / Policy"]
        model --> events["Domain Event"]
    end

    subgraph CONTRACT["pabal-messenger-contract"]
        state["State / Persisted*"]
        realtime["Realtime Payload / Envelope"]
    end

    subgraph INFRA["pabal-messenger-infrastructure"]
        ports --> repoAdapter["Repository Adapter"]
        repoAdapter --> jpa["JPA Entity / Repository"]
        ports --> stomp["StompChatRealtimeAdapter"]
    end

    jpa --> db[(PostgreSQL)]
    stomp --> broker["Simple Broker / STOMP Relay"]
```

## 패키지 수준에서 본 책임 분리

- `pabal-common`: 공통 예외, CQRS marker, event publisher, UUID v7 utility
- `pabal-integration-contract`: bounded context 간 tenant/user/workspace 조회 contract(`TenantContract`, `WorkspaceContract`, `UserContract`)와 최소 DTO, project 의존 없는 leaf 모듈
- `pabal-security`: JWT decoder/converter, `PabalPrincipal`, internal/local issuer access/refresh token lifecycle, HTTP security, local token
- `pabal-authorization`: authority normalization/matching, RBAC permission lookup/cache
- `pabal-infra-redis`: Redis dependency boundary for authorization cache and future module cache layers
- `pabal-persistence-support`: JPA entity base field와 UUID v7 Hibernate generator
- `pabal-tenant-api`: tenant HTTP 진입점과 request/response 매핑
- `pabal-tenant-application`: tenant command/query, repository port, `pabal-integration-contract`의 `TenantContract` 구현
- `pabal-tenant-domain`: tenant aggregate, name/status invariant, tenant exception
- `pabal-tenant-contract`: tenant persistence 경계 모델
- `pabal-tenant-infrastructure`: `pabal_tenant` JPA adapter와 clock adapter
- `pabal-workspace-api`: workspace HTTP 진입점과 principal 기반 매핑
- `pabal-workspace-application`: workspace command/query, workspace member repository port, `pabal-integration-contract`의 `WorkspaceContract` 구현
- `pabal-workspace-domain`: workspace와 workspace member aggregate, role/status invariant
- `pabal-workspace-contract`: workspace persistence 경계 모델
- `pabal-workspace-infrastructure`: `workspace`, `workspace_member` JPA adapter와 clock adapter
- `pabal-user-api`: user HTTP 진입점과 principal 기반 매핑
- `pabal-user-application`: user command/query, repository port, `pabal-integration-contract`의 `UserContract` 구현
- `pabal-user-domain`: user aggregate, name/status invariant, user exception
- `pabal-user-contract`: user persistence 경계 모델
- `pabal-user-infrastructure`: `tenant_user` JPA adapter와 clock adapter
- `pabal-messenger-api`: HTTP/WS 진입점과 프로토콜 매핑
- `pabal-messenger-application`: 유스케이스 orchestration, application service/support, outbound port, event listener
- `pabal-messenger-domain`: 순수 도메인 모델, VO, 정책, 예외, 도메인 이벤트
- `pabal-messenger-contract`: persistence/realtime 경계 모델
- `pabal-messenger-infrastructure`: persistence adapter, JPA entity/repository, STOMP adapter, WebSocket authorization, time adapter
- `pabal-app`: Spring Boot 실행과 resource/migration 조립

## MSA 전환 가능성

현재 Pabal은 MSA가 아니다. 다만 다음 이유로 장기 분리 여지를 남긴다.

- messenger API/application/domain/contract/infrastructure가 모듈로 분리되어 있다.
- tenant/workspace/user도 API/application/domain/contract/infrastructure로 분리되어 있다.
- user API/application/domain/contract/infrastructure가 별도 bounded context로 분리되어 있다.
- context 간 조회는 `TenantContract`, `WorkspaceContract`, `UserContract` 같은 공통 contract 경계로 제한된다.
- 외부로 노출될 수 있는 HTTP/STOMP 계약이 `api`와 `contract.realtime`에 모여 있다.
- persistence 경계가 `State`/`Persisted*`/JPA Entity로 나뉘어 있다.
- JWT claim과 tenant/user context가 명시적으로 command/query에 전파된다.

분리 전 선행 조건은 [Pabal MSA 전환 준비 체크리스트](msa-readiness-checklist.md)에 둔다.

## 이 위키에서 다음으로 볼 문서

- 구조를 모듈 단위로 보려면 [Pabal 패키지 구조와 레이어](package-structure-and-layers.md)
- 멀티모듈 의존 규칙을 보려면 [Pabal 멀티모듈 전환 전략](multi-module-transition.md)
- 요청 흐름을 따라가려면 [Pabal 런타임 흐름](runtime-flow.md)
- 인증/멀티테넌시/예외처리 같은 공통 축은 [Pabal 크로스커팅 관심사](cross-cutting-concerns.md)
- persistence wrapper와 JPA 변환은 [Pabal Persistence 경계와 데이터 변환](persistence-boundary-and-mapping.md)
