# Frontend TODO

Open work for the Pabal chat frontend. Update this file when a listed item is done.

## Phase 1: Auth, Security, Common

- [x] Create React + TypeScript + Vite frontend workspace.
- [x] Add local env config for REST and WebSocket base URLs.
- [x] Add shared API contract constants.
- [x] Add shared API path builders.
- [x] Add shared API client with bearer token injection.
- [x] Add normalized API error handling.
- [x] Add API error classification helpers.
- [x] Add auth store for local dev token flow.
- [x] Add JWT decode/expiration helpers.
- [x] Add role normalization and role option helpers.
- [x] Add local token storage wrapper.
- [x] Add local session/header helpers.
- [x] Add common API and realtime DTO types from the [HTTP API](../docs/use-cases/http-api-and-error-mapping.md) and the [STOMP guide](../docs/realtime/stomp-guide.md).
- [x] Add UUID and date-time utilities.
- [x] Add realtime event guards and parsers.
- [x] Add message reconciliation helpers.
- [x] Add cursor pagination helpers.
- [x] Add minimal dev login/status UI.
- [x] Add mock backend mode with MSW and in-memory fixtures.

## Phase 2: Rooms

- [x] Add room API module.
- [x] Add room store.
- [x] Render room list.
- [x] Start a direct chat by participant UUID and create the room on the first send.
- [x] Add active room selection.
- [ ] Add group/channel creation UI.

## Phase 3: Messages

- [x] Add message API module.
- [x] Add message store keyed by room ID.
- [x] Render the latest page of messages.
- [x] Send message with generated `clientMessageId`.
- [x] Add optimistic message state.
- [x] Support edit, delete, and mark-read.
- [x] Show sender names and profile images.
- [x] Add mentions, emoji picker, and reactions.
- [x] Quote the original message in replies and jump to it on click.
- [x] Insert photos anywhere in the text by file picker, paste, or drag and drop. Support first messages, replies, and edits.
- [x] Attach files below the message.
- [x] Add paged "load older" UI.

## Phase 4: Realtime

- [x] Add STOMP client wrapper.
- [x] Connect with bearer token headers.
- [x] Add subscribe/unsubscribe management.
- [x] Add reconnect policy.
- [x] Subscribe to room events.
- [x] Subscribe to typing events.
- [x] Add `/user/queue/chat.control` subscription helper.
- [x] Add realtime connection state store.
- [x] Merge realtime events into room/message stores.
- [x] Handle `/user/queue/chat.control` revocation events in app state.
- [x] Add mock realtime client for backend-independent UI development.
- [x] Handle `ROOM_DELETED` and ignore unknown event types.
- [x] Reload rooms and messages after a reconnect. Events sent while offline are not resent.
- [x] Drop events with an `eventId` that was already handled.
- [x] Load missing messages when `sequence` skips a value.
- [x] Send typing start and stop, and show who is typing in the open room.
- [ ] Subscribe to `/user/queue/chat.errors` before sending STOMP commands.

## Phase 5: App Shell

- [x] Build responsive two-pane chat layout.
- [x] Add Android-width layout behavior.
- [x] Add loading, empty, and error states.
- [ ] Replace placeholder values: workspace names, profile name, and the fixed "오늘" day marker.
- [x] Add message search and jump to a room or message.
- [ ] Implement the disabled "새 메시지", "워크스페이스 추가", and "더보기" controls.
- [ ] Add Tauri packaging only after web MVP is usable.

## Known Backend Gaps

- User directory/search is not available yet. Users are read one at a time with `GET /api/v1/users/{userId}`.
- Names and profile image URLs can be set only when a user is created. There is no profile update or avatar upload API.
- Workspace/channel discovery is not available yet.
- Production login flow is not part of the current local API.

## Backend Contract TODO

### Auth / Current User

