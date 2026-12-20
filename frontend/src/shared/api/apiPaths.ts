import { apiContract } from '../constants/apiContract'
import { appPaths } from '../config/paths'
import type { UUID } from '../types/api'

const api = apiContract.apiPrefix

export const apiPaths = {
  devTenants: () => appPaths.devTenants,
  devToken: () => appPaths.devToken,
  health: () => appPaths.health,

  me: () => `${api}/users/me`,
  user: (userId: UUID) => `${api}/users/${userId}`,

  chatRooms: () => `${api}/chat-rooms`,
  directRooms: () => `${api}/chat-rooms/direct`,
  groupRooms: () => `${api}/chat-rooms/groups`,
  channelRooms: () => `${api}/chat-rooms/channels`,
  chatRoom: (chatRoomId: UUID) => `${api}/chat-rooms/${chatRoomId}`,
  roomMembers: (chatRoomId: UUID) => `${api}/chat-rooms/${chatRoomId}/members`,
  myRoomMembership: (chatRoomId: UUID) => `${api}/chat-rooms/${chatRoomId}/members/me`,
  roomDeletionSchedule: (chatRoomId: UUID) =>
    `${api}/chat-rooms/${chatRoomId}/deletion-schedule`,

  messages: (chatRoomId: UUID) => `${api}/chat-rooms/${chatRoomId}/messages`,
  message: (chatRoomId: UUID, messageId: UUID) =>
    `${api}/chat-rooms/${chatRoomId}/messages/${messageId}`,
  replies: (chatRoomId: UUID, replyToMessageId: UUID) =>
    `${api}/chat-rooms/${chatRoomId}/messages/${replyToMessageId}/replies`,
  messageImages: () => `${api}/message-images`,
  messageFiles: () => `${api}/message-files`,
  messageFile: (chatRoomId: UUID, fileId: UUID) => `${api}/chat-rooms/${chatRoomId}/files/${fileId}`,
  messageImage: (chatRoomId: UUID, imageId: UUID) => `${api}/chat-rooms/${chatRoomId}/images/${imageId}`,
  reaction: (chatRoomId: UUID, messageId: UUID, emoji: string) =>
    `${api}/chat-rooms/${chatRoomId}/messages/${messageId}/reactions/${emoji}`,
  messageSearch: () => `${api}/messages/search`,
  readState: (chatRoomId: UUID) => `${api}/chat-rooms/${chatRoomId}/read-state`,
  unreadCount: (chatRoomId: UUID) => `${api}/chat-rooms/${chatRoomId}/unread-count`,
} as const
