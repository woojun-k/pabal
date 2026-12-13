import type { ReactNode } from 'react'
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
  const { goToSection } = useAppNavigation()

  return (
    <AppShell
      activeSection={section}
      unreadTotal={unreadTotal}
      hasSession={hasSession}
      sidebar={sidebar}
      onSelectSection={goToSection}
    >
      <Outlet />
    </AppShell>
  )
}
