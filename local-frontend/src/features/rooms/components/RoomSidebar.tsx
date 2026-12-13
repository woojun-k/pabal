import { useMemo, useState } from 'react'
import { PlusIcon, RefreshCwIcon } from 'lucide-react'
import type { UUID } from '@/shared/types/api'
import { Alert, AlertDescription } from '@/shared/ui/alert'
import {
  SidebarGroupAction,
  SidebarMenu,
  SidebarMenuButton,
  SidebarMenuItem,
  useSidebar,
} from '@/shared/ui/sidebar'
import { Spinner } from '@/shared/ui/spinner'
import { useDirectRooms, useRoomStore } from '../roomStore'
import { CreateDirectRoomForm } from './CreateDirectRoomForm'
import { RoomGroup } from './RoomGroup'
import { RoomMenu } from './RoomMenu'

type RoomSidebarProps = {
  onSelectRoom: (roomId: UUID) => void
}

export function RoomSidebar({ onSelectRoom }: RoomSidebarProps) {
  const { rooms, activeRoomId, isFetching, error, loadRooms } = useRoomStore()
  const { setOpenMobile } = useSidebar()
  const [isCreateOpen, setIsCreateOpen] = useState(false)
  const channels = useMemo(() => rooms.filter((room) => room.type === 'CHANNEL'), [rooms])
  const directRooms = useDirectRooms()

  const handleCreated = (roomId: UUID) => {
    setIsCreateOpen(false)
    setOpenMobile(false)
    onSelectRoom(roomId)
  }

  return (
    <section aria-label="채팅방">
      <RoomGroup label="채널">
        <RoomMenu
          rooms={channels}
          activeRoomId={activeRoomId}
          emptyText="목록이 없습니다."
          onSelectRoom={onSelectRoom}
        />
        <SidebarMenu>
          <SidebarMenuItem>
            <SidebarMenuButton disabled={isFetching} onClick={() => void loadRooms()}>
              {isFetching ? <Spinner /> : <RefreshCwIcon />}
              <span>{isFetching ? '새로고침 중' : '채널 새로고침'}</span>
            </SidebarMenuButton>
          </SidebarMenuItem>
        </SidebarMenu>
      </RoomGroup>

      <RoomGroup
        label="다이렉트 메시지"
        action={
          <SidebarGroupAction
            aria-label="새 대화"
            aria-expanded={isCreateOpen}
            onClick={() => setIsCreateOpen((value) => !value)}
          >
            <PlusIcon />
          </SidebarGroupAction>
        }
      >
        {isCreateOpen && <CreateDirectRoomForm onCreated={handleCreated} />}
        <RoomMenu
          rooms={directRooms}
          activeRoomId={activeRoomId}
          emptyText="목록이 없습니다."
          onSelectRoom={onSelectRoom}
        />
      </RoomGroup>

      {error && (
        <Alert variant="destructive" className="mx-2 w-auto">
          <AlertDescription>{error.message}</AlertDescription>
        </Alert>
      )}
    </section>
  )
}
