import type { UUID } from '@/shared/types/api'
import { toast } from '@/shared/ui/toast'

type Notification = {
  kind: 'info' | 'success' | 'warning' | 'error'
  title: string
  message?: string
  /* 같은 key의 알림은 새로 쌓이지 않고 기존 알림을 갱신한다 */
  key?: string
}

const roomMessageKey = (roomId: UUID) => `room-message:${roomId}`

export const notify = ({ kind, title, message, key }: Notification) => {
  toast.add({ id: key, type: kind, title, description: message })
}

export const notifyRoomMessage = (roomId: UUID) =>
  notify({ kind: 'info', title: 'New room message', message: roomId, key: roomMessageKey(roomId) })

export const dismissRoomMessage = (roomId: UUID) => toast.close(roomMessageKey(roomId))
