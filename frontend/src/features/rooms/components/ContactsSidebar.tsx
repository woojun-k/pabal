import type { UUID } from '@/shared/types/api'
import { useDirectRooms } from '../roomStore'
import { RoomGroup } from './RoomGroup'
import { RoomMenu } from './RoomMenu'

type ContactsSidebarProps = {
  onSelectRoom: (roomId: UUID) => void
}

export function ContactsSidebar({ onSelectRoom }: ContactsSidebarProps) {
  const directRooms = useDirectRooms()

  return (
    <section aria-label="연락처">
      <RoomGroup label={`다이렉트 메시지 (${directRooms.length})`}>
        <RoomMenu rooms={directRooms} emptyText="아직 연락처가 없습니다." onSelectRoom={onSelectRoom} />
      </RoomGroup>
    </section>
  )
}
