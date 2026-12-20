import {
  ContactIcon,
  MessageSquareIcon,
  PanelLeftIcon,
  PlusIcon,
  SettingsIcon,
  type LucideIcon,
} from 'lucide-react'
import type { AppSection } from '@/app/sections'
import { Avatar, AvatarFallback } from '@/shared/ui/avatar'
import { Badge } from '@/shared/ui/badge'
import {
  Sidebar,
  SidebarContent,
  SidebarFooter,
  SidebarGroup,
  SidebarHeader,
  SidebarMenu,
  SidebarMenuButton,
  SidebarMenuItem,
  SidebarSeparator,
  useSidebar,
} from '@/shared/ui/sidebar'

const sections: Array<{ id: AppSection; label: string; icon: LucideIcon }> = [
  { id: 'messages', label: '메시지', icon: MessageSquareIcon },
  { id: 'contacts', label: '연락처', icon: ContactIcon },
  { id: 'settings', label: '설정', icon: SettingsIcon },
]

/* 워크스페이스 목록 API가 없어 고정된 값을 보여준다 */
const otherWorkspaces = [
  { initials: 'SP', name: '사이드 프로젝트' },
  { initials: '스', name: '스터디' },
]

type WorkspaceRailProps = {
  activeSection: AppSection
  unreadTotal: number
  hasSession: boolean
  onSelectSection: (section: AppSection) => void
}

export function WorkspaceRail({ activeSection, unreadTotal, hasSession, onSelectSection }: WorkspaceRailProps) {
  const { isMobile, open, openMobile, setOpen, setOpenMobile, toggleSidebar } = useSidebar()
  const isOpen = isMobile ? openMobile : open
  const toggleLabel = isOpen ? '사이드바 닫기' : '사이드바 열기'

  const handleSelect = (section: AppSection) => {
    setOpen(true)
    /* 설정은 본문이 목적지라 모바일에서 사이드바를 닫는다. 나머지는 목록에서 고를 것이 남아 있다 */
    if (section === 'settings') {
      setOpenMobile(false)
    }
    onSelectSection(section)
  }

  return (
    <Sidebar
      collapsible="none"
      className="w-[calc(3rem+1px)] shrink-0 border-r"
      role="navigation"
      aria-label="워크스페이스 내비게이션"
    >
      <SidebarHeader>
        {/* 사이드바를 접어도 이 줄은 남으므로 여기서 다시 열 수 있다 */}
        <SidebarMenu>
          <SidebarMenuItem>
            <SidebarMenuButton
              tooltip={{ children: toggleLabel, hidden: false }}
              aria-label={toggleLabel}
              aria-expanded={isOpen}
              onClick={toggleSidebar}
            >
              <PanelLeftIcon />
            </SidebarMenuButton>
          </SidebarMenuItem>
        </SidebarMenu>
        <Avatar>
          <AvatarFallback className="bg-sidebar-primary text-sidebar-primary-foreground">아</AvatarFallback>
        </Avatar>
        {otherWorkspaces.map((workspace) => (
          <Avatar key={workspace.name} title={workspace.name}>
            <AvatarFallback>{workspace.initials}</AvatarFallback>
          </Avatar>
        ))}
        <SidebarMenu>
          <SidebarMenuItem>
            <SidebarMenuButton aria-label="워크스페이스 추가 (준비 중)" disabled>
              <PlusIcon />
            </SidebarMenuButton>
          </SidebarMenuItem>
        </SidebarMenu>
      </SidebarHeader>
      <SidebarSeparator className="mx-0" />
      <SidebarContent>
        <SidebarGroup>
          <SidebarMenu className="gap-1">
            {sections.map(({ id, label, icon: Icon }) => (
              <SidebarMenuItem key={id}>
                <SidebarMenuButton
                  tooltip={{ children: label, hidden: false }}
                  aria-label={label}
                  aria-current={id === activeSection ? 'page' : undefined}
                  isActive={id === activeSection}
                  onClick={() => handleSelect(id)}
                >
                  <Icon />
                </SidebarMenuButton>
                {id === 'messages' && unreadTotal > 0 && (
                  <Badge className="pointer-events-none absolute -top-1.5 -right-1.5 h-4 min-w-4 px-1">
                    {unreadTotal}
                  </Badge>
                )}
              </SidebarMenuItem>
            ))}
          </SidebarMenu>
        </SidebarGroup>
      </SidebarContent>
      <SidebarFooter className="items-center px-0">
        <Badge variant={hasSession ? 'default' : 'outline'}>{hasSession ? 'on' : 'off'}</Badge>
      </SidebarFooter>
    </Sidebar>
  )
}
