# ADR-0018: Workspace에서 내보낸 멤버를 같은 transaction에서 채널에서도 내보낸다

## Status

Accepted

## Context

채널 접근은 요청할 때마다 workspace 멤버인지 확인하므로, workspace에서 내보내면 채널을 읽거나 쓸 수 없다. 하지만 `chat_room_member`를 그대로 두면 두 가지 문제가 남는다.

- 다시 workspace에 추가하면 예전에 참여한 채널이 비공개 채널까지 모두 다시 열린다.
- 이미 구독한 연결은 전달 권한 cache가 만료될 때까지 event를 더 받고, 구독 해제 알림도 받지 못한다.

`chat_room_member`는 messenger가 소유한다([ADR-0010](0010-own-tenant-workspace-membership-in-separate-contexts.md)). 지금까지 context 사이의 계약은 조회뿐이었다.

## Decision

- `pabal-integration-contract`에 `MessengerContract.leaveWorkspaceChannels`를 둔다. messenger infrastructure가 구현하고 workspace application이 호출한다.
- 멤버를 내보내는 transaction 안에서 호출한다. 채널마다 기존 `MemberLeftEvent`를 발행하므로 구독 해제 알림, `MEMBER_LEFT`, 전달 권한 cache 제거가 채널 나가기와 똑같이 동작한다.
- 채널 생성과 참여는 `WorkspaceContract.lockActiveMembers`로 참여할 사용자의 멤버 행을 공유 잠금으로 고정한다. 잠그지 않으면 동시에 만든 참여를 내보내기가 보지 못해, 다시 추가했을 때 그 채널이 열린다. workspace 행을 잠그지 않으므로 같은 workspace에서 채널을 만들고 참여하는 요청끼리는 기다리지 않는다.

## Consequences

### Positive

- 멤버십과 채널 참여가 함께 커밋되거나 함께 취소된다.
- 다시 추가한 멤버에게 예전 비공개 채널이 열리지 않는다.

### Negative

- workspace의 내보내기가 messenger의 실패에 영향을 받는다.
- 참여한 채널 수만큼 잠금과 쓰기가 늘어난다.
- 서비스를 나눌 때 이 호출을 event로 바꿔야 한다.

## Alternatives Considered

| Option | 장점 | 단점 | 결론 |
| --- | --- | --- | --- |
| 채널 참여를 그대로 둔다 | 변경이 없다 | 다시 추가하면 비공개 채널이 열린다 | 기각 |
| 커밋 이후 event로 처리 | context 사이의 결합이 약하다 | 처리하기 전에 실패하면 참여가 남는다. context 간 event를 보장하는 outbox가 아직 없다 | 기각 |
| 같은 transaction에서 계약 호출 | 일관성이 보장되고 기존 event 흐름을 재사용한다 | 두 context가 동기로 묶인다 | 채택 |
