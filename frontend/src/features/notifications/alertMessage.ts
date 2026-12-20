import { useAuthStore } from '@/features/auth/authStore'
import { useRoomStore } from '@/features/rooms/roomStore'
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
  onOpenRoom: (roomId: UUID) => void
}

const isAttending = () => !document.hidden && document.hasFocus()

const isReading = (roomId: UUID) => isAttending() && useRoomStore.getState().activeRoomId === roomId

const ringAndShow = async ({ message, onOpenRoom }: MessageAlert, wasAttending: boolean) => {
  const { isSystemOn, isSoundOn, availability } = useNotificationSettingsStore.getState()
  const shouldRing = isSoundOn && (await claimAcrossTabs('pabal.sound', soundGapMs))
  const hasRung = shouldRing && (await playSound())

  /* 소리를 내는 동안 돌아왔으면 띄우지 않는다. 이미 띄운 알림만 focus를 받을 때 닫힌다 */
  if (!wasAttending && !isAttending() && isSystemOn && availability === 'granted') {
    showMessageNotification({
      ...describeMessage(message),
      roomId: message.chatRoomId,
      /* 소리를 내지 못한 탭에서는 운영체제의 알림음이 대신한다 */
      silent: !shouldRing || hasRung,
      onOpen: () => onOpenRoom(message.chatRoomId),
    })
  }
}

/* 같은 사용자가 연 여러 탭이 같은 메시지를 받는다. 이 탭이 알릴 차례인지 돌려준다 */
const claimMessage = async ({ message, userId }: MessageAlert, wasAttending: boolean) => {
  if (!wasAttending) {
    await Promise.all([loadNames(message), sleep(yieldMs)])
  }
  return claimAcrossTabs(`pabal.message.${userId}.${message.messageId}`, messageClaimMs)
}

/* 이름이나 소리를 기다리는 동안 다음 메시지가 앞지르면 같은 방의 알림이 옛 내용으로 덮인다.
   그래서 기다리기 전에, 메시지가 온 순서대로 줄을 세운다 */
let lastDelivery: Promise<void> = Promise.resolve()

/* 화면 안의 알림(toast)과 별개로, 소리를 내고 Pabal을 보고 있지 않으면 시스템 알림을 띄운다.
   읽음 처리는 탭이 가려져 있어도 열린 방을 기준으로 하므로 여기서 바꾸지 않는다 */
export const alertMessage = (alert: MessageAlert) => {
  const { message, userId } = alert
  const wasAttending = isAttending()
  const wasReading = isReading(message.chatRoomId)
  /* 보고 있는 탭은 알릴 것이 없어도 맡아서 나머지를 막는다 */
  const claimed = claimMessage(alert, wasAttending).catch(() => false)

  const deliver = async () => {
    const isClaimed = await claimed

    /* 기다리는 동안 그 방으로 돌아왔거나 사용자를 바꿨으면 알릴 것이 없다 */
    if (
      isClaimed &&
      !wasReading &&
      !isReading(message.chatRoomId) &&
      useAuthStore.getState().userId === userId
    ) {
      await ringAndShow(alert, wasAttending)
    }
  }

  /* 앞의 알림이 실패해도 다음 알림은 나가야 한다 */
  lastDelivery = lastDelivery.then(deliver, deliver)
}
