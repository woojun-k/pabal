import { useAuthStore } from '@/features/auth/authStore'
import { useRoomStore } from '@/features/rooms/roomStore'
import type { UUID } from '@/shared/types/api'
import type { MessageSentRealtimePayload } from '@/shared/types/realtime'
import { toast } from '@/shared/ui/toast'
import { mentionsUser } from '@/shared/utils/mentions'
import { describeMessage, loadNames } from './messageText'

type Notification = {
  kind: 'info' | 'success' | 'warning' | 'error'
  title: string
  message?: string
  /* 같은 key의 알림은 새로 쌓이지 않고 기존 알림을 갱신한다 */
  key?: string
  /* 알림을 눌렀을 때 할 일 */
  onOpen?: () => void
}

const roomMessageKey = (roomId: UUID) => `room-message:${roomId}`

export const notify = ({ kind, title, message, key, onOpen }: Notification) => {
  toast.add({ id: key, type: kind, title, description: message, data: { onOpen } })
}

/* 이름을 기다리는 동안 다음 메시지가 앞지르면 같은 방의 알림이 옛 내용으로 덮인다 */
let lastMessage: Promise<void> = Promise.resolve()

export const notifyMessage = (
  message: MessageSentRealtimePayload,
  userId: UUID | null,
  onOpenRoom: (roomId: UUID) => void,
) => {
  const roomId = message.chatRoomId
  const named = loadNames(message)
  const show = async () => {
    await named

    /* 그사이 방을 열었거나 사용자를 바꿨으면 보여 줄 것이 없다 */
    if (useRoomStore.getState().activeRoomId === roomId || useAuthStore.getState().userId !== userId) {
      return
    }

    const { title, body } = describeMessage(message)
    notify({
      kind: 'info',
      title: mentionsUser(message.content, userId) ? `${title} · 나를 멘션함` : title,
      message: body,
      key: roomMessageKey(roomId),
      onOpen: () => onOpenRoom(roomId),
    })
  }

  lastMessage = lastMessage.then(show, show)
}

/* 채널이 삭제되면 삭제 event와 구독 해제 알림이 함께 오므로 하나만 보여준다 */
export const notifyRoomClosed = (roomId: UUID, title: string, message: string) =>
  notify({ kind: 'warning', title, message, key: `room-closed:${roomId}` })

export const dismissRoomMessage = (roomId: UUID) => toast.close(roomMessageKey(roomId))
