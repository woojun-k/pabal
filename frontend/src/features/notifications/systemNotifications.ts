import type { UUID } from '@/shared/types/api'

type MessageNotification = {
  roomId: UUID
  title: string
  body: string
  silent: boolean
  onOpen: () => void
}

/* 참조를 잃은 알림은 브라우저가 치워서 눌러도 반응하지 않을 수 있다 */
const shown = new Map<UUID, Notification>()

export const showMessageNotification = ({ roomId, title, body, silent, onOpen }: MessageNotification) => {
  /* renotify가 없으면 같은 방의 다음 메시지는 배너 없이 내용만 바뀐다. TypeScript의 DOM 타입에는 아직 없다 */
  const options: NotificationOptions & { renotify: boolean } = {
    body,
    silent,
    tag: `pabal.room.${roomId}`,
    renotify: true,
  }

  try {
    const notification = new Notification(title, options)
    notification.onclick = () => {
      window.focus()
      notification.close()
      onOpen()
    }
    shown.set(roomId, notification)
  } catch {
    /* 화면 안의 알림은 따로 나가므로 시스템 알림만 건너뛴다 */
  }
}

/* 운영체제가 막고 있으면 바로 알아챌 수 있도록 켜자마자 하나를 보여준다 */
export const showEnabledNotification = () => {
  try {
    new Notification('알림을 켰습니다', {
      body: '다른 창이나 탭을 보는 동안 새 메시지를 이렇게 알려 드립니다.',
      tag: 'pabal.enabled',
    })
    return true
  } catch {
    return false
  }
}

export const closeMessageNotifications = () => {
  shown.forEach((notification) => notification.close())
  shown.clear()
}
