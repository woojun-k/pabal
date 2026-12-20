# 데이터베이스 스키마와 제약

schema의 기준은 `backend/pabal-app/src/main/resources/db/migration`의 Flyway migration이다. Hibernate는 `ddl-auto: validate`로 mapping만 검증한다. 이 문서는 SQL만 봐서는 알기 어려운 설계 의도를 설명한다. 전체 column과 제약은 migration 파일에서 확인한다.

| Migration | 내용 |
| --- | --- |
| `V1` | `pgcrypto` extension, `uuidv7()` 함수 |
| `V2` | 대화방, 멤버, 1:1 mapping, 메시지 |
| `V3` | 삭제된 메시지의 기존 본문을 `[deleted]`로 변경 |
| `V4`, `V5`, `V6` | 사용자, tenant, workspace와 멤버 |
| `V7` | tenant 등록과 등록 관리 토큰 |
| `V8` | RBAC table과 permission 목록 |
| `V9` | refresh token |
| `V10` | DNS 검증 시도 시각과 검증 대기열 index |
| `V11` | 삭제를 예약한 채널 조회 index |
| `V12` | `chat_room`의 마지막 메시지 참조를 커밋할 때 검사 |
| `V13` | 전달을 기다리는 realtime 메시지 |
| `V14` | 사용자 프로필 이미지 주소 |
| `V15` | 메시지 반응 |
| `V16` | `workspace:member:admin:remove` permission |
| `V17` | 메시지에 첨부한 이미지 |
| `V18` | 첨부파일 추가. `V17`에서 메시지에 첨부한 이미지를 첨부파일로 옮기고, `message_image`는 본문 이미지에 쓴다 |

## 관리 원칙

