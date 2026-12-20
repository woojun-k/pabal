import type { MessageStatus, RoomStatus, RoomType } from '../constants/apiContract'

export type UUID = string
export type Instant = string

export type LocalTokenResponse = {
  accessToken: string
}

export type UserResponse = {
  userId: UUID
  name: string
  profileImageUrl: string | null
}

export type RoomMemberResponse = {
  userId: UUID
  name: string
}

export type RoomResponse = {
  roomId: UUID
  /* 이름을 정하지 않은 방은 서버가 상대나 멤버 이름으로 채운다. 부를 이름이 없으면 null */
  name: string | null
  type: RoomType
  /* 1:1 대화방의 상대. 그룹과 채널은 null */
  directPartnerId: UUID | null
  status: RoomStatus
  lastMessageId: UUID | null
  lastMessageSequence: number
  lastMessageAt: Instant | null
  /* lastMessageId가 있는데 null이면 삭제된 메시지다 */
  lastMessagePreview: string | null
  unreadCount: number
  hasUnreadMention: boolean
  joinedAt: Instant
}

export type MessageReaction = {
  emoji: string
  /* 먼저 남긴 순서 */
  userIds: UUID[]
}

/* 첨부파일의 내용은 fileId로 따로 내려받는다 */
export type MessageFile = {
  fileId: UUID
  name: string
  contentType: string
  size: number
}

export type MessageResponse = {
  messageId: UUID
  chatRoomId: UUID
  senderId: UUID
  clientMessageId: UUID
  sequence: number
  content: string
  status: MessageStatus
  replyToMessageId: UUID | null
  createdAt: Instant
  updatedAt: Instant | null
  deletedAt: Instant | null
  reactions: MessageReaction[]
  files: MessageFile[]
}

export type MessagePageResponse = {
  messages: MessageResponse[]
  nextCursor: number | null
  hasNext: boolean
}

export type FoundMessageResponse = {
  messageId: UUID
  chatRoomId: UUID
  senderId: UUID
  sequence: number
  /* 검색어 앞뒤의 본문. 멘션은 서버가 이름으로 바꾼다 */
  preview: string
  createdAt: Instant
}

export type MessageSearchPageResponse = {
  /* 최신 메시지가 먼저 온다 */
  messages: FoundMessageResponse[]
  nextCursor: UUID | null
  hasNext: boolean
}

export type UploadMessageImageResponse = {
  imageId: UUID
}

export type SendMessageRequest = {
  clientMessageId: UUID
  /* 첨부파일이 있으면 비울 수 있다 */
  content: string
  fileIds: UUID[]
}

export type SendReplyRequest = SendMessageRequest

export type SendMessageResponse = {
  chatRoomId: UUID
  messageId: UUID
  sequence: number
  clientMessageId: UUID
  createdAt: Instant
  duplicated: boolean
}

export type EditMessageRequest = {
  newContent: string
}

export type EditMessageResponse = {
  messageId: UUID
  sequence: number
  content: string
  updatedAt: Instant
}

export type DeleteMessageResponse = {
  messageId: UUID
  sequence: number
  deletedAt: Instant
}

export type MarkReadRequest = {
  lastReadMessageId: UUID
}

export type UnreadCountResponse = {
  unreadCount: number
}

export type SendDirectMessageRequest = SendMessageRequest & {
  participantId: UUID
}

export type CreateGroupRoomRequest = {
  participantIds: UUID[]
  roomName?: string | null
}

export type CreateChannelRoomRequest = {
  workspaceId: UUID
  channelName: string
  isPrivate: boolean
  description?: string | null
  participantIds?: UUID[] | null
}

export type CreateRoomResponse = {
  chatRoomId: UUID
  roomName: string
}
