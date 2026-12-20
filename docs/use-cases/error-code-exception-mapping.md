# 오류 코드

Messenger, tenant, user, workspace의 오류 코드는 `{context 3자}{HTTP 상태}{번호}` 형식이다. 공통 코드는 이 형식을 따르지 않는다. 예외와 코드는 각 context의 `ErrorCode` enum이 연결한다. 응답 형식은 [HTTP API](http-api-and-error-mapping.md#오류-응답)와 [STOMP 명령 오류](../realtime/stomp-guide.md#명령-오류)에 있다.

## 공통

| 코드 | HTTP | 발생하는 경우 |
| --- | --- | --- |
| `CMN002` | 400 | 입력 검증 실패, 읽을 수 없는 JSON, `InvalidInputException` |
| `CMN003` | 401 | refresh token이 유효하지 않음 |
| `CMN004` | 403 | `AccessDeniedException` |
| `CMN005` | 404 | 없는 경로 |
| `HTTP409` | 409 | version 충돌, domain 예외로 바꾸지 않은 DB 제약 위반 |
| `HTTP{상태}` | 그 밖의 상태 | 지원하지 않는 method(`HTTP405`) 같은 프레임워크 오류 |
| `CMN500001` | 500 | 처리하지 않은 예외 |

`CMN001`은 정의만 있고 쓰이지 않는다.

Spring Security filter가 거부한 요청은 이 형식을 쓰지 않는다. access token이 없거나 잘못되면 body 없이 `401`을 반환한다.

## Messenger

| 코드 | 이름 | 예외 |
| --- | --- | --- |
| `MSG400001` | `INVALID_REPLY_TARGET` | `InvalidReplyTargetException` |
| `MSG400002` | `ROOM_CANNOT_BE_DELETED` | `RoomCannotBeDeletedException` |
| `MSG400003` | `INVALID_ROOM_STATUS` | `RoomMustBePendingDeletionException` |
| `MSG400004` | `INVALID_ROOM_STATUS_TRANSITION` | `InvalidRoomStatusTransitionException` |
| `MSG400005` | `MESSAGE_ALREADY_DELETED` | `MessageAlreadyDeletedException` |
| `MSG400006` | `INVALID_DIRECT_CHAT_PARTICIPANTS` | `InvalidDirectChatParticipantsException` |
| `MSG403001` | `MEMBER_NOT_IN_ROOM` | `MemberNotInRoomException` |
| `MSG403002` | `MEMBER_NOT_ACTIVE` | `MemberNotActiveException` |
| `MSG403003` | `MESSAGE_EDIT_FORBIDDEN` | `MessageEditForbiddenException` |
| `MSG403004` | `ROOM_DELETE_FORBIDDEN` | `UnauthorizedRoomDeletionException` |
| `MSG403005` | `MESSAGE_DELETE_FORBIDDEN` | `MessageDeleteForbiddenException` |
| `MSG403006` | `ROOM_OPERATION_NOT_ALLOWED` | `RoomOperationNotAllowedException` |
| `MSG403007` | `ROOM_JOIN_FORBIDDEN` | `RoomJoinForbiddenException` |
| `MSG403008` | `CHANNEL_PERMISSION_DENIED` | `ChannelPermissionDeniedException` |
| `MSG403009` | `ROOM_INVITE_PERMISSION_DENIED` | `RoomInvitePermissionDeniedException` |
| `MSG403010` | `ROOM_PARTICIPANT_NOT_INVITABLE` | `RoomParticipantNotInvitableException` |
| `MSG404001` | `CHAT_ROOM_NOT_FOUND` | `ChatRoomNotFoundException` |
| `MSG404002` | `MESSAGE_NOT_FOUND` | `MessageNotFoundException` |
| `MSG404003` | `MEMBER_NOT_FOUND` | `MemberNotFoundException` |
| `MSG404004` | `DIRECT_CHAT_MAPPING_NOT_FOUND` | `DirectChatMappingNotFoundException` |
| `MSG404005` | `MESSAGE_IMAGE_NOT_FOUND` | `MessageImageNotFoundException` |
| `MSG404006` | `MESSAGE_FILE_NOT_FOUND` | `MessageFileNotFoundException` |
| `MSG409001` | `DUPLICATE_MESSAGE` | `DuplicateMessageException` |
| `MSG409002` | `DUPLICATE_DIRECT_MAPPING` | `DuplicateDirectChatMappingException` |
| `MSG409003` | `DUPLICATE_CHANNEL_NAME` | `DuplicateChannelNameException` |
| `MSG409004` | `MEMBER_ALREADY_ACTIVE` | `MemberAlreadyActiveException` |

`MSG404003`은 정의만 있고 쓰이지 않는다. `MSG409001`과 `MSG409002`는 handler가 처리하므로 보통 client에 나가지 않는다. 중복 요청에는 기존 메시지나 대화방을 반환한다.

## Tenant

| 코드 | 이름 | 예외 |
| --- | --- | --- |
| `TNT403001` | `TENANT_REGISTRATION_ACCESS_DENIED` | `TenantRegistrationAccessDeniedException` |
| `TNT404001` | `TENANT_NOT_FOUND` | `TenantNotFoundException` |
| `TNT404002` | `TENANT_REGISTRATION_NOT_FOUND` | `TenantRegistrationNotFoundException` |
| `TNT409001` | `TENANT_DOMAIN_ALREADY_REGISTERED` | `TenantDomainAlreadyRegisteredException` |
| `TNT409002` | `TENANT_DOMAIN_VERIFICATION_FAILED` | `TenantDomainVerificationFailedException` |
| `TNT409003` | `TENANT_REGISTRATION_NOT_PENDING` | `TenantRegistrationNotPendingException` |
| `TNT410001` | `TENANT_REGISTRATION_EXPIRED` | `TenantRegistrationExpiredException` |

## User

| 코드 | 이름 | 예외 |
| --- | --- | --- |
| `USR404001` | `USER_NOT_FOUND` | `UserNotFoundException` |
| `USR409001` | `DUPLICATE_USER` | `DuplicateUserException` |
| `USR409002` | `USER_ALREADY_DISABLED` | `UserAlreadyDisabledException` |

## Workspace

| 코드 | 이름 | 예외 |
| --- | --- | --- |
| `WSP403001` | `WORKSPACE_PERMISSION_DENIED` | `WorkspacePermissionDeniedException` |
| `WSP404001` | `WORKSPACE_NOT_FOUND` | `WorkspaceNotFoundException` |
| `WSP404002` | `WORKSPACE_MEMBER_NOT_FOUND` | `WorkspaceMemberNotFoundException` |
| `WSP409001` | `WORKSPACE_MEMBER_LEAVE_NOT_ALLOWED` | `WorkspaceMemberLeaveNotAllowedException` |
| `WSP409002` | `WORKSPACE_MEMBER_ROLE_CHANGE_NOT_ALLOWED` | `WorkspaceMemberRoleChangeNotAllowedException` |
| `WSP409003` | `WORKSPACE_MEMBER_ALREADY_ACTIVE` | `WorkspaceMemberAlreadyActiveException` |
