# ADR 목록

ADR(Architecture Decision Record)은 프로젝트의 주요 설계 결정을 기록한다. 코드를 봐도 의도가 바로 드러나지 않는 결정, 되돌리기 어려운 결정, 팀 합의가 필요한 결정은 ADR로 남긴다.

## 작성 규칙

- 파일명: `NNNN-short-decision-title.md`
- 번호는 한 번 부여하면 재사용하지 않는다.
- 상태는 `Proposed`, `Accepted`, `Deprecated`, `Superseded` 중 하나를 사용한다.
- 기존 결정을 대체하면 새 ADR에서 `Supersedes` 또는 `Superseded by`를 명시한다.

## 현재 ADR

| ADR | Status | Decision |
| --- | --- | --- |
| [0001](0001-manage-docs-in-repository.md) | Accepted | 공식 협업 문서는 레포의 `docs/`에서 관리한다. |
| [0002](0002-use-modular-monolith-before-msa.md) | Accepted | MSA보다 멀티모듈 모놀리스 안정화를 우선한다. |
| [0003](0003-adopt-ddd-hexagonal-cqrs-boundaries.md) | Accepted | Messenger는 DDD + Hexagonal + CQRS 경계를 따른다. |
| [0004](0004-separate-domain-from-persistence-contract.md) | Accepted | 도메인 모델과 persistence/JPA 모델을 분리한다. |
| [0005](0005-publish-domain-events-after-commit.md) | Accepted | Realtime outbound는 커밋 이후 전달한다. 발행 방식은 [0017](0017-deliver-realtime-events-through-outbox.md)에서 outbox로 변경했다. |
| [0006](0006-use-jwt-principal-for-tenant-user-scope.md) | Accepted | JWT principal을 tenant/user scope의 기준으로 사용한다. |
| [0007](0007-use-stomp-for-current-realtime-contract.md) | Accepted | 현재 realtime contract는 WebSocket/STOMP를 기준으로 둔다. |
| [0008](0008-use-uuid-v7-for-primary-identifiers.md) | Accepted | 기본 식별자는 UUID v7을 사용한다. |
| [0009](0009-keep-stomp-user-destination-adapter-outside-security.md) | Accepted | STOMP user destination adapter는 security 밖에 둔다. |
| [0010](0010-own-tenant-workspace-membership-in-separate-contexts.md) | Accepted | Tenant와 Workspace membership은 별도 bounded context가 소유하고 Messenger는 contract로 조회한다. |
| [0011](0011-manage-authorization-as-cross-cutting-policy.md) | Accepted | 인가는 cross-cutting RBAC permission policy로 관리한다. |
| [0012](0012-split-jpa-persistence-support-from-common.md) | Accepted | JPA/Hibernate persistence support는 `pabal-common`이 아니라 `pabal-persistence-support`에 둔다. |
| [0013](0013-split-overloaded-expiry-timestamp-into-verification-and-activation-windows.md) | Accepted | `TenantRegistration`의 단일 `expiresAt`을 `verificationExpiresAt`/`activationExpiresAt`으로 분리하고 `REVERIFICATION_REQUIRED` lapsed 상태를 도입한다. |
| [0014](0014-domain-aggregates-are-immutable-with-copy-on-transition.md) | Accepted | Domain aggregate는 `final` 필드로 immutable하게 두고 상태 전이는 새 instance를 반환한다(copy-on-transition). |
| [0015](0015-split-integration-contract-from-common.md) | Accepted | Bounded context 간 조회 contract(`TenantContract`/`WorkspaceContract`/`UserContract`)를 `pabal-common`이 아니라 `pabal-integration-contract`에 둔다. |
| [0016](0016-separate-external-idp-and-internal-jwt-issuer-modes.md) | Accepted | `test`/`prod` 공통으로 external IdP resource-server mode와 명시적으로 활성화한 Pabal-managed internal JWT issuer mode를 분리한다. |
| [0017](0017-deliver-realtime-events-through-outbox.md) | Accepted | Realtime event는 상태 변경과 같은 transaction에서 outbox에 저장하고 커밋 이후 전달한다. |
| [0018](0018-leave-channels-synchronously-when-workspace-member-is-removed.md) | Accepted | Workspace에서 내보낸 멤버를 같은 transaction에서 채널에서도 내보낸다. |
