# 유스케이스 카탈로그

외부 요청을 어떤 handler가 처리하는지 찾아보는 목록이다. request와 response는 [HTTP API](http-api-and-error-mapping.md)와 [STOMP 연동 가이드](../realtime/stomp-guide.md)에 있다. command와 query의 이름은 handler 이름에서 `Handler`를 뺀 것이다. 예를 들어 `SendMessageCommandHandler`는 `SendMessageCommand`를 처리한다. `ListRoomsHandler`처럼 `Query`가 빠진 이름은 `ListRoomsQuery`를 처리한다.

## Tenant

| 작업 | 요청 | Handler |
| --- | --- | --- |
| 등록 요청 | `POST /api/v1/tenant-registrations` | `OpenTenantRegistrationCommandHandler` |
| 등록 조회 | `GET /api/v1/tenant-registrations/{registrationId}` | `GetTenantRegistrationQueryHandler` |
| 검증 token 재발급 | `POST .../{registrationId}/verification-token` | `RenewTenantRegistrationTokenCommandHandler` |
| 활성화 | `POST .../{registrationId}/activation` | `ActivateTenantRegistrationCommandHandler` |
| 재검증 | `POST .../{registrationId}/reverification` | `ReverifyTenantRegistrationCommandHandler` |

`OpenTenantRegistrationCommandHandler`는 `RequestTenantRegistrationCommand`를 받는다. 한 transaction 안에서 `RequestTenantRegistrationCommandHandler`로 등록을 만들고 관리 토큰을 발급한다.

