import { useAuthStore } from '@/features/auth/authStore'
import type { UUID } from '@/shared/types/api'
import type { MessageSentRealtimePayload } from '@/shared/types/realtime'
import { sleep } from '@/shared/utils/sleep'
import { claimAcrossTabs } from './claimAcrossTabs'
import { describeMessage, loadNames } from './messageText'
import { useNotificationSettingsStore } from './notificationSettingsStore'
import { playSound } from './notificationSound'
import { showMessageNotification } from './systemNotifications'

/* 사용자가 보고 있는 탭이 먼저 메시지를 맡도록 나머지 탭이 기다리는 시간 */
const yieldMs = 500
const messageClaimMs = 10_000
const soundGapMs = 2_000

type MessageAlert = {
  message: MessageSentRealtimePayload
  userId: UUID | null
  isRoomOpen: boolean
  onOpenRoom: (roomId: UUID) => void
}

const ringAndShow = async ({ message, onOpenRoom }: MessageAlert, isAttending: boolean) => {
  const { isSystemOn, isSoundOn, availability } = useNotificationSettingsStore.getState()
  const shouldRing = isSoundOn && (await claimAcrossTabs('pabal.sound', soundGapMs))
  const hasRung = shouldRing && (await playSound())

  if (!isAttending && isSystemOn && availability === 'granted') {
    showMessageNotification({
      ...describeMessage(message),
      roomId: message.chatRoomId,
      /* 소리를 내지 못한 탭에서는 운영체제의 알림음이 대신한다 */
      silent: !shouldRing || hasRung,
      onOpen: () => onOpenRoom(message.chatRoomId),
    })
  }
}

/* 소리가 나기를 기다리는 동안 다음 메시지가 앞지르면 같은 방의 알림이 옛 내용으로 덮인다 */
let lastDelivery: Promise<void> = Promise.resolve()

/* 화면 안의 알림(toast)과 별개로, 소리를 내고 Pabal을 보고 있지 않으면 시스템 알림을 띄운다.
   읽음 처리는 탭이 가려져 있어도 열린 방을 기준으로 하므로 여기서 바꾸지 않는다 */
export const alertMessage = async (alert: MessageAlert) => {
  const { message, userId, isRoomOpen } = alert
  const isAttending = !document.hidden && document.hasFocus()

  if (!isAttending) {
    await Promise.all([loadNames(message), sleep(yieldMs)])
  }

  /* 같은 사용자가 연 여러 탭이 같은 메시지를 받는다. 보고 있는 탭은 알릴 것이 없어도 맡아서 나머지를 막는다 */
  const isClaimed = await claimAcrossTabs(`pabal.message.${userId}.${message.messageId}`, messageClaimMs)

  if (!isClaimed || (isAttending && isRoomOpen) || useAuthStore.getState().userId !== userId) {
    return
  }

  /* 앞의 알림이 실패해도 다음 알림은 나가야 한다 */
  const deliver = () => ringAndShow(alert, isAttending)
  lastDelivery = lastDelivery.then(deliver, deliver)
  await lastDelivery
}
