import type { ReactNode } from 'react'
import { SearchIcon, SettingsIcon, SquarePenIcon } from 'lucide-react'
import { useSearchStore } from '@/features/search/searchStore'
import { IconButton } from '@/shared/components/IconButton'
import { Avatar, AvatarBadge, AvatarFallback } from '@/shared/ui/avatar'
import { Button } from '@/shared/ui/button'
import { Item, ItemActions, ItemContent, ItemDescription, ItemMedia, ItemTitle } from '@/shared/ui/item'
import { Kbd } from '@/shared/ui/kbd'
import { Sidebar, SidebarContent, SidebarFooter, SidebarHeader, useSidebar } from '@/shared/ui/sidebar'

type WorkspaceSidebarProps = {
  hasSession: boolean
  onOpenSettings: () => void
  children: ReactNode
}

const searchShortcut = /mac|iphone|ipad/i.test(navigator.userAgent) ? '⌘K' : 'Ctrl K'

export function WorkspaceSidebar({ hasSession, onOpenSettings, children }: WorkspaceSidebarProps) {
  const { setOpenMobile } = useSidebar()
  const openSearch = useSearchStore((state) => state.openSearch)

  return (
    <Sidebar
      collapsible="none"
      className="min-w-0 flex-1"
      role="complementary"
      aria-label="워크스페이스 사이드바"
    >
      <SidebarHeader className="gap-3 border-b p-3">
        <div className="flex items-center justify-between gap-2">
          <span className="truncate font-heading text-lg font-bold">아이누리</span>
          <IconButton label="새 메시지 (준비 중)" size="icon-sm" disabled>
            <SquarePenIcon />
          </IconButton>
        </div>
        <Button
          variant="outline"
          className="justify-start font-normal text-muted-foreground"
          aria-label="검색 또는 점프"
          aria-keyshortcuts="Meta+K Control+K"
          disabled={!hasSession}
          onClick={() => {
            setOpenMobile(false)
            openSearch()
          }}
        >
          <SearchIcon />
          검색 또는 점프
          <Kbd className="ml-auto">{searchShortcut}</Kbd>
        </Button>
      </SidebarHeader>
      <SidebarContent>{children}</SidebarContent>
      <SidebarFooter className="border-t">
        <Item size="xs">
          <ItemMedia>
            <Avatar>
              <AvatarFallback>우</AvatarFallback>
              {hasSession && <AvatarBadge />}
            </Avatar>
          </ItemMedia>
          <ItemContent>
            <ItemTitle>정우</ItemTitle>
            <ItemDescription>{hasSession ? '집중 모드' : '오프라인'}</ItemDescription>
          </ItemContent>
          <ItemActions>
            <IconButton
              label="계정 설정"
              size="icon-sm"
              onClick={() => {
                setOpenMobile(false)
                onOpenSettings()
              }}
            >
              <SettingsIcon />
            </IconButton>
          </ItemActions>
        </Item>
      </SidebarFooter>
    </Sidebar>
  )
}
