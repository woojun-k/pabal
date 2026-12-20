import { useRoomStore } from '@/features/rooms/roomStore'
import type { UUID } from '@/shared/types/api'
import type { MessageSentRealtimePayload } from '@/shared/types/realtime'
import { alertMessage } from './alertMessage'
import { notifyMessage } from './notifications'
import { isRoomMuted, useNotificationSettingsStore } from './notificationSettingsStore'

/* 받은 메시지를 화면 안의 알림과 소리, 시스템 알림으로 알린다 */
export const announceMessage = (
  message: MessageSentRealtimePayload,
  userId: UUID | null,
  onOpenRoom: (roomId: UUID) => void,
) => {
  if (isRoomMuted(useNotificationSettingsStore.getState(), userId, message.chatRoomId)) {
    return
  }

  const isRoomOpen = message.chatRoomId === useRoomStore.getState().activeRoomId

  if (!isRoomOpen) {
    notifyMessage(message, userId, onOpenRoom)
  }
  void alertMessage({ message, userId, isRoomOpen, onOpenRoom })
}
