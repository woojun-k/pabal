import { ContactIcon } from 'lucide-react'
import { PageHeader } from '@/shared/components/PageHeader'
import type { UUID } from '@/shared/types/api'
import { Button } from '@/shared/ui/button'
import { Empty, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from '@/shared/ui/empty'
import { Item, ItemActions, ItemContent, ItemDescription, ItemMedia, ItemTitle } from '@/shared/ui/item'
import { roomDisplayName } from '../roomName'
import { useDirectRooms } from '../roomStore'
import { RoomTypeIcon } from './RoomTypeIcon'

type ContactsPanelProps = {
  onOpenRoom: (roomId: UUID) => void
}

export function ContactsPanel({ onOpenRoom }: ContactsPanelProps) {
  const directRooms = useDirectRooms()

  return (
    <>
      <PageHeader
        title="연락처"
        icon={<ContactIcon aria-hidden="true" />}
        description="다이렉트 메시지와 그룹 대화를 빠르게 엽니다"
      />
      {directRooms.length === 0 ? (
        <Empty>
          <EmptyHeader>
            <EmptyMedia variant="icon">
              <ContactIcon />
            </EmptyMedia>
            <EmptyTitle>연락처가 없습니다</EmptyTitle>
            <EmptyDescription>
              메시지 탭에서 다이렉트 메시지를 만들면 여기에 표시됩니다.
            </EmptyDescription>
          </EmptyHeader>
        </Empty>
      ) : (
        <ul className="grid grid-cols-[repeat(auto-fill,minmax(min(100%,18rem),1fr))] gap-3 overflow-y-auto p-6">
          {directRooms.map((room) => (
            <Item key={room.roomId} variant="outline" render={<li />}>
              <ItemMedia variant="icon">
                <RoomTypeIcon type={room.type} />
              </ItemMedia>
              <ItemContent>
                <ItemTitle>{roomDisplayName(room)}</ItemTitle>
                <ItemDescription>
                  {room.unreadCount > 0 ? `${room.unreadCount}개 안 읽음` : room.status}
                </ItemDescription>
              </ItemContent>
              <ItemActions>
                <Button variant="outline" size="sm" onClick={() => onOpenRoom(room.roomId)}>
                  메시지
                </Button>
              </ItemActions>
            </Item>
          ))}
        </ul>
      )}
    </>
  )
}
