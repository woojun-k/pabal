# ADR-0017: Realtime event를 outbox로 전달한다

## Status

Accepted

## Context

[ADR-0005](0005-publish-domain-events-after-commit.md)에 따라 커밋 이후 프로세스 안에서 listener를 실행해 STOMP로 보냈다. 커밋과 전송 사이에 프로세스가 종료되거나 broker 연결이 끊기면 event를 잃었다.

새 메시지는 client가 목록을 다시 조회해 복구할 수 있다. 수정, 삭제, 읽음, 멤버 변경, 채널 삭제는 client가 놓친 사실을 알 방법이 없다.

## Decision

- 상태 변경과 같은 transaction에서 `realtime_outbox`에 destination과 직렬화한 payload를 저장한다.
- instance마다 thread 하나가 outbox를 저장된 순서대로 보내고, 보낸 행을 지운다. PostgreSQL advisory lock으로 한 번에 한 instance만 보낸다.
- 전송에 실패하면 거기서 멈추고 다시 시도한다. 뒤 메시지를 먼저 보내지 않는다.
- 저장된 payload를 그대로 다시 보내므로 `eventId`가 바뀌지 않는다. client가 `eventId`로 중복을 거른다.
- 저장하지 않는 입력 중 상태는 outbox를 거치지 않는다.

## Consequences

### Positive

- 커밋된 event는 프로세스가 종료되거나 broker가 중단돼도 나중에 전달된다.
- 요청을 처리하는 thread는 broker를 기다리지 않는다.
- 한 instance만 저장된 순서대로 보내므로 같은 방의 새 메시지는 `sequence` 순서로 전달된다.

### Negative

- 같은 event를 두 번 이상 받을 수 있다.
- 상태 변경마다 `INSERT`와 `DELETE`가 한 번씩 늘어난다.
- 모든 event를 한 thread가 보낸다. 한 건을 보내지 못하면 뒤의 event가 모두 기다린다.
- listener가 실패하면 상태 변경도 취소된다.

### Follow-up

- [ ] 밀린 메시지 수와 가장 오래된 시각을 metric으로 노출한다.

## Alternatives Considered

| Option | 장점 | 단점 | 결론 |
| --- | --- | --- | --- |
| 커밋 이후 바로 전송(기존 방식) | table이 필요 없다 | 전송에 실패한 event를 잃는다 | 기각 |
| domain event를 저장하고 전달할 때 payload 생성 | 다른 소비자도 쓸 수 있다 | 저장된 행이 Java class 구조에 묶인다. 현재 소비자는 realtime뿐이다 | 기각 |
| 여러 instance가 행을 나눠 전송 | 처리량이 늘어난다 | 같은 방의 event 순서가 바뀔 수 있다 | 기각 |
| Kafka 같은 별도 event broker | 소비자를 늘리기 쉽다 | 운영할 시스템이 늘고, 저장과 발행을 묶으려면 여전히 outbox가 필요하다 | 기각 |
