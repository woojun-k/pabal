# 도메인 모델

모든 aggregate는 변경할 수 없는 객체다. 상태 전이는 기존 객체를 바꾸지 않고 새 객체를 반환한다. 이유는 [ADR-0014](../adr/0014-domain-aggregates-are-immutable-with-copy-on-transition.md)에 있다. 현재 시각이나 다른 aggregate의 상태가 필요하면 호출자가 인자로 넘긴다.

## Messenger

### ChatRoom

| 유형 | 이름 | workspace | 직접 참여 | 삭제 |
| --- | --- | --- | --- | --- |
| `DIRECT` | 없음 | 없음 | 불가 | 불가 |
| `GROUP` | 선택, 최대 50자 | 없음 | 불가 | 불가 |
| `CHANNEL` | 필수, 1~50자 | 필수 | 공개 채널만 가능 | 가능 |

상태는 `ACTIVE`, `PENDING_DELETION`, `DELETED` 순서로 바뀐다.

- `DELETED`가 되면 상태만 바뀌고 메시지와 멤버 행은 남는다. 활성 멤버에게 삭제 event와 구독 해제 알림을 보낸다.
- 전송, 조회, 구독, 참여는 `ACTIVE`에서만 할 수 있다.
- `scheduleForDeletion`은 채널을 `PENDING_DELETION`으로 바꾸고 보관 기간이 끝나는 시각을 삭제 예정 시각으로 저장한다. 그 시각이 지나면 `ChannelDeletionScheduler`가 `DELETED`로 바꾼다.
- `deleteImmediately`는 `PENDING_DELETION`인 채널만 `DELETED`로 바꾼다.
- 비공개 채널, 그룹, 1:1 대화방은 ID를 알아도 직접 참여할 수 없다. 이 규칙은 `ChatRoom.canJoin()`과 `validateCanJoin()`에 있다.
- 채널 이름은 한글, 영문, 숫자, `_`, `-`만 허용하고 소문자로 저장한다.
- 그룹 이름을 정하지 않으면 이름 없이 저장한다. 조회할 때 `RoomNameFormatter`가 현재 멤버의 이름을 정렬해 최대 세 명까지 이어 만든다.

채널 삭제 설정은 모두 `pabal.messenger.channel-deletion`으로 시작한다.

| 설정 | 기본값 | 용도 |
| --- | --- | --- |
| `retention-days` | 30일 | 삭제를 예약한 뒤 보관하는 기간 |
| `sweep-delay-ms` | 10분 | 예정 시각이 지난 채널을 찾는 주기 |
| `sweep-batch-size` | 100건 | 한 주기에 삭제하는 채널 수 |

### ChatRoomMember

- `leftAt`이 없으면 활성 멤버다.
- 나간 멤버는 `rejoin`으로 다시 활성화한다. 공개 채널은 참여할 때, 1:1 대화방은 나간 사용자나 그 상대가 메시지를 보낼 때 호출한다. read cursor는 다시 참여한 시점의 마지막 메시지로 옮기므로, 돌아오게 한 새 메시지는 읽지 않은 상태다. 활성 멤버가 호출하면 `MemberAlreadyActiveException`을 던진다.
- read cursor는 뒤로 가지 않는다. `updateLastRead`는 현재보다 작은 sequence를 무시한다.
- 같은 sequence를 다시 읽으면 cursor는 전진하지 않고 읽은 시각이 바뀐다. `wouldAdvanceLastReadCursorTo`가 `false`를 반환하므로 event는 발행하지 않는다.

### Message

상태는 `ACTIVE`, `EDITED`, `DELETED`다.

