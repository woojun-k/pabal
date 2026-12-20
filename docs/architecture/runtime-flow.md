# 런타임 흐름

요청이 들어와 저장되고 실시간 event로 나갈 때까지의 흐름과 transaction 경계를 설명한다. endpoint 목록은 [유스케이스 카탈로그](../use-cases/command-query-catalog.md)에 있다.

## 공통 경로

1. controller가 request를 검증하고 mapper에 넘긴다.
2. mapper가 `PabalPrincipal`에서 `tenantId`와 `userId`를 꺼내 command나 query를 만든다.
3. handler가 접근 권한을 검증하고 domain과 port를 호출한다.
4. repository adapter가 domain, persistence 모델, JPA Entity를 변환한다.
5. 상태가 바뀌면 listener가 같은 transaction에서 realtime payload를 outbox에 저장한다. 커밋된 뒤 dispatcher가 STOMP로 보낸다.

query는 read repository를 쓴다. 대화방 하나를 조회할 때는 command와 같은 방식으로 접근을 검증하고, 대화방 목록은 참여 중인 방만 조회한다. 여러 방의 메시지를 검색할 때는 같은 검증을 통과하는 방만 고른다. 두 규칙 모두 `ChatRoomReadAccessSupport`에 있다.

## 메시지 전송

HTTP와 STOMP가 같은 `SendMessageCommandHandler`를 사용한다.

```mermaid
sequenceDiagram
    participant C as Client
    participant H as MessageSender
    participant A as ChatRoomAccessSupport
    participant S as MessageSendSupport
    participant DB as PostgreSQL
    participant D as RealtimeOutboxDispatcher
    participant B as Broker

    C->>H: SendMessageCommand
    note over H,DB: transaction 하나
    H->>A: loadSendableActiveMember
    H->>S: findDuplicate(clientMessageId)
    alt 이미 전송한 메시지
        H-->>C: 기존 메시지, duplicated=true
    else 새 메시지
        H->>S: send(room, message, fileIds)
        rect rgb(235, 235, 235)
            S->>DB: 전송자의 멤버 행을 FOR SHARE로 잠금
            S->>DB: 방 행을 잠그고 sequence와 마지막 메시지 기록
            S->>DB: 메시지 저장, 먼저 올린 이미지와 파일 연결
            S->>DB: MESSAGE_SENT를 outbox에 저장
        end
        H-->>C: 새 메시지, duplicated=false
        D->>DB: outbox를 순서대로 조회
        D->>B: MESSAGE_SENT
        D->>DB: 보낸 행 삭제
    end
```

### 전송 transaction

HTTP와 STOMP 입력은 `RoomMessageFacade`를 거친다. `SendMessageCommandHandler`와 `SendReplyCommandHandler`는 `MessageSender`로 보낸다. `MessageSender`는 권한 확인부터 저장까지 `RetryingTransaction`에서 transaction 하나로 처리한다.

