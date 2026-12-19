import { useEffect, type ReactNode } from 'react'
import { Outlet } from 'react-router'
import { AppShell } from '@/app/layout/AppShell'
import type { AppSection } from '@/app/sections'
import { useAuthStore } from '@/features/auth/authStore'
import { useRoomStore } from '@/features/rooms/roomStore'
import { useAppNavigation } from './useAppNavigation'

type SectionLayoutProps = {
  section: AppSection
  sidebar: ReactNode
}

export function SectionLayout({ section, sidebar }: SectionLayoutProps) {
  const hasSession = useAuthStore((state) => state.accessToken !== null)
  const unreadTotal = useRoomStore((state) =>
    state.rooms.reduce((total, room) => total + room.unreadCount, 0),
  )
  const hideActiveRoom = useRoomStore((state) => state.hideActiveRoom)
  const { goToSection, goToRoom, goToMessage } = useAppNavigation()

  /* 메시지 화면이 아니면 방이 보이지 않으므로 새 메시지를 알려야 한다 */
  useEffect(() => {
    if (section !== 'messages') {
      hideActiveRoom()
    }
  }, [hideActiveRoom, section])

  return (
    <AppShell
      activeSection={section}
      unreadTotal={unreadTotal}
      hasSession={hasSession}
      sidebar={sidebar}
      onSelectSection={goToSection}
      onOpenRoom={goToRoom}
      onOpenMessage={goToMessage}
    >
      <Outlet />
    </AppShell>
  )
}