- 본문은 이미지 표기를 빼고 최대 5000자다. 전송할 때 파일을 첨부하면 생략하거나 공백만 넣은 본문을 빈 문자열로 저장한다. 파일 없이 보내거나 본문을 수정할 때는 공백이 아닌 문자나 이미지가 있어야 한다.
- 본문 이미지는 본문에 `<image:imageId:가로x세로>`로 저장한다(`ImageToken`). 본문을 수정해 더하거나 뺄 수 있다. [본문 이미지 규칙](../use-cases/http-api-and-error-mapping.md#본문-이미지)에 형식과 크기 제한이 있다.
- 첨부파일(`MessageFile`)은 본문과 따로 붙고 보낸 뒤 바꿀 수 없다. [첨부파일 규칙](../use-cases/http-api-and-error-mapping.md#첨부파일)에 크기 제한이 있다.
- 메시지를 삭제하면 본문 이미지와 첨부파일도 함께 삭제한다.
- 답장의 `replyToMessageId`는 같은 방의 원문을 가리킨다. 원문을 수정하거나 삭제해도 이 참조는 유지된다.
- 멘션은 본문에 `<@userId>`로 저장한다(`MentionToken`). 별도 table은 없고, 읽지 않은 메시지 본문에서 자신의 표기를 찾아 멘션 여부를 계산한다.
- 삭제한 메시지는 본문을 `[deleted]`로 바꾸고 행은 남긴다. sequence와 답장 관계를 유지하기 위해서다.
- 삭제한 메시지는 수정하거나 다시 삭제할 수 없다.
- 반응은 이모지 하나(`ReactionEmoji`)다. 한 사용자는 한 메시지에 같은 이모지를 한 번만 남긴다. 삭제한 메시지에는 반응할 수 없고, 남아 있던 반응도 보여 주지 않는다.
- 한 번 정해진 sequence는 바꿀 수 없다.

### DirectChatMapping

두 사용자의 1:1 대화방을 찾는 mapping이다. 사용자 ID를 정렬해 `userIdMin`, `userIdMax`로 저장하므로 순서가 바뀌어도 같은 방을 가리킨다. 자기 자신과의 대화방은 만들 수 없다.

## Tenant

Tenant의 상태는 `ACTIVE`, `SUSPENDED`, `DELETED`다. `ACTIVE`인 tenant에서만 user와 workspace를 만들 수 있다. 상태를 바꾸는 use case는 아직 없다.

### TenantRegistration

tenant 등록은 domain 소유권 검증과 활성화를 나눠 진행한다. 이렇게 나눈 이유는 [ADR-0013](../adr/0013-split-overloaded-expiry-timestamp-into-verification-and-activation-windows.md)에 있다.

```mermaid
stateDiagram-v2
    [*] --> PENDING_VERIFICATION: 등록 요청
    PENDING_VERIFICATION --> DOMAIN_VERIFIED: DNS TXT 확인
    PENDING_VERIFICATION --> EXPIRED: 검증 기한 경과
    DOMAIN_VERIFIED --> ACTIVATED: 활성화
    DOMAIN_VERIFIED --> REVERIFICATION_REQUIRED: 활성화 기한 경과
    REVERIFICATION_REQUIRED --> DOMAIN_VERIFIED: DNS TXT 재확인
    REVERIFICATION_REQUIRED --> EXPIRED: 유예 기간 경과
```

- `verificationExpiresAt`은 검증 기한, `activationExpiresAt`은 활성화 기한이다. 기한이 되는 순간부터 만료로 본다.
- `ACTIVATED`로 바꿀 때만 `Tenant`를 만든다.
- 검증 token은 `PENDING_VERIFICATION`에서 검증 기한이 지나기 전에만 새로 발급할 수 있다. 기한이 지난 뒤 요청하면 등록이 바로 `EXPIRED`가 된다.
- client는 `_pabal-verification.{domain}` TXT record에 `pabal-verification={token}`을 등록한다.
- domain은 소문자 ASCII(IDN은 Punycode)로 정규화한다.

기간과 실행 주기는 다음 설정으로 바꾼다. 모두 `pabal.tenant.registration`으로 시작한다.

| 설정 | 기본값 | 용도 |
| --- | --- | --- |
| `verification-window-ms` | 7일 | 검증 기한 |
| `activation-window-ms` | 7일 | 활성화 기한 |
| `reverification-grace-ms` | 7일 | 활성화 기한이 지난 뒤 재검증을 기다리는 기간 |
| `verification-poll-delay-ms` | 10분 | DNS 검증 주기 |
| `verification-poll-batch-size` | 100건 | 한 주기에 검증하는 등록 수 |
| `expiration-sweep-delay-ms` | 10분 | 만료 처리 주기 |
| `reverification-sweep-delay-ms` | 10분 | 재검증 필요 상태로 바꾸는 주기 |

## Workspace

Workspace의 상태는 `ACTIVE`, `ARCHIVED`다. 보관하는 use case는 아직 없다.

### WorkspaceMember

역할은 `OWNER`, `ADMIN`, `MEMBER`다.

- 활성 `OWNER`가 한 명뿐이면 나가거나 역할을 낮출 수 없다. 다른 활성 `OWNER`가 있는지는 application이 조회해 `hasAnotherActiveOwner`로 넘긴다.
- 이미 나간 멤버는 다시 나가거나 역할을 바꿀 수 없다.
- 같은 역할로 바꾸면 기존 객체를 그대로 반환한다.
- workspace를 만든 사용자는 `OWNER`, 나중에 추가한 사용자는 `MEMBER`가 된다. 역할을 바꾸는 use case는 아직 없다.
- 나간 멤버를 다시 추가하면 기존 membership을 다시 활성화하되 역할은 `MEMBER`로 정한다.
- 내보낸 멤버는 그 workspace의 채널에서도 나간다.

## User

User의 상태는 `ACTIVE`, `DISABLED`다.

- 프로필 이미지(`ProfileImageUrl`)는 선택 항목이고 `http`, `https` URL만 허용한다. 만든 뒤 바꾸는 use case는 아직 없다.
- `DISABLED` 사용자의 이름도 대화방 이름과 마지막 메시지 미리보기에는 계속 나온다. 사용자 조회 API는 `404`를 반환한다.
- `DISABLED` 사용자는 이름을 바꾸거나 다시 비활성화할 수 없다.
- 이름 변경과 비활성화를 호출하는 use case는 아직 없다.
