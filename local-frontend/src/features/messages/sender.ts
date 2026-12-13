import type { UUID } from '@/shared/types/api'

export const senderLabel = (senderId: UUID, isMine: boolean) =>
  isMine ? '나' : `사용자 ${senderId.slice(-4)}`

export const senderInitials = (senderId: UUID, isMine: boolean) =>
  isMine ? '나' : senderId.slice(-2).toUpperCase()
