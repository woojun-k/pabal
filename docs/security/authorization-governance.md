# 권한 모델과 tenant 격리

권한은 use case마다 필요한 permission으로 판정한다. 역할은 permission을 묶어 부여하는 수단이다. 이 모델을 선택한 이유는 [ADR-0011](../adr/0011-manage-authorization-as-cross-cutting-policy.md)에 있다.

## Tenant 격리

tenant 격리는 application의 검증과 query 조건으로 지킨다. DB의 Row Level Security는 쓰지 않으므로 조건을 빠뜨리면 DB가 막아 주지 않는다. messenger table의 복합 FK는 다른 tenant의 행을 참조하는 것만 막는다.

- HTTP 요청의 body나 path로 받은 tenant와 user는 신뢰하지 않는다. API mapper가 `PabalPrincipal`에서 값을 꺼낸다.
- STOMP payload의 `tenantId`는 principal의 tenant와 비교하고, 다르면 거부한다.
- tenant 데이터를 조회하는 repository method는 `findByTenantId...`처럼 tenant 조건을 이름과 query에 모두 넣는다.
- 다른 context의 데이터는 `TenantContract`, `UserContract`, `WorkspaceContract`로만 확인한다.

다음은 tenant 조건 없이 조회한다.

- Tenant 등록. tenant가 아직 없으므로 JWT 대신 등록할 때 발급한 관리 토큰으로 접근을 확인한다.
- User를 만들 때의 중복 확인. 사용자 ID는 모든 tenant에서 유일하다.
- 만료된 등록과 삭제할 채널을 찾는 scheduler. 모든 tenant를 대상으로 한다.

## 대화방 접근

| 작업 | 검증 method | 조건 |
| --- | --- | --- |
| 전송, 입력 중, 수정, 삭제, 반응 | `ChatRoomAccessSupport.loadSendableActiveMember` | 활성 방, 활성 멤버, 참여 자격 |
| 메시지, 본문 이미지, 첨부파일, 멤버, 읽지 않은 수 조회 | `ChatRoomReadAccessSupport.loadReadableActiveMember` | 활성 방, 활성 멤버, 참여 자격 |
| 읽음 처리 | `ChatRoomAccessSupport.loadReadableActiveMember` | 활성 방, 활성 멤버, 참여 자격 |
| 참여 | `ChatRoomAccessSupport.loadJoinableRoom` | 활성 공개 채널, 참여 자격 |
| 나가기 | `ChatRoomAccessSupport.loadLeavableRoom`, `RoomMembership.leave` | 활성 멤버, 활성 tenant 사용자 |
| 구독 | `RoomSubscriptionAuthorizationManager` | 같은 tenant, 활성 방, 활성 멤버, 참여 자격 |

참여 자격은 활성 tenant 사용자인지 확인한다. 채널이라면 그 workspace의 활성 멤버인지도 확인한다. workspace에서 나간 사용자는 채널을 읽을 수 없지만 채널에서 나갈 수는 있다.

메시지 수정과 삭제는 위 조건에 더해 요청자가 전송자인지 확인한다.

## Permission 판정

```mermaid
flowchart LR
    handler["Command handler"] --> service["ChatRoomAuthorizationService"]
    service --> port["PermissionPort"]
    port --> adapter["RbacPermissionAdapter"]
    adapter --> jwt["JWT authority"]
    adapter --> rbac["rbac_* table"]
    adapter --> member["workspace_member.role"]
```

application은 필요한 permission과 대상(tenant, workspace, room)을 `PermissionCheck`에 담아 판정을 요청한다. 역할 이름은 해석하지 않는다. `RbacPermissionAdapter`는 principal의 tenant와 user가 요청자와 같은지 확인한 뒤 다음 순서로 찾는다. 하나라도 맞으면 허용한다.

1. JWT에 직접 들어 있는 permission
2. JWT 역할
3. `rbac_*` table에 저장된 permission
4. workspace 멤버 역할

### Messenger permission

| Permission | 필요한 작업 | Tenant 관리자 | Workspace 관리자 | `ROLE_CHANNEL_OWNER` |
| --- | --- | --- | --- | --- |
| `messenger:channel:create` | 채널 생성 | O | O | |
| `messenger:channel:invite` | 채널을 만들 때 참여자 추가 | O | O | |
| `messenger:room:invite` | 그룹을 만들 때 참여자 추가 | O | | |
| `messenger:channel:delete:schedule:own` | 자신이 만든 채널 삭제 예약 | O | | O |
| `messenger:channel:delete:schedule:any` | 누가 만들었든 채널 삭제 예약 | O | O | |
| `messenger:channel:delete:execute:own` | 자신이 만든 채널 즉시 삭제 | O | | O |
| `messenger:channel:delete:execute:any` | 누가 만들었든 채널 즉시 삭제 | O | O | |

