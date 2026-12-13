import { AtSignIcon } from 'lucide-react'
import { MentionText } from '@/features/users/components/MentionText'
import type { RoomResponse, UUID } from '@/shared/types/api'
import { Badge } from '@/shared/ui/badge'
import { SidebarMenu, SidebarMenuButton, SidebarMenuItem, useSidebar } from '@/shared/ui/sidebar'
import { lastMessageText, roomDisplayName } from '../roomName'
import { RoomAvatar } from './RoomAvatar'

type RoomMenuProps = {
  rooms: RoomResponse[]
  activeRoomId?: UUID | null
  emptyText: string
  onSelectRoom: (roomId: UUID) => void
}

export function RoomMenu({ rooms, activeRoomId = null, emptyText, onSelectRoom }: RoomMenuProps) {
  const { setOpenMobile } = useSidebar()

  if (rooms.length === 0) {
    return <p className="px-2 py-1.5 text-sm text-muted-foreground">{emptyText}</p>
  }

  return (
    <SidebarMenu>
      {rooms.map((room) => (
        <SidebarMenuItem key={room.roomId}>
          <SidebarMenuButton
            size="lg"
            isActive={room.roomId === activeRoomId}
            aria-current={room.roomId === activeRoomId ? 'page' : undefined}
            onClick={() => {
              setOpenMobile(false)
              onSelectRoom(room.roomId)
            }}
          >
            <RoomAvatar room={room} />
            <span className="grid min-w-0 flex-1">
              <span className="truncate">{roomDisplayName(room)}</span>
              <span className="truncate text-xs text-muted-foreground">
                <MentionText content={lastMessageText(room)} highlight={false} />
              </span>
            </span>
            {room.hasUnreadMention && (
              <Badge>
                <AtSignIcon aria-hidden="true" />
                <span className="sr-only">나를 멘션함</span>
              </Badge>
            )}
            {room.unreadCount > 0 && (
              <Badge>
                {room.unreadCount}
                <span className="sr-only">개 안 읽음</span>
              </Badge>
            )}
          </SidebarMenuButton>
        </SidebarMenuItem>
      ))}
    </SidebarMenu>
  )
}