다음 작업은 scheduler가 실행한다. 주기는 [등록 설정](../domain/messenger-domain-model.md#tenantregistration)에 있다.

| 작업 | Scheduler | Handler |
| --- | --- | --- |
| DNS TXT 확인 | `TenantDomainVerificationPollScheduler` | `PollTenantDomainVerificationsCommandHandler`, `VerifyTenantDomainCommandHandler` |
| 검증 기한이 지난 등록 만료 | `TenantRegistrationExpirationScheduler` | `ExpireTenantRegistrationsCommandHandler` |
| 활성화 기한이 지난 등록을 재검증 상태로 변경 | `TenantRegistrationExpirationScheduler` | `ReverifyLapsedTenantRegistrationsCommandHandler` |
| 유예 기간이 지난 등록 만료 | `TenantRegistrationExpirationScheduler` | repository의 일괄 `UPDATE` |

DNS 조회는 transaction 밖에서 한다. 조회가 끝나면 등록 행을 잠그고 상태와 token을 다시 확인한 뒤 저장한다. 검증에 실패한 등록은 대기열 뒤로 보내므로 다른 등록의 검증을 막지 않는다.

개발용 `POST /dev/tenants`와 `GET /dev/tenants/{tenantId}`는 `CreateTenantCommandHandler`와 `GetTenantQueryHandler`가 처리한다.

## User와 workspace

| 작업 | 요청 | Handler |
| --- | --- | --- |
| 자신의 user 생성 | `POST /api/v1/users/me` | `CreateUserCommandHandler` |
| 자신 또는 다른 user 조회 | `GET /api/v1/users/me`, `GET /api/v1/users/{userId}` | `GetUserQueryHandler` |
| workspace 생성 | `POST /api/v1/workspaces` | `CreateWorkspaceCommandHandler` |
| workspace 조회 | `GET /api/v1/workspaces/{workspaceId}` | `GetWorkspaceQueryHandler` |
| workspace 멤버 추가 | `POST /api/v1/workspaces/{workspaceId}/members` | `AddWorkspaceMemberCommandHandler` |
| workspace 멤버 내보내기 | `DELETE /api/v1/workspaces/{workspaceId}/members/{userId}` | `RemoveWorkspaceMemberCommandHandler` |

workspace를 만들면 생성자를 `OWNER` 멤버로 함께 저장한다.

멤버를 내보내면 같은 transaction에서 `LeaveWorkspaceChannelsCommandHandler`가 그 workspace의 채널에서도 내보내고 채널마다 `MemberLeftEvent`를 발행한다.

## Messenger

| 작업 | HTTP | STOMP | Handler | Event |
| --- | --- | --- | --- | --- |
| 메시지 전송 | `POST /api/v1/chat-rooms/{chatRoomId}/messages` | `/app/chat.message.send` | `RoomMessageFacade`가 `ReturnDirectPartnerCommandHandler`와 `SendMessageCommandHandler`를 차례로 호출 | `MessageSentEvent`. 나간 상대가 돌아오면 `MembersAddedEvent`, `MemberJoinedEvent` |
| 상대에게 전송 | `POST /api/v1/chat-rooms/direct` | | `DirectMessageFacade`가 `GetOrCreateDirectRoomCommandHandler`와 `SendMessageCommandHandler`를 차례로 호출 | `MessageSentEvent`. 방을 만들거나 다시 참여하면 `MembersAddedEvent`, `MemberJoinedEvent` |
| 답장 | `POST .../messages/{replyToMessageId}/replies` | | `RoomMessageFacade`가 `ReturnDirectPartnerCommandHandler`와 `SendReplyCommandHandler`를 차례로 호출 | 메시지 전송과 같음 |
| 수정 | `PATCH .../messages/{messageId}` | `/app/chat.message.edit` | `EditMessageCommandHandler` | `MessageEditedEvent` |
| 삭제 | `DELETE .../messages/{messageId}` | `/app/chat.message.delete` | `DeleteMessageCommandHandler` | `MessageDeletedEvent` |
| 반응 추가와 취소 | `PUT`, `DELETE .../messages/{messageId}/reactions/{emoji}` | | `SetMessageReactionCommandHandler` | `MessageReactionChangedEvent` |
| 읽음 처리 | `PUT .../read-state` | | `MarkReadCommandHandler` | `MessageReadEvent` |
| 입력 중 | | `/app/chat.typing.start`, `/app/chat.typing.stop` | `SendTypingCommandHandler` | 없음. 바로 전송 |
| 참여 | `PUT .../members/me` | | `JoinRoomCommandHandler` | `MemberJoinedEvent` |
| 나가기 | `DELETE .../members/me` | | `LeaveRoomCommandHandler` | `MemberLeftEvent` |
| 그룹 생성 | `POST /api/v1/chat-rooms/groups` | | `CreateGroupRoomCommandHandler` | `MembersAddedEvent` |
| 채널 생성 | `POST /api/v1/chat-rooms/channels` | | `CreateChannelRoomCommandHandler` | `MembersAddedEvent` |
| 채널 삭제 예약 | `PUT .../deletion-schedule` | | `ScheduleRoomDeletionCommandHandler` | 없음 |
| 채널 즉시 삭제 | `DELETE /api/v1/chat-rooms/{chatRoomId}` | | `DeleteRoomImmediatelyCommandHandler` | `RoomDeletedEvent` |
| 대화방 목록 | `GET /api/v1/chat-rooms` | | `ListRoomsHandler` | |
| 대화방 멤버 목록 | `GET .../members` | | `ListRoomMembersHandler` | |
| 메시지 목록 | `GET .../messages` | | `ListMessagesHandler` | |
| 메시지 조회 | `GET .../messages/{messageId}` | | `ReadMessageHandler` | |
| 본문 이미지 올리기 | `POST /api/v1/message-images` | | `UploadMessageImageCommandHandler` | 없음 |
| 첨부파일 올리기 | `POST /api/v1/message-files` | | `UploadMessageFileCommandHandler` | 없음 |
| 본문 이미지 읽기 | `GET .../images/{imageId}` | | `ReadMessageImageHandler` | |
| 첨부파일 내려받기 | `GET .../files/{fileId}` | | `ReadMessageFileHandler` | |
| 메시지 검색 | `GET /api/v1/messages/search` | | `SearchMessagesHandler` | |
| 읽지 않은 메시지 수 | `GET .../unread-count` | | `GetUnreadCountHandler` | |

삭제 예정 시각이 지난 채널은 `ChannelDeletionScheduler`가 `DeleteDueRoomsCommandHandler`로 삭제하고 `RoomDeletedEvent`를 발행한다. 채널마다 별도 transaction을 쓴다. 한 채널이 실패해도 나머지는 삭제하고, 실패한 채널은 다음 주기에 다시 시도한다.

`MembersAddedEvent`는 room event가 아니라 추가된 멤버에게 보내는 [구독 시작 알림](../realtime/stomp-guide.md#구독-시작-알림)이 된다. 참여 중인 1:1 대화방에 보낼 때는 발행하지 않는다. 나갔던 1:1 대화방에 돌아오면 `MemberJoinedEvent`와 함께 발행한다.

입력 중 상태는 domain event를 발행하지 않고 바로 전달한다. [본문 이미지](http-api-and-error-mapping.md#본문-이미지)와 [첨부파일](http-api-and-error-mapping.md#첨부파일)을 올릴 때도 event를 발행하지 않는다. 메시지를 보내면 `MessageSentEvent`로 알린다.

올린 뒤 하루가 지나도록 보내지 않은 이미지와 파일은 `UnsentUploadScheduler`가 `DeleteUnsentUploadsCommandHandler`로 지운다. 주기는 `pabal.messenger.unsent-upload.sweep-delay-ms`이고 기본값은 1시간이다.

## 인증

`/api/v1/auth/tokens/**`는 command handler가 아니라 `pabal-security`의 `RefreshTokenController`와 `RefreshTokenService`가 처리한다.
