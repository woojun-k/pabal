import { AtSignIcon, BellOffIcon } from 'lucide-react'
import { useAuthStore } from '@/features/auth/authStore'
import { isRoomMuted, useNotificationSettingsStore } from '@/features/notifications/notificationSettingsStore'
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
  const userId = useAuthStore((state) => state.userId)
  const notificationSettings = useNotificationSettingsStore()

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
              <span className="flex min-w-0 items-center gap-1.5">
                <span className="truncate">{roomDisplayName(room)}</span>
                {isRoomMuted(notificationSettings, userId, room.roomId) && (
                  <>
                    <BellOffIcon aria-hidden="true" className="size-3.5 shrink-0 text-muted-foreground" />
                    <span className="sr-only">알림 꺼짐</span>
                  </>
                )}
              </span>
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
