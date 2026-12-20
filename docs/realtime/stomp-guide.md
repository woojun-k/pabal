# STOMP 연동 가이드

client가 실시간 event를 받고 STOMP로 명령을 보내는 방법을 설명한다. 서버 설정은 [WebSocket 설정](websocket-configuration.md)에 있다.

## 연결

| 항목 | 값 |
| --- | --- |
| Endpoint | `/websocket`(`test` profile은 `/ws`) |
| 전송 방식 | WebSocket(`ws://`, `wss://`). SockJS는 모든 profile에서 기본으로 꺼져 있다 |
| 인증 | `CONNECT` frame의 `Authorization: Bearer {accessToken}` header |

`Authorization` header를 쓸 수 없으면 `access_token: {accessToken}` header를 쓴다.

## 구독

| Destination | 받는 내용 | 조건 |
| --- | --- | --- |
| `/topic/tenants/{tenantId}/chat-rooms/{chatRoomId}/events` | [room event](#room-event) | 그 방의 활성 멤버 |
| `/topic/tenants/{tenantId}/chat-rooms/{chatRoomId}/typing` | [입력 중 상태](#입력-중-상태) | 그 방의 활성 멤버 |
| `/user/queue/chat.control` | [구독 시작 알림](#구독-시작-알림), [구독 해제 알림](#구독-해제-알림) | 인증한 사용자 |
| `/user/queue/chat.errors` | [명령 오류](#명령-오류) | 인증한 사용자 |

다른 destination은 구독할 수 없다. 구독이 거부되면 `ERROR` frame을 받고 연결이 끊긴다. 서버는 구독한 뒤에도 전달 권한을 확인한다. 다른 instance에서 처리한 탈퇴는 [권한 재확인 주기](websocket-configuration.md#인증과-인가)만큼 늦게 반영될 수 있다.

## 명령 전송

| Destination | Payload |
| --- | --- |
| `/app/chat.message.send` | `tenantId`, `chatRoomId`, `clientMessageId`, `content` |
| `/app/chat.message.edit` | `tenantId`, `chatRoomId`, `messageId`, `newContent` |
| `/app/chat.message.delete` | `tenantId`, `chatRoomId`, `messageId` |
| `/app/chat.typing.start`, `/app/chat.typing.stop` | `tenantId`, `chatRoomId` |

모든 필드는 필수다. ID는 UUID다. 본문은 공백이 아닌 문자를 포함해 최대 5000자이며 [멘션](../use-cases/http-api-and-error-mapping.md#멘션)과 먼저 올린 [본문 이미지](../use-cases/http-api-and-error-mapping.md#본문-이미지)를 넣을 수 있다. [답장과 첨부파일](../use-cases/http-api-and-error-mapping.md#전송과-답장)은 HTTP로 보낸다. 두 경우 모두 구독자는 `MESSAGE_SENT`를 받는다.

```json
{
  "tenantId": "018f0000-0000-7000-8000-000000000101",
  "chatRoomId": "018f0000-0000-7000-8000-000000000301",
  "clientMessageId": "018f0000-0000-7000-8000-000000000001",
  "content": "hello"
}
```

- `tenantId`는 access token의 tenant와 같아야 한다.
- 같은 연결로 보낸 구독, 해제, 명령은 보낸 순서대로 처리한다. 명령이 실패해도 다음 명령을 처리한다.
- 위 표에 없는 `/app` destination으로 보낸 명령은 오류 응답 없이 무시된다.
- 메시지 명령은 HTTP API와 같은 검증을 거친다. 상태가 바뀌면 room event를 보낸다.
- 같은 방에서 같은 사용자가 이미 저장한 메시지를 같은 `clientMessageId`로 다시 보내면 새 `MESSAGE_SENT`를 발행하지 않는다. STOMP 명령에는 별도의 성공 응답도 없다. 전송 결과가 불확실하면 메시지 목록을 조회하거나 같은 ID로 HTTP 전송을 재시도해 기존 결과를 확인한다.
- 명령이 실패하면 `/user/queue/chat.errors`로 [오류](#명령-오류)를 보낸다. 어떤 명령의 오류인지 구분하려면 `SEND` frame에 `X-Request-ID` header를 넣는다.
- 전송자는 `MESSAGE_SENT`의 `clientMessageId`로 자신이 보낸 메시지를 찾는다.

## Room event

모든 room event는 같은 envelope를 쓴다.

```json
{
  "eventId": "018f0000-0000-7000-8000-000000000901",
  "schemaVersion": 1,
  "type": "MESSAGE_SENT",
  "tenantId": "018f0000-0000-7000-8000-000000000101",
  "chatRoomId": "018f0000-0000-7000-8000-000000000301",
  "sequence": 42,
  "aggregateVersion": 0,
  "occurredAt": "2026-04-29T00:00:00Z",
  "payload": {
    "messageId": "018f0000-0000-7000-8000-000000000102",
    "chatRoomId": "018f0000-0000-7000-8000-000000000301",
    "sequence": 42,
    "senderId": "018f0000-0000-7000-8000-000000000201",
    "clientMessageId": "018f0000-0000-7000-8000-000000000001",
    "replyToMessageId": null,
    "content": "hello",
    "files": [],
    "createdAt": "2026-04-29T00:00:00Z"
  }
}
```

`type`에 따라 `payload`가 달라진다. 모든 payload에 `chatRoomId`와 `sequence`가 들어 있다.

| `type` | 나머지 payload 필드 | `sequence`의 의미 |
| --- | --- | --- |
| `MESSAGE_SENT` | `messageId`, `senderId`, `clientMessageId`, `replyToMessageId`, `content`, `files`, `createdAt` | 새 메시지의 순번 |
| `MESSAGE_EDITED` | `messageId`, `content`, `updatedAt` | 수정한 메시지의 순번 |
| `MESSAGE_DELETED` | `messageId`, `deletedAt` | 삭제한 메시지의 순번 |
| `MESSAGE_REACTION_CHANGED` | `messageId`, `userId`, `emoji`, `reacted` | 반응한 메시지의 순번 |
| `MESSAGE_READ` | `userId`, `lastReadMessageId`, `readAt` | 읽은 위치 |
| `MEMBER_JOINED` | `userId`, `joinedAt` | 참여할 때 마지막 메시지의 순번 |
| `MEMBER_LEFT` | `userId`, `leftAt` | 나갈 때 마지막 메시지의 순번 |
| `ROOM_DELETED` | `deletedAt` | 삭제할 때 마지막 메시지의 순번 |

`MESSAGE_SENT`의 `replyToMessageId`는 답장한 메시지의 ID다. 답장이 아니면 `null`이다. `files`에는 첨부파일의 정보만 있고, 원본은 [HTTP로 내려받는다](../use-cases/http-api-and-error-mapping.md#첨부파일).

`MESSAGE_REACTION_CHANGED`의 `reacted`는 반응을 남겼으면 `true`, 취소했으면 `false`다. 반응은 메시지의 version을 바꾸지 않는다.

`aggregateVersion`은 변경한 메시지, 멤버, 대화방의 version이다. 같은 메시지의 수정과 삭제 중 무엇이 더 최신인지 비교할 때 쓴다.

## 입력 중 상태

```json
{
  "userId": "018f0000-0000-7000-8000-000000000201",
  "status": "STARTED",
  "occurredAt": "2026-04-29T00:00:00Z"
}
```

`status`는 `STARTED`나 `STOPPED`다. 저장하지 않으므로 나중에 구독한 client는 이전 상태를 알 수 없다.

서버는 시작한 뒤 멈추지 않은 상태를 정리하지 않는다. 입력하는 동안 `chat.typing.start`를 주기적으로 다시 보내고, 받는 쪽은 그 간격보다 오래 새 상태가 오지 않으면 입력이 끝난 것으로 본다. 화면은 3초마다 보내고 6초 뒤에 지운다.

## 구독 시작 알림

1:1 대화방, 그룹, 채널을 새로 만들면 방을 만든 사용자를 포함한 모든 멤버에게 보낸다. 만든 사용자의 다른 연결도 이 알림으로 새 방을 구독한다. 나갔던 1:1 대화방에 자신이나 상대가 메시지를 보내면 돌아온 사용자에게만 보낸다. 구독 해제 알림과 같은 queue로 오며, `grantedAt`이 있으면 시작 알림이고 `revokedAt`이 있으면 해제 알림이다.

```json
{
  "tenantId": "018f0000-0000-7000-8000-000000000101",
  "chatRoomId": "018f0000-0000-7000-8000-000000000301",
  "grantedAt": "2026-04-29T00:00:00Z"
}
```

## 구독 해제 알림

방을 나간 사용자, workspace에서 내보내져 채널에서도 나간 사용자, 삭제된 채널의 모든 활성 멤버에게 보낸다. 그 방의 topic을 구독하지 않은 연결도 받는다. 자신의 `MEMBER_LEFT` event는 받지 못할 수 있으므로 이 알림으로 구독을 해제한다.

```json
{
  "tenantId": "018f0000-0000-7000-8000-000000000101",
  "chatRoomId": "018f0000-0000-7000-8000-000000000301",
  "revokedAt": "2026-04-29T00:10:00Z"
}
```

## 명령 오류

명령을 보낸 session에만 전달한다. 같은 사용자의 다른 연결은 받지 않는다.

```json
{
  "requestId": "send-1",
  "destination": "/app/chat.message.send",
  "code": "MSG403002",
  "message": "비활성 상태의 멤버입니다",
  "occurredAt": "2026-04-29T00:00:00Z"
}
```

- `requestId`는 명령의 `X-Request-ID` header 값이다. 보내지 않았으면 `null`이다.
- `code`는 HTTP API와 같다. 목록은 [오류 코드](../use-cases/error-code-exception-mapping.md)에 있다.
- 연결과 구독이 거부되면 이 queue가 아니라 `ERROR` frame을 받는다.

## Client가 처리해야 할 것

- 명령을 보내기 전에 `/user/queue/chat.errors`를 구독한다. 구독하기 전에 발생한 오류는 다시 보내지 않는다.
- 같은 `eventId`를 두 번 받으면 한 번만 처리한다. 서버가 전송한 뒤 outbox 행을 지우기 전에 중단되면 같은 event를 다시 보낼 수 있다. [서버는 client의 수신 여부를 확인하지 않는다](../architecture/runtime-flow.md#event-발행).
- 구독 시작 알림을 받으면 그 방을 먼저 구독하고 대화방 목록을 조회한다. 순서를 바꾸면 조회와 구독 사이에 온 메시지를 놓친다.
- `ROOM_DELETED`나 구독 해제 알림을 받으면 그 방의 구독을 해제하고 목록에서 제거한다.
- `MESSAGE_SENT`의 `sequence`에 빠진 번호가 있으면 메시지 목록 API로 빠진 메시지를 조회한다.
- 다시 연결한 뒤에는 대화방 목록과 메시지 목록을 조회한다. 연결이 끊긴 동안의 event는 다시 보내지 않는다.
- 모르는 `type`은 무시한다.