- **Tenant 관리자**는 `ROLE_PABAL_ADMIN`, `ROLE_TENANT_OWNER`, `ROLE_TENANT_ADMIN`, 또는 해당 tenant로 한정한 `ROLE_TENANT_{TENANT_ID}_OWNER`, `ROLE_TENANT_{TENANT_ID}_ADMIN`이다.
- **Workspace 관리자**는 `workspace_member.role`이 `OWNER`나 `ADMIN`인 활성 멤버다. JWT의 `ROLE_WORKSPACE_OWNER`, `ROLE_WORKSPACE_ADMIN`과 workspace로 한정한 역할도 인정한다.
- 채널 생성자는 `own`이나 `any` 중 하나가 있으면 삭제할 수 있다. 다른 사용자는 `any`가 필요하다. 생성자는 `ChatRoom.createdBy`로 판단한다.

### Workspace permission

| Permission | 필요한 작업 | Tenant 관리자 | Workspace `OWNER` | Workspace `ADMIN` |
| --- | --- | --- | --- | --- |
| `workspace:member:invite` | 멤버 추가 | O | O | O |
| `workspace:member:remove` | 멤버 내보내기 | O | O | O |
| `workspace:member:admin:remove` | `OWNER`나 `ADMIN` 내보내기. `workspace:member:remove`도 필요하다 | O | O | |

`WorkspaceAuthorizationService`가 `WorkspacePermissionPort`로 판정을 요청하고, `WorkspacePermissionAdapter`가 위와 같은 순서로 찾는다. Workspace 역할은 활성 멤버의 `workspace_member.role`이나 JWT의 `ROLE_WORKSPACE_OWNER`, `ROLE_WORKSPACE_ADMIN`, workspace로 한정한 역할이다.

`WorkspacePermission`의 나머지 값은 enum과 `rbac_permission` 초기 데이터만 있고 검사하는 use case가 없다.

### 다른 context의 permission

`TenantPermission`, `UserPermission`은 enum과 `rbac_permission` 초기 데이터만 있다. 이 permission을 검사하는 use case는 아직 없다.

### JWT에 permission을 직접 넣을 때

`messenger:channel:create`처럼 값만 넣으면 그 tenant 전체에 적용된다. 범위를 한정하려면 앞에 대상을 붙인다.

```text
tenant:{tenantId}:{permission}
user:{userId}:{permission}
workspace:{workspaceId}:{permission}
room:{chatRoomId}:{permission}
```

`scope` claim으로 보낼 때도 같은 형식을 쓴다. `:`를 쓸 수 없는 시스템에서는 `PERMISSION_MESSENGER_CHANNEL_CREATE` 형식도 인정한다.

## 저장된 권한

역할은 tenant마다 만들고 `rbac_user_role`로 사용자에게 할당한다. 조회 결과는 Redis에 `rbac:permissions:{tenantId}:{userId}` key로 5분 동안 보관한다. Redis를 쓸 수 없으면 DB에서 조회한다.

## 권한을 변경할 때

역할을 잃게 하는 use case는 다음 두 가지를 함께 호출한다. 지금은 workspace 멤버 내보내기(`RemoveWorkspaceMemberCommandHandler`)가 호출한다. RBAC 역할이나 할당을 바꾸는 use case는 아직 없으며, 구현할 때 똑같이 호출한다.

1. `RbacPermissionStore.evictPermissionValues(tenantId, userId)`로 권한 cache를 지운다. Redis 오류는 무시하므로, 지우지 못하면 cache가 만료될 때까지 최대 5분 동안 이전 권한이 남는다.
2. `UserRefreshTokenRevoker.revokeUserTokens(tenantId, userId)`로 refresh token을 폐기한다.

external IdP를 쓰면 2번은 아무 일도 하지 않고 `false`를 반환한다. refresh token 폐기는 IdP에서 해야 한다.

refresh token은 tenant 단위로 폐기한다. workspace 한 곳에서 내보내도 그 사용자는 access token이 만료되면 다시 로그인해야 한다. 멤버를 추가할 때는 권한이 없는 `MEMBER`가 되므로 호출하지 않는다.

저장된 권한의 변경은 cache를 지우면 다음 요청부터 반영된다. JWT에 담긴 역할은 이미 발급한 access token이 만료될 때까지 유효하다.

## Permission을 추가할 때

1. permission을 소유할 context의 application 모듈에 enum 값을 추가한다. 값은 `{context}:{resource}:{action}` 형식이다.
2. 새 migration으로 `rbac_permission`에 같은 값을 추가한다.
3. 상태를 바꾸기 전에 application service에서 permission을 확인한다.
4. 기본 역할에 포함할지 정하고 adapter나 `rbac_role_permission`에 연결한다.
5. 권한이 있는 경우, 없는 경우, tenant가 다른 경우, 범위가 다른 경우를 테스트한다.
