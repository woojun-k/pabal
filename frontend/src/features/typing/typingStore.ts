import { create } from 'zustand'
import type { UUID } from '@/shared/types/api'
import type { TypingEventPayload } from '@/shared/types/realtime'

/* 보내는 쪽은 입력하는 동안 3초마다 다시 알린다. 중지 알림을 놓쳐도 표시가 남지 않도록 그보다 길게 기다렸다가 지운다 */
const expireMs = 6_000

type TypingState = {
  /* 지금 보는 방에서 입력 중인 다른 사용자 */
  userIds: UUID[]
  applyTypingEvent: (event: TypingEventPayload) => void
  resetTyping: () => void
}

const expirations = new Map<UUID, number>()

export const useTypingStore = create<TypingState>((set) => {
  const remove = (userId: UUID) => {
    window.clearTimeout(expirations.get(userId))
    expirations.delete(userId)
    set((state) =>
      state.userIds.includes(userId) ? { userIds: state.userIds.filter((id) => id !== userId) } : state,
    )
  }

  return {
    userIds: [],

    applyTypingEvent: ({ userId, status }) => {
      if (status === 'STOPPED') {
        remove(userId)
        return
      }

      window.clearTimeout(expirations.get(userId))
      expirations.set(userId, window.setTimeout(() => remove(userId), expireMs))
      set((state) => (state.userIds.includes(userId) ? state : { userIds: [...state.userIds, userId] }))
    },

    resetTyping: () => {
      expirations.forEach((timer) => window.clearTimeout(timer))
      expirations.clear()
      set({ userIds: [] })
    },
  }
})