- [ ] Add a production login/session contract.
- [x] Add a current-user endpoint. `GET /api/v1/users/me` returns `userId`, `tenantId`, name, and profile image URL.
- [ ] Include roles and effective permissions in the current-user response.
- [ ] Define token refresh behavior for web and future Tauri clients.
- [x] Document [authentication and permission errors](../docs/use-cases/error-code-exception-mapping.md#공통).

### Users / Profiles

- [ ] Add user directory/search API for starting direct rooms.
- [x] Return the name and profile image needed for message sender display.
- [ ] Add batch user lookup API by IDs so message lists can render names/avatars efficiently.
- [x] Define avatar fallback behavior: the first letter of the name.
- [x] Limit user lookup to the tenant in the access token.

### Workspace / Channel Discovery

- [ ] Add workspace list API.
- [x] Add workspace detail API.
- [ ] Add channel list/search API by workspace.
- [ ] Add channel joinability metadata, such as public/private, alreadyJoined, memberCount.
- [ ] Add channel creation response fields enough for UI insertion without full refetch.

### Room Admin / Member Role

- [ ] Decide whether room authority should be modeled as room member roles or computed permission flags.
- [ ] If using room member roles, add backend role values such as `OWNER`, `ADMIN`, and `MEMBER`.
- [ ] If using computed flags, add fields to room/member responses such as `canInvite`, `canManageMembers`, `canDelete`, `canPost`, `canEditOwnMessage`, and `canDeleteAnyMessage`.
- [x] Add an API for room member listing.
- [ ] Add role/permission information to the room member listing.
- [ ] Add APIs for inviting/removing members.
- [ ] Add APIs for promoting/demoting room members if room-level roles are chosen.
- [ ] Define owner transfer behavior before owner leaves or deletes a room.
- [ ] Define whether direct rooms can have admins or only participants.
- [ ] Add frontend admin/member badges only after backend response contracts expose role or permission flags.
- [ ] Hide or disable privileged frontend actions from backend-provided permission flags, not from client-only assumptions.

### Room Responses

- [ ] Add `createdBy` to room responses if creator-specific permissions remain relevant.
- [ ] Add `memberCount` to room list responses.
- [x] Return `joinedAt` in the room list.
- [ ] Expose `lastReadMessageId` and the current member's role or permissions.
- [x] Add `lastMessagePreview` to room list responses.
- [x] Define stable enum values for room `type` and `status`.
- [x] Define room name rules for direct/group/channel rooms.

### Messages

- [x] Add a sender display-name lookup strategy.
- [x] Upload [inline images](../docs/use-cases/http-api-and-error-mapping.md#본문-이미지) and [files](../docs/use-cases/http-api-and-error-mapping.md#첨부파일) separately and refer to them by ID.
- [ ] Define a contract for system messages.
- [x] Resolve `replyToMessageId` with a single-message request when the original is outside the loaded page.
- [ ] Include the original message preview in the reply response to avoid a separate request.
- [x] Document [edit and delete permission errors](../docs/use-cases/http-api-and-error-mapping.md#메시지-오류).
- [x] Return `[deleted]` as the content of deleted messages.
- [x] Add reaction API.
- [ ] Add pinned message API if needed.

### Realtime / Notifications

- [x] Show in-app and system notifications, play a sound, and mute individual rooms.
- [x] Coordinate sound and system notifications across tabs with Web Locks.
- [ ] Add user-level notification stream if all-room notifications should work without subscribing to every room.
- [x] Subscribe to events for all active rooms and typing for the open room.
- [x] Handle subscription grants/revocations on `chat.control` and room deletion through `ROOM_DELETED`. Member invitation APIs remain open work.
- [ ] Add realtime event for member role changes.
- [ ] Model the existing envelope `type` and payload as a TypeScript discriminated union, replacing client-side casts.
- [x] Reload rooms and use message pagination to recover the open room after reconnect. A dedicated sync endpoint remains open work.
- [ ] Define heartbeat/reconnect expectations for web and Tauri clients.

### Pagination / Sync

- [x] Define message pagination direction and cursor semantics precisely.
- [ ] Add "load newer since sequence" or sync endpoint for reconnect recovery.
- [x] Reconcile REST send responses and STOMP events by message ID or sender plus `clientMessageId`, preserving later edits and deletions.
- [x] Define `clientMessageId` retry behavior in the [HTTP API](../docs/use-cases/http-api-and-error-mapping.md#전송과-답장).
- [ ] Keep the same `clientMessageId` when retrying a send after a restart.

### Errors

- [x] Document common error envelope shape.
- [x] Document validation error shape per field.
- [x] Document domain error codes.
- [ ] Document retryable vs non-retryable error categories.

### Local Dev Support

- [ ] Add stable seed data or a dev endpoint for creating test users/workspaces.
- [ ] Add local dev endpoint to generate a matched set of tenant/user/workspace IDs.
- [ ] Add example scenarios for member, workspace admin, tenant admin, and channel owner.

Current local-only workaround:

- [x] Allow local dev JWT issuance with test roles.
- [x] Use backend-supported JWT roles for local permission scenario testing.
