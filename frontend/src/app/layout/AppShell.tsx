import type { CSSProperties, ReactNode } from 'react'
import type { AppSection } from '@/app/sections'
import { SearchDialog } from '@/features/search/components/SearchDialog'
import type { UUID } from '@/shared/types/api'
import { Sidebar, SidebarInset, SidebarProvider } from '@/shared/ui/sidebar'
import { WorkspaceRail } from './WorkspaceRail'
import { WorkspaceSidebar } from './WorkspaceSidebar'

type AppShellProps = {
  activeSection: AppSection
  unreadTotal: number
  hasSession: boolean
  sidebar: ReactNode
  children: ReactNode
  onSelectSection: (section: AppSection) => void
  onOpenRoom: (roomId: UUID) => void
  onOpenMessage: (roomId: UUID, sequence: number) => void
}

export function AppShell({
  activeSection,
  unreadTotal,
  hasSession,
  sidebar,
  children,
  onSelectSection,
  onOpenRoom,
  onOpenMessage,
}: AppShellProps) {
  return (
    <SidebarProvider className="h-svh" style={{ '--sidebar-width': '20rem' } as CSSProperties}>
      <Sidebar collapsible="icon" className="overflow-hidden">
        {/* 모바일에서는 시트로 그려져 Sidebar의 className이 적용되지 않으므로 가로 배치를 안쪽에서 정한다 */}
        <div className="flex size-full">
          <WorkspaceRail
            activeSection={activeSection}
            unreadTotal={unreadTotal}
            hasSession={hasSession}
            onSelectSection={onSelectSection}
          />
          <WorkspaceSidebar hasSession={hasSession} onOpenSettings={() => onSelectSection('settings')}>
            {sidebar}
          </WorkspaceSidebar>
        </div>
      </Sidebar>
      <SidebarInset className="min-h-0 min-w-0">{children}</SidebarInset>
      <SearchDialog enabled={hasSession} onOpenRoom={onOpenRoom} onOpenMessage={onOpenMessage} />
    </SidebarProvider>
  )
}
