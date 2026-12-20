# HTTP API

## 공통 규칙

- 기본 경로는 `/api/v1`이다.
- `Authorization: Bearer {accessToken}` header로 인증한다. 예외는 [인증 없이 접근할 수 있는 경로](../security/jwt-claim-design.md#인증-없이-접근할-수-있는-경로)에 있다.
- tenant와 사용자는 access token에서 얻는다. request에 넣지 않는다.
- 시각은 UTC 기준 ISO 8601 형식이고 ID는 UUID다.
- 성공 응답은 따로 적지 않으면 `200`이다.
- 아래 표의 필드는 별도 표시가 없으면 필수다.

### 오류 응답

```json
{
  "timestamp": "2026-04-29T00:00:00Z",
  "status": 400,
  "code": "CMN002",
  "message": "잘못된 입력입니다",
  "path": "/api/v1/chat-rooms/018f0000-0000-7000-8000-000000000301/messages",
  "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
  "details": [
    { "field": "contentOrFilePresent", "reason": "본문이나 첨부파일이 있어야 합니다" }
  ]
}
```

`details`에는 입력 검증에 실패한 필드가 들어간다. 해당하는 필드가 없으면 `details`는 응답에서 빠진다. access token이 없거나 잘못된 요청은 이 형식이 아니라 body 없는 `401`을 받는다. 인증 token endpoint를 제외한 모든 endpoint는 입력이 잘못되면 `CMN002`를 반환한다. 아래에는 그 밖의 주요 오류만 적는다. 전체 목록은 [오류 코드](error-code-exception-mapping.md)에 있다.

## 인증 token

`local` profile이나 internal issuer를 켠 환경에서만 제공한다. 두 endpoint 모두 access token이 필요 없다.

### Token 갱신

`POST /api/v1/auth/tokens/refresh`

재시도를 구분하려면 `X-Request-ID` header를 보낸다(선택). 128자를 넘거나 제어 문자가 있으면 무시한다.

아래 token은 예시다. 요청에는 서버가 발급한 43자 refresh token을 넣는다. 개발용 `GET /dev/token`은 access token만 발급한다.

```json
{ "refreshToken": "example_refresh_token_0123456789abcdefghijk" }
```

```json
{
  "tokenType": "Bearer",
  "accessToken": "jwt-access-token",
  "accessTokenExpiresAt": "2026-04-29T01:15:00Z",
  "refreshToken": "example_refresh_token_0123456789abcdefghijl",
  "refreshTokenExpiresAt": "2026-05-06T00:00:00Z"
}
```

기존 refresh token은 폐기된다. 만료됐거나 폐기됐거나 형식이 잘못된 token을 보내면 `401 CMN003`을 반환한다. 재시도와 재사용을 처리하는 규칙은 [인증과 JWT](../security/jwt-claim-design.md#access-token과-refresh-token)에 있다.

### Token 폐기

`POST /api/v1/auth/tokens/revoke`는 같은 request를 받고 `204`를 반환한다. 서버에 없는 token이어도 `204`를 반환한다. 형식이 잘못된 token이면 `401 CMN003`을 반환한다.

## Tenant 등록

JWT 없이 호출한다. 진행 순서는 다음과 같다.

1. 등록을 요청하고 응답의 `managementToken`을 저장한다.
2. 응답의 `verificationDnsName`에 `verificationTxtValue`를 TXT record로 등록한다.
3. 서버가 10분마다 DNS를 확인한다. 등록을 조회해 상태가 `DOMAIN_VERIFIED`로 바뀌기를 기다린다.
4. 7일 안에 활성화를 요청한다.

상태와 기한은 [TenantRegistration](../domain/messenger-domain-model.md#tenantregistration)에 있다.

### 등록 관리 토큰

`managementToken`은 등록 응답에 한 번만 나온다. 서버는 hash만 저장하므로 다시 조회할 수 없다. 등록 이후의 모든 요청에는 `X-Registration-Token: {managementToken}` header가 필요하다. header가 없는 경우, 값이 다른 경우, 등록이 없는 경우 모두 `403 TNT403001`을 반환한다.

### 등록 요청

`POST /api/v1/tenant-registrations`는 `201`을 반환한다.

```json
{
  "tenantName": "Acme",
  "domainName": "example.com"
}
```

`tenantName`은 최대 100자, `domainName`은 최대 253자다.

```json
{
  "registrationId": "018f0000-0000-7000-8000-000000000201",
  "tenantName": "Acme",
  "domainName": "example.com",
  "status": "PENDING_VERIFICATION",
  "verificationDnsName": "_pabal-verification.example.com",
  "verificationTxtValue": "pabal-verification=...",
  "verificationExpiresAt": "2026-05-06T00:00:00Z",
  "activationExpiresAt": null,
  "createdAt": "2026-04-29T00:00:00Z",
  "managementToken": "..."
}
```

`EXPIRED`가 아닌 등록이 같은 domain에 있으면 `TNT409001`을 반환한다.

### 등록 이후 요청

| 요청 | 가능한 상태 | 결과 |
| --- | --- | --- |
| `GET /api/v1/tenant-registrations/{registrationId}` | 모두 | 등록 응답의 필드(`managementToken` 제외)와 `tenantId`, `verifiedAt`, `activatedAt`, `updatedAt` |
| `POST /api/v1/tenant-registrations/{registrationId}/verification-token` | `PENDING_VERIFICATION` | 새 TXT 값과 검증 기한. 응답은 등록 응답에서 `managementToken`을 뺀 것과 같다 |
| `POST /api/v1/tenant-registrations/{registrationId}/activation` | `DOMAIN_VERIFIED` | tenant를 만들고 `ACTIVATED`로 바꾼다 |
| `POST /api/v1/tenant-registrations/{registrationId}/reverification` | `REVERIFICATION_REQUIRED` | DNS를 바로 확인하고 `DOMAIN_VERIFIED`로 되돌린다 |

request body는 없다. 활성화 응답은 다음과 같다.

```json
{
  "registrationId": "018f0000-0000-7000-8000-000000000201",
  "tenantId": "018f0000-0000-7000-8000-000000000101",
  "tenantName": "Acme",
  "domainName": "example.com",
  "status": "ACTIVATED",
  "verifiedAt": "2026-04-30T00:00:00Z",
  "activatedAt": "2026-05-01T00:00:00Z"
}
```

재검증 응답은 `registrationId`, `tenantName`, `domainName`, `status`, `verifiedAt`, `activationExpiresAt`이다.

| 오류 | 발생하는 경우 |
| --- | --- |
| `TNT409003` | 위 표에 없는 상태에서 요청했다 |
| `TNT410001` | 검증 기한이 지난 뒤 token을 재발급하거나, 활성화 기한이 지난 뒤 활성화했다 |
| `TNT409002` | 재검증할 때 TXT 값이 없거나 다르다. 상태는 바뀌지 않는다 |

## User

| 요청 | 결과 |
| --- | --- |
| `POST /api/v1/users/me` | access token의 사용자로 user를 만든다 |
| `GET /api/v1/users/me` | 자신의 user |
| `GET /api/v1/users/{userId}` | 같은 tenant의 user |

생성 request는 `name`(최대 100자)과 선택 항목인 `profileImageUrl`(최대 2048자의 `http`, `https` URL)을 받는다. 만든 뒤에 바꾸는 API는 없다.

```json
{
  "userId": "018f0000-0000-7000-8000-000000000001",
  "tenantId": "018f0000-0000-7000-8000-000000000101",
  "name": "Alice",
  "profileImageUrl": "https://cdn.example.com/alice.png",
  "status": "ACTIVE",
  "createdAt": "2026-04-29T00:00:00Z",
  "updatedAt": "2026-04-29T00:00:00Z"
}
```

`profileImageUrl`이 없으면 `null`이다. 생성 응답에는 `updatedAt`이 없다.

사용자 ID는 모든 tenant에서 유일하다. 다른 tenant에서 이미 사용한 ID로 생성해도 `USR409001`을 반환한다. 조회할 사용자가 없으면 `USR404001`, 생성할 tenant가 활성 상태가 아니면 `CMN002`를 반환한다.

## Workspace

| 요청 | 결과 |
| --- | --- |
| `POST /api/v1/workspaces` | workspace를 만들고 요청자를 `OWNER`로 추가한다 |
| `GET /api/v1/workspaces/{workspaceId}` | 같은 tenant의 workspace |
| `POST /api/v1/workspaces/{workspaceId}/members` | 같은 tenant의 활성 user를 `MEMBER`로 추가한다 |
| `DELETE /api/v1/workspaces/{workspaceId}/members/{userId}` | 멤버를 내보낸다. `204`를 반환한다 |

생성 request는 `name`(최대 100자)만 받는다.

```json
{
  "workspaceId": "018f0000-0000-7000-8000-000000000401",
  "tenantId": "018f0000-0000-7000-8000-000000000101",
  "name": "Engineering",
  "status": "ACTIVE",
  "ownerId": "018f0000-0000-7000-8000-000000000001",
  "createdAt": "2026-04-29T00:00:00Z"
}
```

조회 응답에는 `ownerId` 대신 `createdBy`가 들어가고 `updatedAt`이 추가된다.

주요 오류는 `WSP404001`(없는 workspace), `CMN002`(활성 tenant나 활성 user가 아님)다.

### Workspace 멤버

추가 request는 `userId`만 받는다.

```json
{ "userId": "018f0000-0000-7000-8000-000000000002" }
```

```json
{
  "workspaceId": "018f0000-0000-7000-8000-000000000401",
  "userId": "018f0000-0000-7000-8000-000000000002",
  "role": "MEMBER",
  "joinedAt": "2026-04-29T00:00:00Z"
}
```

- 추가된 멤버는 그 workspace의 공개 채널에 [참여](#참여-읽음-삭제)할 수 있다.
- 내보낸 멤버는 그 workspace의 모든 채널에서도 나간다. 채널마다 [구독 해제 알림](../realtime/stomp-guide.md#구독-해제-알림)을 받는다.
- 내보낸 멤버를 다시 추가하면 이전 역할과 관계없이 `MEMBER`가 된다. 이전에 참여한 채널은 돌아오지 않는다.

누가 추가하고 내보낼 수 있는지는 [권한 모델](../security/authorization-governance.md#workspace-permission)에 있다.

| 오류 | 발생하는 경우 |
| --- | --- |
| `WSP403001` | 추가하거나 내보낼 permission이 없다. `ADMIN`이 `OWNER`나 `ADMIN`을 내보내려고 한 경우도 같다 |
| `WSP404001` | 같은 tenant에 활성 workspace가 없다 |
| `WSP404002` | 내보낼 사용자가 활성 멤버가 아니다 |
| `WSP409001` | 마지막 `OWNER`를 내보내려고 했다 |
| `WSP409003` | 추가할 사용자가 이미 멤버다 |
| `CMN002` | 추가할 사용자가 같은 tenant의 활성 user가 아니다 |

## 대화방 생성

### 1:1 대화방

`POST /api/v1/chat-rooms/direct`는 상대에게 메시지를 보낸다. 1:1 대화방이 없으면 메시지와 함께 만든다. 메시지를 저장하지 못하면 방도 만들지 않는다. 요청자나 상대가 나갔던 대화방이면 다시 참여시킨다.

```json
{
  "participantId": "018f0000-0000-7000-8000-000000000201",
  "clientMessageId": "018f0000-0000-7000-8000-000000000001",
  "content": "안녕하세요"
}
```

첫 메시지에도 [본문 이미지](#본문-이미지)와 [첨부파일](#첨부파일)을 넣을 수 있다. 응답은 [메시지 전송](#전송과-답장)과 같다. `chatRoomId`가 메시지를 저장한 방이다.

1:1 대화방에는 이름을 저장하지 않는다. [대화방 목록](#대화방-목록)에서는 상대 이름을 `name`으로 반환한다.

### 그룹

`POST /api/v1/chat-rooms/groups`

| 필드 | 규칙 |
| --- | --- |
| `participantIds` | 한 명 이상. 요청자는 자동으로 포함된다. 요청자의 ID만 보내면 혼자 있는 방이 만들어진다 |
| `roomName` | 선택, 최대 50자. 없거나 비어 있으면 이름을 저장하지 않고, 응답에는 요청자를 뺀 멤버 이름을 이어 붙여 반환한다 |

```json
{
  "chatRoomId": "018f0000-0000-7000-8000-000000000301",
  "roomName": "team"
}
```

다른 참여자가 있으면 `messenger:room:invite` permission이 필요하다.

### 채널

`POST /api/v1/chat-rooms/channels`의 응답은 그룹과 같다.

| 필드 | 규칙 |
| --- | --- |
| `workspaceId` | 채널을 만들 workspace의 UUID |
| `channelName` | 1~50자. 한글, 영문, 숫자, `_`, `-`만 허용하고 소문자로 저장한다 |
| `isPrivate` | 비공개 채널이면 `true`. 생략하면 `400`을 반환한다 |
| `description` | 선택, 최대 255자 |
| `participantIds` | 선택 |

`messenger:channel:create` permission이 필요하다. 다른 참여자가 있으면 `messenger:channel:invite`도 필요하다. 누가 이 permission을 갖는지는 [권한 모델](../security/authorization-governance.md#messenger-permission)에 있다.

### 생성 오류

| 오류 | 발생하는 경우 |
| --- | --- |
| `MSG400006` | 자기 자신과 1:1 대화방을 만들려고 했다 |
| `MSG403008` | 채널 생성이나 초대 permission이 없다 |
| `MSG403009` | 그룹 초대 permission이 없다 |
| `MSG403010` | 참여자가 활성 사용자가 아니거나 workspace 멤버가 아니다 |
| `MSG409003` | 같은 이름의 채널이 있다 |

## 참여, 읽음, 삭제

멤버 조회를 뺀 나머지는 `204`를 반환한다.

| 요청 | 동작 |
| --- | --- |
| `GET /api/v1/chat-rooms/{chatRoomId}/members` | 현재 참여 중인 활성 멤버의 `userId`, `name`을 이름순 배열로 반환한다. 대화방 멤버만 조회할 수 있다 |
| `PUT /api/v1/chat-rooms/{chatRoomId}/members/me` | 공개 채널에 참여한다 |
| `DELETE /api/v1/chat-rooms/{chatRoomId}/members/me` | 대화방에서 나간다. 1:1 대화방은 상대가 새 메시지나 답장을 보내면 다시 참여한다 |
| `PUT /api/v1/chat-rooms/{chatRoomId}/read-state` | `lastReadMessageId`까지 읽음으로 처리한다. 이전 위치로는 돌아가지 않는다 |
| `PUT /api/v1/chat-rooms/{chatRoomId}/deletion-schedule` | 채널 삭제를 예약한다. 기본 30일 뒤에 삭제된다 |
| `DELETE /api/v1/chat-rooms/{chatRoomId}` | 삭제를 예약한 채널을 바로 삭제한다 |

| 오류 | 발생하는 경우 |
| --- | --- |
| `MSG403007` | 공개 채널이 아니거나 workspace 멤버가 아니라서 참여할 수 없다 |
| `MSG409004` | 이미 참여 중이다 |
| `MSG403006` | 활성 상태가 아닌 대화방에 참여하거나 읽음 처리를 요청했다 |
| `MSG400002` | 채널이 아닌 대화방을 삭제하려고 했다 |
| `MSG400004` | 활성 상태가 아닌 채널의 삭제를 예약했다 |
| `MSG400003` | 삭제를 예약하지 않은 채널을 바로 삭제하려고 했다 |
| `MSG403004` | 삭제 permission이 없다 |

대화방, 메시지, 멤버를 찾지 못한 경우의 오류는 [메시지 오류](#메시지-오류)와 같다.

## 메시지

### 전송과 답장

- `POST /api/v1/chat-rooms/{chatRoomId}/messages`
- `POST /api/v1/chat-rooms/{chatRoomId}/messages/{replyToMessageId}/replies`

```json
{
  "clientMessageId": "018f0000-0000-7000-8000-000000000001",
  "content": "hello"
}
```

`content`는 최대 5000자다. [본문 이미지](#본문-이미지)의 표기는 글자 수에 넣지 않는다. [첨부파일](#첨부파일)이 있으면 `content`를 생략하거나 비울 수 있다. 첨부파일 없이 본문이 없거나 공백뿐이면 `CMN002`를 반환한다.

전송과 답장은 같은 형식으로 응답한다.

```json
{
  "chatRoomId": "018f0000-0000-7000-8000-000000000301",
  "messageId": "018f0000-0000-7000-8000-000000000102",
  "sequence": 42,
  "clientMessageId": "018f0000-0000-7000-8000-000000000001",
  "createdAt": "2026-04-29T00:00:00Z",
  "duplicated": false
}
```

`clientMessageId`는 새 메시지마다 client가 만든다. 응답을 받지 못해 다시 보낼 때는 같은 값을 쓴다. 같은 방에서 같은 전송자가 이미 쓴 ID면 서버는 기존 결과를 `duplicated: true`로 반환한다. 본문과 첨부파일은 다시 저장하지 않는다.

### 본문 이미지

이미지를 먼저 한 장씩 올리고, 응답으로 받은 ID를 본문의 원하는 자리에 넣어 메시지를 보낸다.

`POST /api/v1/message-images`

```json
{
  "data": "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
}
```

```json
{ "imageId": "018f0000-0000-7000-8000-000000000401" }
```

- `data`는 파일을 base64로 바꾼 값이다. `data:` 접두사는 붙이지 않는다.
- PNG, JPEG, GIF, WebP를 올릴 수 있다. 한 장의 크기는 디코딩한 파일 기준으로 최대 5 MiB다. 서버는 파일 앞부분의 바이트로 형식을 판별한다.

본문에는 `<image:{imageId}:{가로}x{세로}>`를 넣는다. `imageId`는 소문자 UUID이고, 가로와 세로는 1~99,999다.

```json
{
  "clientMessageId": "018f0000-0000-7000-8000-000000000002",
  "content": "여기예요 <image:018f0000-0000-7000-8000-000000000401:1200x800> 오른쪽 문으로 오세요"
}
```

- 전송, 답장, 수정, STOMP 명령에서 같은 표기를 쓴다. 메시지 조회와 실시간 event도 본문을 그대로 준다.
- 이미지 개수는 따로 제한하지 않는다. 표기를 포함한 본문 전체는 50,000자까지 저장할 수 있다.
- 화면은 파일을 받기 전에 가로와 세로로 표시할 공간을 확보한다. 서버는 실제 크기와 같은지 확인하지 않는다.
- 자신이 올렸고 다른 메시지에 쓰지 않은 이미지만 넣을 수 있다. 아니면 `CMN002`를 반환한다.

대화방의 활성 멤버는 access token을 넣어 `GET /api/v1/chat-rooms/{chatRoomId}/images/{imageId}`로 원본을 받는다. 서버는 파일 형식에 맞는 `Content-Type`으로 응답하고 브라우저에 365일간 비공개 캐시를 허용한다. 메시지를 삭제하면 서버에서 이미지도 삭제한다. 이미 내려받은 파일은 브라우저 캐시에 남을 수 있다.

### 첨부파일

파일을 먼저 하나씩 올리고, 응답으로 받은 ID를 메시지에 넣는다. 본문과 관계없이 메시지 아래에 붙는다.

`POST /api/v1/message-files`는 `multipart/form-data`로 `file` 하나를 받는다.

```json
{
  "fileId": "018f0000-0000-7000-8000-000000000501",
  "name": "회의록.pdf",
  "contentType": "application/pdf",
  "size": 2048
}
```

전송, 답장, [1:1 대화방](#11-대화방)의 HTTP 요청에 보여 줄 순서대로 `fileIds`를 넣는다. STOMP 명령에는 넣을 수 없다.

```json
{
  "clientMessageId": "018f0000-0000-7000-8000-000000000003",
  "fileIds": ["018f0000-0000-7000-8000-000000000501"]
}
```

- 형식은 제한하지 않는다. 한 개의 크기는 최대 25 MiB이고, 넘으면 `413`을 반환한다. 개수는 제한하지 않는다.
- 서버는 파일 이름에서 경로와 제어 문자를 빼고 255자까지 저장한다.
- 자신이 올렸고 다른 메시지에 첨부하지 않은 파일만 넣을 수 있다. 아니면 `CMN002`를 반환한다.

대화방의 활성 멤버는 `GET /api/v1/chat-rooms/{chatRoomId}/files/{fileId}`로 파일을 받는다. 브라우저가 열지 않고 내려받도록 항상 `Content-Disposition: attachment`로 응답한다. 메시지를 삭제하면 파일도 삭제한다.

올린 뒤 하루가 지나도록 메시지에 넣지 않은 이미지와 파일은 서버가 지운다.

### 멘션

본문에 `<@{userId}>`를 넣으면 그 사용자를 멘션한다. `userId`는 소문자 UUID다.

```json
{
  "clientMessageId": "018f0000-0000-7000-8000-000000000003",
  "content": "<@018f0000-0000-7000-8000-000000000201> 확인 부탁해요"
}
```

- 전송, 답장, 수정, STOMP 명령에서 같은 표기를 쓴다. 메시지 조회와 실시간 event도 본문을 그대로 주므로 client가 이름으로 바꿔 보여 준다.
- 서버는 멘션한 사용자가 방의 멤버인지 확인하지 않는다. 멤버가 아닌 사용자에게는 아무 표시도 나타나지 않는다.
- 본문 최대 길이는 이 표기를 포함해 계산한다.

### 수정과 삭제

| 요청 | Request | Response |
| --- | --- | --- |
| `PATCH /api/v1/chat-rooms/{chatRoomId}/messages/{messageId}` | `newContent`. 전송할 때의 `content`와 길이 제한이 같다 | `messageId`, `sequence`, `content`, `updatedAt` |
| `DELETE /api/v1/chat-rooms/{chatRoomId}/messages/{messageId}` | 없음 | `messageId`, `sequence`, `deletedAt` |

전송자만 수정하고 삭제할 수 있다. `newContent`는 비울 수 없다. 본문 이미지는 표기를 더하거나 빼서 바꾸며, 본문에서 뺀 이미지는 서버에서 지운다. 첨부파일은 바꿀 수 없다.

### 반응

| 요청 | 동작 |
| --- | --- |
| `PUT /api/v1/chat-rooms/{chatRoomId}/messages/{messageId}/reactions/{emoji}` | 메시지에 반응을 남긴다 |
| `DELETE /api/v1/chat-rooms/{chatRoomId}/messages/{messageId}/reactions/{emoji}` | 자신이 남긴 반응을 취소한다 |

둘 다 `204`를 반환한다. 이미 남긴 반응을 다시 남기거나 없는 반응을 취소해도 `204`이고 event는 보내지 않는다.

`emoji`는 URL encoding한 이모지 하나다. 피부색이나 가족처럼 여러 문자로 된 이모지도 하나로 본다. 다른 글자가 섞이면 `CMN002`를 반환한다. 대화방의 활성 멤버만 반응할 수 있고, 삭제된 메시지에는 반응할 수 없다.

### 조회

| 요청 | Response |
| --- | --- |
| `GET /api/v1/chat-rooms/{chatRoomId}/messages?cursor={sequence}&size=50` | 메시지 목록 |
| `GET /api/v1/chat-rooms/{chatRoomId}/messages/{messageId}` | 메시지 하나 |
| `GET /api/v1/chat-rooms/{chatRoomId}/unread-count` | `unreadCount` |

```json
{
  "messages": [
    {
      "messageId": "018f0000-0000-7000-8000-000000000102",
      "chatRoomId": "018f0000-0000-7000-8000-000000000301",
      "senderId": "018f0000-0000-7000-8000-000000000001",
      "clientMessageId": "018f0000-0000-7000-8000-000000000001",
      "sequence": 42,
      "content": "[deleted]",
      "status": "DELETED",
      "replyToMessageId": null,
      "createdAt": "2026-04-29T00:00:00Z",
      "updatedAt": "2026-04-29T00:02:00Z",
      "deletedAt": "2026-04-29T00:02:00Z",
      "reactions": [],
      "files": []
    }
  ],
  "nextCursor": 42,
  "hasNext": true
}
```

- `size`는 1~100이고 기본값은 50이다.
- `cursor`가 없으면 최신 메시지부터 조회한다. 더 오래된 메시지는 `nextCursor`를 `cursor`로 보내 조회한다.
- 한 page 안에서는 오래된 메시지가 먼저 온다.
- `replyToMessageId`는 원문 ID다. 답장이 아니면 `null`이다. 원문이 현재 목록에 없으면 해당 ID로 메시지 하나를 조회한다.
- `reactions`는 `{ "emoji": "👍", "userIds": ["..."] }`의 배열이다. 이모지와 사용자 모두 먼저 남긴 순서다. 삭제된 메시지는 빈 배열이다.
- `files`는 `{ "fileId": "...", "name": "회의록.pdf", "contentType": "application/pdf", "size": 2048 }`의 배열이다. `size`는 byte 수다. 첨부한 순서이고, 삭제된 메시지는 빈 배열이다.
- 삭제된 메시지도 목록에 포함되고 본문은 `[deleted]`다.
- 읽지 않은 메시지 수에는 자신이 보낸 메시지와 삭제된 메시지를 넣지 않는다.

### 검색

`GET /api/v1/messages/search?keyword=회의&chatRoomId={chatRoomId}&cursor={messageId}&size=20`

```json
{
  "messages": [
    {
      "messageId": "018f0000-0000-7000-8000-000000000102",
      "chatRoomId": "018f0000-0000-7000-8000-000000000301",
      "senderId": "018f0000-0000-7000-8000-000000000001",
      "sequence": 42,
      "preview": "@나래 주간회의록을 올렸어요",
      "createdAt": "2026-04-29T00:00:00Z"
    }
  ],
  "nextCursor": "018f0000-0000-7000-8000-000000000102",
  "hasNext": true
}
```

- `keyword`는 앞뒤 공백을 뺀 1~100자다. 띄어쓰기를 포함해 이어진 글자 그대로 찾고 대소문자는 구분하지 않는다. `%`와 `_`도 글자로 찾는다. 조건에 맞지 않으면 `CMN002`를 반환한다.
- `chatRoomId`를 보내면 그 방에서만 찾는다. 읽을 수 없는 방이면 메시지 목록과 같은 오류를 반환한다.
- `chatRoomId`가 없으면 지금 메시지를 읽을 수 있는 모든 방에서 찾는다. 나간 방, 참여 자격을 잃은 채널, 삭제를 예약한 채널은 뺀다.
- 최신 메시지가 먼저 온다. `size`는 1~50이고 기본값은 20이다. 다음 page는 `nextCursor`를 `cursor`로 보내 조회한다. 없는 메시지를 `cursor`로 보내면 `MSG404002`를 반환한다.
- 삭제된 메시지는 나오지 않고, 수정한 메시지는 현재 본문으로 찾는다.
- 멘션은 검색하지 않는다. 본문에 저장된 `<@userId>`의 ID로도, 화면에 보이는 이름으로도 찾을 수 없다. `preview`에서는 멘션을 현재 이름으로, 본문 이미지를 `[사진]`으로 바꾼다.
- 본문이 160자보다 길면 `preview`에 검색어 앞뒤만 남기고 자른 쪽에 `…`를 붙인다.

### 메시지 오류

| 오류 | 발생하는 경우 |
| --- | --- |
| `MSG404001` | 대화방이 없다 |
| `MSG404002` | 메시지가 없다 |
| `MSG404005` | 본문 이미지가 없거나 다른 대화방의 이미지다 |
| `MSG404006` | 첨부파일이 없거나 다른 대화방의 파일이다 |
| `MSG403001` | 대화방 멤버가 아니다 |
| `MSG403002` | 대화방에서 나갔거나 참여 자격을 잃었다 |
| `MSG403006` | 대화방이 활성 상태가 아니다 |
| `MSG400001` | 다른 대화방의 메시지에 답장했다 |
| `MSG403003`, `MSG403005` | 다른 사람의 메시지를 수정하거나 삭제하려고 했다 |
| `MSG400005` | 이미 삭제된 메시지를 수정·삭제하거나 그 반응을 바꾸려고 했다 |

## 대화방 목록

`GET /api/v1/chat-rooms`는 참여 중인 대화방을 배열로 반환한다.

```json
[
  {
    "roomId": "018f0000-0000-7000-8000-000000000301",
    "name": "team",
    "type": "GROUP",
    "directPartnerId": null,
    "status": "ACTIVE",
    "lastMessageId": "018f0000-0000-7000-8000-000000000102",
    "lastMessageSequence": 42,
    "lastMessageAt": "2026-04-29T00:00:00Z",
    "lastMessagePreview": "hello",
    "unreadCount": 3,
    "hasUnreadMention": false,
    "joinedAt": "2026-04-29T00:00:00Z"
  }
]
```

- `name`은 저장한 이름이다. 이름이 없으면 조회하는 사용자를 뺀 멤버의 이름으로 채운다. 1:1 대화방은 상대 이름이고, 그룹은 `가온, 나래, 다솜 외 2명`처럼 세 명까지 이어 쓴다. 표시할 멤버가 없으면 `null`이다.
- `directPartnerId`는 1:1 대화방 상대의 user ID다. 그룹과 채널은 `null`이다.
- `lastMessageSequence`는 마지막 메시지의 순번이고, 메시지가 없으면 `0`이다. 이 값보다 크지 않은 `MESSAGE_SENT` event는 이미 목록에 반영돼 있다.
- `lastMessagePreview`는 마지막 메시지 본문의 앞 100자다. 멘션은 `@이름`으로 바꿔 준다. 본문 이미지는 `[사진]`으로 바꿔 준다. 파일만 보냈으면 빈 문자열이다. 메시지가 없거나 마지막 메시지를 삭제했으면 `null`이다. 삭제한 경우에는 `lastMessageId`가 남아 있다.
- `hasUnreadMention`은 읽지 않은 메시지 중에 자신을 멘션한 메시지가 있는지를 나타낸다.

마지막 메시지가 최신인 방부터 정렬한다. 메시지가 없는 방은 그 뒤에 참여 시각이 최신인 순서로 둔다. workspace에서 나간 사용자에게는 그 workspace의 채널을 보여 주지 않는다. 삭제한 채널도 보여 주지 않는다. 삭제를 예약한 채널은 삭제될 때까지 목록에 남으므로 `status`로 구분한다.

## 개발용 API

`local`과 `test` profile에만 있다. `test`에서 internal issuer를 끄면 `/dev/token`은 없고 나머지는 access token이 필요하다.

| 요청 | 동작 |
| --- | --- |
| `POST /dev/tenants` | DNS 검증 없이 활성 tenant를 만든다. request는 `name` |
| `GET /dev/tenants/{tenantId}` | tenant를 조회한다 |
| `POST /dev/tenant-registrations/{registrationId}/domain-verification` | 다음 주기를 기다리지 않고 DNS를 확인한다 |
| `GET /dev/token` | access token을 발급한다. 사용법은 [로컬 개발](../architecture/local-runtime.md#개발용-token)에 있다 |
