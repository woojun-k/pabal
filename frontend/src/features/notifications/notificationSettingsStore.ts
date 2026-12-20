import { create } from 'zustand'
import type { UUID } from '@/shared/types/api'
import { showEnabledNotification } from './systemNotifications'

/* 알림 권한이 브라우저에 속하므로 설정도 계정이 아니라 브라우저에 저장한다 */
export const settingsKey = 'pabal.notification-settings'

type NotificationSettings = {
  isSystemOn: boolean
  isSoundOn: boolean
  /* 알림을 끈 방. 한 브라우저에서 여러 계정을 쓸 수 있으므로 계정마다 따로 둔다 */
  mutedRooms: string[]
}

/* insecure: 브라우저는 HTTPS나 localhost가 아닌 주소의 알림을 묻지 않고 막는다 */
type SystemAvailability = NotificationPermission | 'unsupported' | 'insecure'

type NotificationSettingsState = NotificationSettings & {
  availability: SystemAvailability
  /* 권한을 묻는 창은 사용자가 누른 자리에서만 열 수 있다 */
  turnOnSystem: () => Promise<void>
  turnOffSystem: () => void
  setSoundOn: (isSoundOn: boolean) => void
  setRoomMuted: (userId: UUID, roomId: UUID, isMuted: boolean) => void
  refresh: () => void
}

const mutedRoomKey = (userId: UUID, roomId: UUID) => `${userId}:${roomId}`

export const isRoomMuted = ({ mutedRooms }: NotificationSettings, userId: UUID | null, roomId: UUID) =>
  userId !== null && mutedRooms.includes(mutedRoomKey(userId, roomId))

/* 저장소를 쓸 수 없거나 값이 깨졌으면 기본값을 쓴다 */
const loadSettings = (): NotificationSettings => {
  try {
    const parsed = JSON.parse(localStorage.getItem(settingsKey) ?? '{}') as Partial<NotificationSettings> | null
    return {
      isSystemOn: parsed?.isSystemOn === true,
      isSoundOn: parsed?.isSoundOn !== false,
      mutedRooms: Array.isArray(parsed?.mutedRooms) ? parsed.mutedRooms : [],
    }
  } catch {
    return { isSystemOn: false, isSoundOn: true, mutedRooms: [] }
  }
}

/* Android Chrome에는 Notification이 있지만 만들면 실패한다. 만들어 보기 전에는 알 수 없다 */
let hasFailedToShow = false

const readAvailability = (): SystemAvailability => {
  if (!window.isSecureContext) {
    return 'insecure'
  }
  return hasFailedToShow || !('Notification' in window) ? 'unsupported' : Notification.permission
}

export const useNotificationSettingsStore = create<NotificationSettingsState>((set, get) => {
  const save = (changed: Partial<NotificationSettings>) => {
    const { isSystemOn, isSoundOn, mutedRooms } = { ...get(), ...changed }
    const settings: NotificationSettings = { isSystemOn, isSoundOn, mutedRooms }
    set(settings)

    try {
      localStorage.setItem(settingsKey, JSON.stringify(settings))
    } catch {
      /* 저장하지 못해도 새로고침하기 전까지는 쓸 수 있다 */
    }
  }

  return {
    ...loadSettings(),
    availability: readAvailability(),

    turnOnSystem: async () => {
      const permission = await Notification.requestPermission()

      if (permission === 'granted') {
        hasFailedToShow = !showEnabledNotification()
        save({ isSystemOn: !hasFailedToShow })
      }
      set({ availability: readAvailability() })
    },

    turnOffSystem: () => save({ isSystemOn: false }),

    setSoundOn: (isSoundOn) => save({ isSoundOn }),

    setRoomMuted: (userId, roomId, isMuted) => {
      const key = mutedRoomKey(userId, roomId)
      const others = get().mutedRooms.filter((muted) => muted !== key)
      save({ mutedRooms: isMuted ? [...others, key] : others })
    },

    refresh: () => set({ ...loadSettings(), availability: readAvailability() }),
  }
})
