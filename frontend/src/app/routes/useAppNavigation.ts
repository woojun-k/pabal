import { useCallback } from 'react'
import { useLocation, useNavigate } from 'react-router'
import type { AppSection } from '@/app/sections'
import { useAuthStore } from '@/features/auth/authStore'
import { useRoomStore } from '@/features/rooms/roomStore'
import type { UUID } from '@/shared/types/api'
import { contactsPath, messagePath, newDirectPath, roomPath, roomsPath, settingsPath } from './paths'

export function useAppNavigation() {
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const hasSession = useAuthStore((state) => state.accessToken !== null)
  const lastRoomId = useRoomStore((state) => state.lastRoomId)

  /* 이미 있는 화면을 다시 누르면 뒤로가기 이력을 쌓지 않는다 */
  const goTo = useCallback(
    (destination: string) => navigate(destination, { replace: destination === pathname }),
    [navigate, pathname],
  )

  const goToSection = useCallback(
    (section: AppSection) => {
      if (!hasSession) {
        navigate(settingsPath(), { replace: true })
        return
      }

      const destinations: Record<AppSection, string> = {
        messages: lastRoomId ? roomPath(lastRoomId) : roomsPath(),
        contacts: contactsPath(),
        settings: settingsPath(),
      }
      goTo(destinations[section])
    },
    [lastRoomId, goTo, hasSession, navigate],
  )

  const goToRoom = useCallback((roomId: UUID) => goTo(roomPath(roomId)), [goTo])

  const goToMessage = useCallback(
    (roomId: UUID, sequence: number) =>
      navigate(messagePath(roomId, sequence), { replace: roomPath(roomId) === pathname }),
    [navigate, pathname],
  )

  const goToNewDirect = useCallback((participantId: UUID) => goTo(newDirectPath(participantId)), [goTo])

  return { goToSection, goToRoom, goToMessage, goToNewDirect }
}