- 동시 요청으로 생기는 중복은 application의 사전 조회가 아니라 DB 제약이 최종적으로 막는다.
- tenant에 속한 table은 unique 제약과 복합 FK에 `tenant_id`를 포함하므로 다른 tenant의 행을 참조할 수 없다. tenant보다 먼저 생기는 `tenant_registration`과 hash로 찾는 `security_refresh_token`은 예외다.
- context 경계를 넘는 FK는 두지 않는다. 예를 들어 `message.sender_id`는 `tenant_user.id`와 같은 값이지만 FK가 없다. 존재와 상태는 `UserContract`, `WorkspaceContract`, `TenantContract`로 확인한다.
- JPA Entity의 ID는 `UuidV7IdGenerator`가 UUID v7으로 만든다. 메시지 ID는 저장하기 전에 `MessageSendSupport`가 만든다([이유](runtime-flow.md#같은-방에-전송이-몰릴-때)). DB의 `uuidv7()`는 직접 실행하는 SQL에서 쓴다. `tenant_user.id`는 access token의 사용자 ID를 그대로 쓰고, `security_refresh_token.id`는 UUID v4다.

## 테이블 관계

실선은 DB FK, 점선은 FK가 없는 논리 참조다.

```mermaid
flowchart LR
    registration["tenant_registration"] --> tenant["pabal_tenant"]
    access["tenant_registration_access"] --> registration
    user["tenant_user"] -.-> tenant
    workspace["workspace"] -.-> tenant
    wm["workspace_member"] --> workspace
    wm -.-> user
    member["chat_room_member"] --> room["chat_room"]
    room -.-> workspace
    mapping["direct_chat_mapping"] --> room
    message["message"] --> room
    reaction["message_reaction"] --> message
    image["message_image"] --> message
    file["message_file"] --> message
    image -.-> user
    file -.-> user
    reaction -.-> user
    member -.-> user
    message -.-> user
    rp["rbac_role_permission"] --> role["rbac_role"]
    rp --> permission["rbac_permission"]
    ur["rbac_user_role"] --> role
    ur -.-> user
    refresh["security_refresh_token"] -.-> user
```

## tenant 등록

### tenant_registration

상태마다 어떤 값이 있어야 하는지를 `chk_tenant_registration_status_timestamps`가 강제한다.

| 상태 | `verified_at`, `activation_expires_at` | `activated_at`, `tenant_id` |
| --- | --- | --- |
| `PENDING_VERIFICATION` | 없음 | 없음 |
| `DOMAIN_VERIFIED`, `REVERIFICATION_REQUIRED` | 있음 | 없음 |
| `ACTIVATED` | 있음 | 있음 |
| `EXPIRED` | 제한 없음 | 없음 |

- `uq_tenant_registration_domain_open`: `EXPIRED`가 아닌 등록은 domain마다 하나만 존재한다.
- `idx_tenant_registration_verification_queue`: 검증 시도가 오래된 등록부터 조회한다.

상태 전이 규칙은 [도메인 모델](../domain/messenger-domain-model.md#tenantregistration)에 있다.

### tenant_registration_access

등록 관리 토큰의 SHA-256 hash만 저장한다. 토큰 원문은 저장하지 않는다.

## workspace

- `uq_workspace_member_tenant_workspace_user`: 한 workspace에서 사용자의 membership은 하나다.
- `chk_workspace_member_left_at`: `LEFT` 상태에만 `left_at`이 있다.

## messenger

### chat_room

- `chk_chat_room_channel_requires_workspace`, `chk_chat_room_channel_requires_name`: 채널에는 workspace와 이름이 필요하다.
- `chk_chat_room_direct_name_absent`: 1:1 대화방에는 이름이 없다.
- `uq_chat_room_channel_name_alive`: 삭제되지 않은 채널 이름은 workspace 안에서 대소문자 구분 없이 유일하다.
- `chk_chat_room_deleted_consistency`: `DELETED` 상태에만 `deleted_at`이 있다.

### message_reaction

- `pk_message_reaction`: 한 사용자는 한 메시지에 같은 이모지를 한 번만 남긴다. 같은 요청을 다시 보내도 행이 늘지 않는다.
- `fk_message_reaction_message`: `(tenant_id, chat_room_id, message_id)`로 `message`를 참조한다.

### message_image와 message_file

- 본문 이미지와 첨부파일의 원본을 `data`에 저장한다. 본문에는 이미지의 ID만 있고, 메시지 목록을 조회할 때는 `data`를 읽지 않는다.
- 메시지보다 먼저 올리므로 보내기 전에는 `chat_room_id`와 `message_id`가 비어 있다. `chk_message_image_sent_consistency`와 `chk_message_file_sent_consistency`가 둘 중 하나만 채워지는 것을 막는다.
- `idx_message_image_unsent`와 `idx_message_file_unsent`는 보내지 않은 행만 담는다. `UnsentUploadScheduler`가 오래된 행을 찾을 때 쓴다.
- `uq_message_file_position`은 `(message_id, position)`의 중복을 막는다. 첨부 순서는 0부터 시작한다. 본문 이미지의 순서는 본문이 정한다.
- `fk_message_image_message`와 `fk_message_file_message`는 `(tenant_id, chat_room_id, message_id)`로 `message`를 참조한다. 메시지를 삭제하면 `DeleteMessageCommandHandler`가 같은 transaction에서 메시지 상태를 `DELETED`로 바꾸고 두 table의 행을 지운다. FK는 `ON DELETE RESTRICT`다.

### chat_room_member와 direct_chat_mapping

- `uq_chat_room_member`: 한 방에서 사용자의 membership은 하나다. 다시 참여하면 기존 행을 활성화한다.
- `uq_direct_chat_mapping`: 같은 두 사용자의 1:1 대화방은 하나다. `chk_direct_chat_mapping_user_order`가 `user_id_min < user_id_max`를 강제해 순서가 바뀐 중복을 막는다.

### message

- `uq_message_client_id`: tenant, room, sender, `clientMessageId`가 같은 메시지는 하나다.
- `uq_message_room_sequence`: sequence는 방 안에서 유일하다.
- `chk_message_content_length`: 이미지 표기를 포함한 본문은 50,000자 이하다. 표기를 뺀 글자 수(5000자)와 본문이나 첨부파일이 있는지는 application이 확인한다. 제한을 바꿀 때는 `MessageContent`의 두 상수와 이 제약을 함께 본다.
- `fk_message_reply_to`, `fk_chat_room_last_message`, `fk_chat_room_member_last_read_message`: 같은 tenant, 같은 방의 메시지만 참조한다. `fk_chat_room_last_message`는 커밋할 때 검사한다([이유](runtime-flow.md#같은-방에-전송이-몰릴-때)).

### realtime_outbox

보내기 전까지만 행이 남는다. 행이 계속 쌓이면 broker에 전달하지 못하는 상태다. `id` 순서가 전달 순서다.

## 권한과 인증

- `rbac_permission.value`는 각 context의 `FineGrainedPermission` enum 값과 같아야 한다. `workspace:*` 같은 wildcard는 저장하지 않는다.
- 역할은 `rbac_role.status = DISABLED`로 끄고, 할당은 `rbac_user_role.revoked_at`으로 회수한다.
- `security_refresh_token`에는 refresh token의 SHA-256 hash만 저장한다. `replaced_by_token_id`가 회전 순서를 잇는다.

## schema를 변경할 때

1. 새 migration 파일을 추가한다. 이미 적용한 파일을 수정하면 Flyway checksum 검증이 실패한다.
2. 해당 테이블을 매핑하는 JPA Entity 또는 SQL과 contract의 `State`를 함께 바꾼다.
3. 같은 규칙을 검사하는 API validation과 domain value object를 맞춘다.
4. 새 unique 제약의 위반을 domain 예외로 바꿔야 하는지 확인한다.
5. 실제 PostgreSQL을 쓰는 repository 테스트를 실행한다.
