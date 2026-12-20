import { MessageSquareIcon, TriangleAlertIcon } from 'lucide-react'
import { useAuthStore } from '@/features/auth/authStore'
import type { MessageTarget } from '@/features/messages/components/MessageList'
import { MessagePanel } from '@/features/messages/components/MessagePanel'
import { RoomPlaceholder } from '@/features/rooms/components/RoomPlaceholder'
import { useRoomStore } from '@/features/rooms/roomStore'
import type { UUID } from '@/shared/types/api'
import { Button } from '@/shared/ui/button'
import { useSidebar } from '@/shared/ui/sidebar'
import { Spinner } from '@/shared/ui/spinner'

type MessagesPageProps = {
  target: MessageTarget | null
  onOpenMessage: (roomId: UUID, sequence: number) => void
}

export function MessagesPage({ target, onOpenMessage }: MessagesPageProps) {
  const { isMobile, setOpenMobile } = useSidebar()
  const currentUserId = useAuthStore((state) => state.userId)
  const { rooms, activeRoomId, loadStatus, error, loadRooms } = useRoomStore()
  const activeRoom = rooms.find((room) => room.roomId === activeRoomId)

  if (activeRoom) {
    return (
      <MessagePanel
        key={activeRoom.roomId}
        room={activeRoom}
        currentUserId={currentUserId}
        target={target}
        onOpenMessage={onOpenMessage}
      />
    )
  }

  switch (loadStatus) {
    case 'loading':
      return (
        <RoomPlaceholder
          icon={<Spinner />}
          title="방 목록을 불러오는 중..."
          description="잠시만 기다려주세요."
        />
      )
    case 'error':
      return (
        <RoomPlaceholder
          icon={<TriangleAlertIcon />}
          title="방 목록을 불러오지 못했습니다"
          description={error?.message ?? '네트워크 상태를 확인한 뒤 다시 시도하세요.'}
          action={<Button onClick={() => void loadRooms()}>다시 시도</Button>}
        />
      )
    case 'ready':
      return (
        <RoomPlaceholder
          icon={<MessageSquareIcon />}
          title="채팅방을 선택하세요"
          description="사이드바에서 채널 또는 다이렉트 메시지를 선택하면 대화가 표시됩니다."
          action={isMobile && <Button onClick={() => setOpenMobile(true)}>채팅방 목록 열기</Button>}
        />
      )
  }
}
