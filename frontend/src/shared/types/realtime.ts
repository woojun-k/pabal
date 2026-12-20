import type { Instant, MessageFile, UUID } from './api'

export type TypingRequest = {
  tenantId: UUID
  chatRoomId: UUID
}

export type TypingStatus = 'STARTED' | 'STOPPED'

export type TypingEventPayload = {
  userId: UUID
  status: TypingStatus
  occurredAt: Instant
}

export type RoomEventType =
  | 'MESSAGE_SENT'
  | 'MESSAGE_EDITED'
  | 'MESSAGE_DELETED'
  | 'MESSAGE_REACTION_CHANGED'
  | 'MESSAGE_READ'
  | 'MEMBER_JOINED'
  | 'MEMBER_LEFT'
  | 'ROOM_DELETED'

export type MessageSentRealtimePayload = {
  messageId: UUID
  chatRoomId: UUID
  sequence: number
  senderId: UUID
  clientMessageId: UUID
  replyToMessageId: UUID | null
  content: string
  files: MessageFile[]
  createdAt: Instant
}

export type MessageEditedRealtimePayload = {
  messageId: UUID
  chatRoomId: UUID
  sequence: number
  content: string
  updatedAt: Instant
}

export type MessageDeletedRealtimePayload = {
  messageId: UUID
  chatRoomId: UUID
  sequence: number
  deletedAt: Instant
}

export type MessageReactionChangedRealtimePayload = {
  messageId: UUID
  chatRoomId: UUID
  sequence: number
  userId: UUID
  emoji: string
  reacted: boolean
}

export type MessageReadRealtimePayload = {
  userId: UUID
  chatRoomId: UUID
  lastReadMessageId: UUID
  sequence: number
  readAt: Instant
}

export type MemberJoinedRealtimePayload = {
  userId: UUID
  chatRoomId: UUID
  sequence: number
  joinedAt: Instant
}

export type MemberLeftRealtimePayload = {
  userId: UUID
  chatRoomId: UUID
  sequence: number
  leftAt: Instant
}

export type RoomDeletedRealtimePayload = {
  chatRoomId: UUID
  sequence: number
  deletedAt: Instant
}

export type RoomEventPayload =
  | MessageSentRealtimePayload
  | MessageEditedRealtimePayload
  | MessageDeletedRealtimePayload
  | MessageReactionChangedRealtimePayload
  | MessageReadRealtimePayload
  | MemberJoinedRealtimePayload
  | MemberLeftRealtimePayload
  | RoomDeletedRealtimePayload

export type RoomEventEnvelope<TPayload extends RoomEventPayload = RoomEventPayload> = {
  eventId: UUID
  schemaVersion: number
  type: RoomEventType
  tenantId: UUID
  chatRoomId: UUID
  sequence: number
  aggregateVersion: number | null
  occurredAt: Instant
  payload: TPayload
}

export type RoomSubscriptionRevokedRealtimePayload = {
  tenantId: UUID
  chatRoomId: UUID
  revokedAt: Instant
}

export type RoomSubscriptionGrantedRealtimePayload = {
  tenantId: UUID
  chatRoomId: UUID
  grantedAt: Instant
}

export type UserControlPayload =
  | RoomSubscriptionRevokedRealtimePayload
  | RoomSubscriptionGrantedRealtimePayload