본문 이미지와 첨부파일은 전송하기 전에 따로 올린다. 전송 transaction에서는 `MessageAttachmentSupport`가 이미 저장된 행을 메시지에 연결하기만 하므로, 큰 파일을 받는 동안 방 행을 잠그지 않는다. 연결할 수 없는 이미지나 파일이 있으면 메시지도 저장하지 않는다. `MessageSentEvent`에는 파일의 ID, 이름, 형식, 크기만 담는다. 원본은 [본문 이미지](../use-cases/http-api-and-error-mapping.md#본문-이미지)와 [첨부파일](../use-cases/http-api-and-error-mapping.md#첨부파일) API로 받는다.

동시에 온 요청이 먼저 저장해 제약을 위반하면 그 transaction은 이어서 쓸 수 없다. `RetryingTransaction`은 새 transaction에서 한 번 더 실행해 먼저 저장된 결과를 찾는다. 이미 열린 transaction 안에서 부르면 참여만 하고, 다시 실행하는 일은 transaction을 연 쪽이 맡는다. `MessageSendConnectionUsageIntegrationTest`는 connection pool 크기 1에서 전송 한 건이 connection을 하나만 쓰는지 검증한다.

사전 검증과 저장 사이에 다른 요청의 탈퇴나 방 삭제 예약이 커밋될 수 있다. 그래서 `send`는 두 가지를 잠그면서 다시 확인한다.

- 전송자의 활성 멤버 행을 `FOR SHARE`로 잠근다. 진행 중인 전송이 있으면 탈퇴가 기다리고, 탈퇴가 먼저 커밋되면 전송이 거부된다.
- sequence를 할당하는 `UPDATE`가 방 행을 잠그면서 상태가 `ACTIVE`인지 확인한다.

### 같은 방에 전송이 몰릴 때

sequence는 방마다 빈 번호 없이 커밋 순서대로 늘어난다. 그래서 같은 방의 전송은 방 행의 잠금을 기다리며 한 건씩 처리된다. 방 하나의 처리량은 잠금을 잡고 있는 시간에 따라 정해진다. 방이 다르면 서로 기다리지 않는다.

잠금 시간을 줄이려고 다음 순서를 지킨다. `send`를 바꿀 때 방 행을 잠근 뒤에 조회나 검증을 넣지 않는다.

- 멤버 확인은 방 행을 잠그기 전에 끝낸다.
- sequence 할당과 `last_message_*` 기록은 `UPDATE` 한 번으로 한다. 이때 메시지는 아직 저장되지 않았으므로 `fk_chat_room_last_message`는 커밋할 때 검사한다.
- 메시지 ID는 저장하기 전에 애플리케이션이 만든다.

### 중복 전송

같은 tenant, room, sender, `clientMessageId`의 재요청은 기존 메시지를 `duplicated=true`로 반환한다. 동시에 들어온 요청은 `uq_message_client_id` 제약이 막는다. 제약 위반은 `DuplicateMessageException`으로 바뀌고, [한 번 더 실행](#전송-transaction)해 기존 메시지를 찾는다.

## 1:1 대화방 생성

handler는 한 가지 일만 한다. `GetOrCreateDirectRoomCommandHandler`는 방을 열고, `SendMessageCommandHandler`는 방에 메시지를 보낸다. 상대에게 메시지를 보내는 API는 `DirectMessageFacade`가 방을 여는 handler와 `RoomMessageFacade`를 transaction 하나로 엮어 처리한다. 메시지를 저장하지 못하면 방도 남지 않으므로 상대에게 빈 방이 생기지 않는다.

`GetOrCreateDirectRoomCommandHandler`는 기존 mapping을 먼저 조회한다. 없으면 `DirectRoomCreationService`가 방, 멤버 두 명, mapping을 만든다. 두 사용자가 동시에 첫 메시지를 보내면 `uq_direct_chat_mapping` 제약이 하나를 거부한다. 거부된 요청은 [한 번 더 실행](#전송-transaction)해 먼저 만든 방에 메시지를 저장한다.

상대에게 보낼 때 전송자가 나간 상태면 `GetOrCreateDirectRoomCommandHandler`가 다시 참여시킨다. 나간 상대는 모든 전송과 답장에서 `RoomMessageFacade`가 `ReturnDirectPartnerCommandHandler`로 먼저 참여시킨다. 방을 지정해 보낼 때 전송자가 나간 상태면 참여시키지 않고 전송을 거부한다. 메시지를 저장하지 못하면 다시 참여한 것도 취소된다.

다시 참여시킬 때는 방 행보다 먼저 두 멤버 행을 사용자 ID순으로 잠근다. 그래서 둘 다 나간 방에 동시에 보내도 교착 상태가 되지 않는다. 이미 보낸 메시지의 재요청이면 나간 상대를 참여시키지 않는다. 첫 요청이 커밋되기 전에 재요청이 와도 구분하도록, 행을 잠근 뒤에 `clientMessageId`를 확인한다.

방을 새로 만들면 같은 transaction에서 두 멤버에게 보낼 [구독 시작 알림](../realtime/stomp-guide.md#구독-시작-알림)을 outbox에 저장한다. 이미 연결된 client는 이 알림을 받아야 새 방을 구독할 수 있다.

## 읽음 처리

`MarkReadCommandHandler`는 요청한 메시지의 sequence를 현재 read cursor와 비교한다.

| 요청 sequence | cursor 저장 | `MessageReadEvent` 발행 |
| --- | --- | --- |
| 현재보다 큼 | 함 | 함 |
| 현재와 같음 | 읽은 시각과 메시지 ID만 갱신 | 안 함 |
| 현재보다 작음 | 안 함 | 안 함 |

같은 사용자의 요청이 겹치면 멤버 행을 잠가 차례로 처리한다. 그래서 여러 탭에서 동시에 읽어도 `409`가 나지 않고 가장 뒤의 위치가 남는다.

## Workspace 멤버 추가와 내보내기

두 handler는 먼저 활성 workspace 행을 잠그고 permission을 확인한다. 그래서 같은 사용자를 동시에 추가하면 하나만 성공하고, 두 `OWNER`가 동시에 서로를 내보내도 한 명은 남는다.

내보내기는 한 transaction에서 멤버를 `LEFT`로 바꾸고, `MessengerContract`로 그 workspace의 채널에서 내보내고, refresh token을 폐기한다. 하나라도 실패하면 모두 취소된다.

채널을 만들거나 채널에 참여하는 요청은 참여할 사용자의 `workspace_member` 행을 공유 잠금으로 고정한 뒤 참여를 저장한다. 내보내기는 같은 행을 바꾸므로 둘 중 하나가 먼저 끝난다. 참여가 먼저면 내보내기가 그 채널에서도 내보내고, 내보내기가 먼저면 참여를 거부한다.

## 한 곳에서만 하는 저장

여러 handler가 같은 규칙을 지켜야 하는 저장은 한 class만 한다. handler가 직접 저장하면 잠금이나 event를 빠뜨리기 쉽다. 다른 곳에서 호출하면 `PabalArchitectureTest`가 실패한다.

| 저장 | 하는 곳 | 함께 지키는 규칙 |
| --- | --- | --- |
| 대화방 참여, 재참여, 나가기 | `RoomMembership` | workspace 멤버 잠금, 멤버 행 잠금, event 발행 |
| 메시지와 답장 전송 | `MessageSender` | 권한 확인, 중복 처리, 지표 기록 |

## event 발행

event는 업무 데이터와 같은 transaction에서 `realtime_outbox`에 저장한다. 둘은 함께 커밋되거나 함께 취소된다. 이 방식을 선택한 이유는 [ADR-0017](../adr/0017-deliver-realtime-events-through-outbox.md)에 있다.

1. handler가 상태를 저장하고 `DomainEventPublisher.publish`를 호출한다.
2. application의 listener가 같은 transaction에서 payload를 만들고 `ChatRealtimePort`를 호출한다. listener가 실패하면 상태 변경도 취소된다.
3. `StompChatRealtimeAdapter`가 destination과 payload를 outbox에 저장한다.
4. 커밋되면 `RealtimeOutboxDispatcher`가 저장된 순서대로 broker에 보내고, 보낸 행을 지운다.

listener는 STOMP destination을 직접 만들지 않는다. event별 payload는 [STOMP 연동 가이드](../realtime/stomp-guide.md#room-event)에 있다.

전달에서 보장하는 것과 보장하지 않는 것은 다음과 같다.

- broker에 연결할 수 없거나 전송에 실패하면 행을 지우지 않고 다시 보낸다. 애플리케이션이 재시작해도 이어서 보낸다.
- 같은 메시지를 두 번 보낼 수 있다. 이때 payload는 저장된 값 그대로이므로 `eventId`도 같다.
- 여러 instance가 있어도 한 번에 한 instance만 보내므로 저장된 순서를 지킨다. 앞 메시지를 보내지 못하면 뒤 메시지도 기다린다.
- client 연결마다 broker가 보낸 순서대로 전달한다. 설정은 [WebSocket 설정](../realtime/websocket-configuration.md#전달-순서)에 있다.
- broker 연결에 데이터를 쓴 것까지만 확인한다. broker의 수신 확인(`RECEIPT`)은 요청하지 않으므로, 데이터를 쓴 직후 연결이 끊기면 그 event를 잃을 수 있다.
- client가 받았는지는 확인하지 않는다. 전송할 때 연결돼 있지 않은 client는 event를 받지 못하므로 다시 연결한 뒤 메시지 목록을 조회해야 한다.
- 입력 중 상태는 저장하지 않고 바로 보낸다. 실패하면 다시 보내지 않는다.

커밋 알림을 놓쳐도 `pabal.messenger.realtime-outbox.poll-interval-ms`(기본 1초)마다 outbox를 다시 확인한다.
