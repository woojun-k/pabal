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
import { NewDirectForm } from './NewDirectForm'
import { RoomGroup } from './RoomGroup'
import { RoomMenu } from './RoomMenu'

type RoomSidebarProps = {
  onSelectRoom: (roomId: UUID) => void
  onStartDirect: (participantId: UUID) => void
}

export function RoomSidebar({ onSelectRoom, onStartDirect }: RoomSidebarProps) {
  const { rooms, activeRoomId, isFetching, error, loadRooms } = useRoomStore()
  const { setOpenMobile } = useSidebar()
  const [isDirectOpen, setIsDirectOpen] = useState(true)
  const [isCreateOpen, setIsCreateOpen] = useState(false)
  const isFormVisible = isDirectOpen && isCreateOpen
  const channels = useMemo(() => rooms.filter((room) => room.type === 'CHANNEL'), [rooms])
  const directRooms = useDirectRooms()

  /* 입력란은 목록 안에 있어서 접혀 있으면 목록부터 펼친다 */
  const toggleForm = () => {
    setIsDirectOpen(true)
    setIsCreateOpen(!isFormVisible)
  }

  const handleStartDirect = (participantId: UUID) => {
    setIsCreateOpen(false)
    setOpenMobile(false)
    onStartDirect(participantId)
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
        isOpen={isDirectOpen}
        onOpenChange={setIsDirectOpen}
        action={
          <SidebarGroupAction
            aria-label="새 대화"
            aria-expanded={isFormVisible}
            onClick={toggleForm}
          >
            <PlusIcon />
          </SidebarGroupAction>
        }
      >
        {isCreateOpen && <NewDirectForm onSubmit={handleStartDirect} />}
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
