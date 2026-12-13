# 런타임 흐름

요청이 들어와 저장되고 실시간 event로 나갈 때까지의 흐름과 transaction 경계를 설명한다. endpoint 목록은 [유스케이스 카탈로그](../use-cases/command-query-catalog.md)에 있다.

## 공통 경로

1. controller가 request를 검증하고 mapper에 넘긴다.
2. mapper가 `PabalPrincipal`에서 `tenantId`와 `userId`를 꺼내 command나 query를 만든다.
3. handler가 접근 권한을 검증하고 domain과 port를 호출한다.
4. repository adapter가 domain, persistence 모델, JPA Entity를 변환한다.
5. 상태가 바뀌면 커밋 이후 listener가 realtime payload를 만들어 STOMP로 보낸다.

query는 read repository를 쓰고 같은 방식으로 대화방 접근을 검증한다.

## 메시지 전송

HTTP와 STOMP가 같은 `SendMessageCommandHandler`를 사용한다.

```mermaid
sequenceDiagram
    participant C as Client
    participant H as SendMessageCommandHandler
    participant A as ChatRoomAccessSupport
    participant S as MessageSendSupportAdapter
    participant DB as PostgreSQL
    participant L as MessageSentEventListener
    participant WS as StompChatRealtimeAdapter

    C->>H: SendMessageCommand
    H->>A: loadSendableActiveMember
    H->>S: findDuplicate(clientMessageId)
    alt 이미 전송한 메시지
        H-->>C: 기존 메시지, duplicated=true
    else 새 메시지
        H->>S: send(room, message)
        rect rgb(235, 235, 235)
            note over S,DB: REQUIRES_NEW transaction
            S->>DB: 방 행을 잠그고 sequence 할당
            S->>DB: 전송자의 멤버 행을 FOR SHARE로 잠금
            S->>DB: 메시지 저장, 마지막 메시지 정보 갱신
            S->>S: publishAfterCommit(MessageSentEvent)
        end
        H-->>C: 새 메시지, duplicated=false
        S-->>L: 커밋 이후 event 전달
        L->>WS: MESSAGE_SENT
    end
```

### 전송 transaction

`SendMessageCommandHandler`와 `SendReplyCommandHandler`는 transaction을 열지 않는다. 쓰기는 `MessageSendSupportAdapter.send`의 `REQUIRES_NEW` transaction 하나에서만 일어난다.

handler가 바깥 transaction을 열면 전송 한 건이 DB connection 두 개를 동시에 점유한다. 그러면 connection pool 크기만큼의 동시 전송이 서로를 기다리며 멈춘다. `MessageSendConnectionUsageIntegrationTest`가 pool 크기 1에서 이 동작을 검증한다.

사전 검증과 저장 사이에 탈퇴나 방 삭제 예약이 커밋될 수 있다. 그래서 `send`는 transaction 안에서 두 가지를 다시 확인한다.

- sequence를 할당하는 `UPDATE`가 방 행을 잠그면서 상태가 `ACTIVE`인지 확인한다.
- 전송자의 활성 멤버 행을 `FOR SHARE`로 잠근다. 진행 중인 전송이 있으면 탈퇴가 기다리고, 탈퇴가 먼저 커밋되면 전송이 거부된다.

`chat_room.last_message_*` column은 `ChatRoomSequenceRepository`만 갱신한다.

### 중복 전송

같은 tenant, room, sender, `clientMessageId`의 재요청은 기존 메시지를 `duplicated=true`로 반환한다. 동시에 들어온 요청은 `uq_message_client_id` 제약이 막는다. 제약 위반은 `DuplicateMessageException`으로 바뀌고, handler가 기존 메시지를 다시 조회해 응답한다.

## 1:1 대화방 생성

`GetOrCreateDirectRoomCommandHandler`는 기존 mapping을 먼저 조회한다. 없으면 `DirectRoomCreationService`가 방, 멤버 두 명, mapping을 만든다. 두 요청이 동시에 생성하면 `uq_direct_chat_mapping` 제약이 하나를 거부하고, 거부된 요청은 먼저 생성된 mapping을 다시 조회해 반환한다.

## 읽음 처리

`MarkReadCommandHandler`는 요청한 메시지의 sequence를 현재 read cursor와 비교한다.

| 요청 sequence | cursor 저장 | `MessageReadEvent` 발행 |
| --- | --- | --- |
| 현재보다 큼 | 함 | 함 |
| 현재와 같음 | 읽은 시각과 메시지 ID만 갱신 | 안 함 |
| 현재보다 작음 | 안 함 | 안 함 |

## event 발행

`DomainEventPublisher`는 두 method를 제공한다.

- `publishNow`: 즉시 발행한다.
- `publishAfterCommit`: transaction이 커밋된 뒤 발행한다. 실제 transaction이 없으면 `IllegalStateException`을 던진다.

상태 변경 handler는 `publishAfterCommit`을 사용한다. application의 listener가 event에 담긴 값으로 payload를 만들고 `RoomEventEnvelope`로 감싸 `ChatRealtimePort`를 호출한다. listener는 DB를 다시 조회하지 않고 STOMP destination도 직접 만들지 않는다. event별 payload는 [STOMP 연동 가이드](../realtime/stomp-guide.md#room-event)에 있다.

지켜야 할 점은 다음과 같다.

- 커밋 이후 전달에 실패하면 `SpringDomainEventPublisher`가 오류를 기록하고 호출자에게는 성공으로 응답한다. 데이터가 이미 저장됐기 때문이다.
- event는 프로세스 안에서만 전달된다. 프로세스가 종료되거나 전송에 실패한 event는 다시 보내지 않는다. 보완 계획은 [기술 부채](technical-debt.md#realtime-event-전달-보장)에 있다.
- 입력 중 상태는 DB에 저장하지 않고 `ChatRealtimePort`를 바로 호출한다.
