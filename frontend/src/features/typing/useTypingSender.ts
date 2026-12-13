import { useCallback, useEffect, useRef } from 'react'
import { useAuthStore } from '@/features/auth/authStore'
import { useRealtimeStore } from '@/features/realtime/realtimeStore'
import type { UUID } from '@/shared/types/api'

/* 입력할 때마다 보내지 않고, 계속 입력하는 동안 이 간격으로만 다시 알린다 */
const resendMs = 3_000
const idleMs = 3_000

/* 이 방에서 입력 중인지를 다른 멤버에게 알린다 */
export function useTypingSender(chatRoomId: UUID) {
  const tenantId = useAuthStore((state) => state.tenantId)
  const startedAtRef = useRef<number | null>(null)
  const idleTimerRef = useRef<number | undefined>(undefined)

  const send = useCallback(
    (status: 'start' | 'stop') => {
      const { status: connection, sendTypingStart, sendTypingStop } = useRealtimeStore.getState()

      /* 놓쳐도 되는 정보이므로 연결되지 않았으면 보내지 않는다 */
      if (!tenantId || connection !== 'connected') {
        return
      }
      if (status === 'start') {
        sendTypingStart({ tenantId, chatRoomId })
      } else {
        sendTypingStop({ tenantId, chatRoomId })
      }
    },
    [chatRoomId, tenantId],
  )

  const stopTyping = useCallback(() => {
    window.clearTimeout(idleTimerRef.current)

    if (startedAtRef.current !== null) {
      startedAtRef.current = null
      send('stop')
    }
  }, [send])

  const keepTyping = useCallback(() => {
    const now = Date.now()

    if (startedAtRef.current === null || now - startedAtRef.current >= resendMs) {
      startedAtRef.current = now
      send('start')
    }

    window.clearTimeout(idleTimerRef.current)
    idleTimerRef.current = window.setTimeout(stopTyping, idleMs)
  }, [send, stopTyping])

  /* 방을 떠나면 바로 알린다 */
  useEffect(() => stopTyping, [stopTyping])

  return { keepTyping, stopTyping }
}
