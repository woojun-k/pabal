import { useEffect } from 'react'
import { Outlet } from 'react-router'
import { useAuthStore } from '@/features/auth/authStore'
import { useMessageStore } from '@/features/messages/messageStore'
import { useNotificationEffects } from '@/features/notifications/useNotificationEffects'
import { RealtimeBridge } from '@/features/realtime/RealtimeBridge'
import { useRoomStore } from '@/features/rooms/roomStore'
import { useSearchStore } from '@/features/search/searchStore'
import { useUserStore } from '@/features/users/userStore'
import { useAppNavigation } from './useAppNavigation'

/* 화면을 옮겨도 실시간 연결이 끊기지 않도록 모든 section의 바깥에 둔다 */
export function SessionRuntime() {
  const accessToken = useAuthStore((state) => state.accessToken)
  const resetRooms = useRoomStore((state) => state.resetRooms)
  const closeSearch = useSearchStore((state) => state.closeSearch)
  const resetMessages = useMessageStore((state) => state.resetMessages)
  const resetUsers = useUserStore((state) => state.resetUsers)
  const { goToRoom } = useAppNavigation()

  useNotificationEffects()

  useEffect(() => {
    resetRooms()
    resetMessages()
    closeSearch()
  }, [accessToken, closeSearch, resetMessages, resetRooms])

  /* 안쪽 화면의 effect가 먼저 실행되므로, 시작할 때 비우면 그 화면이 요청한 사용자를 버리게 된다.
     로그인 정보가 바뀌어 다음 effect가 실행되기 전에 비운다 */
  useEffect(() => () => resetUsers(), [accessToken, resetUsers])

  return (
    <>
      <RealtimeBridge onOpenRoom={goToRoom} />
      <Outlet />
    </>
  )
}
