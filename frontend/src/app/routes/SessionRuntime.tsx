import { useEffect } from 'react'
import { Outlet } from 'react-router'
import { useAuthStore } from '@/features/auth/authStore'
import { useMessageStore } from '@/features/messages/messageStore'
import { RealtimeBridge } from '@/features/realtime/RealtimeBridge'
import { useRoomStore } from '@/features/rooms/roomStore'
import { useUserStore } from '@/features/users/userStore'

/* 화면을 옮겨도 실시간 연결이 끊기지 않도록 모든 section의 바깥에 둔다 */
export function SessionRuntime() {
  const accessToken = useAuthStore((state) => state.accessToken)
  const resetRooms = useRoomStore((state) => state.resetRooms)
  const resetMessages = useMessageStore((state) => state.resetMessages)
  const resetUsers = useUserStore((state) => state.resetUsers)

  useEffect(() => {
    resetRooms()
    resetMessages()
    resetUsers()
  }, [accessToken, resetMessages, resetRooms, resetUsers])

  return (
    <>
      <RealtimeBridge />
      <Outlet />
    </>
  )
}
