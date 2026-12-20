import { useCallback, useMemo } from 'react'
import { Navigate, useLocation, useNavigate, useParams } from 'react-router'
import { MessagesPage } from '@/app/pages/MessagesPage'
import { useAuthStore } from '@/features/auth/authStore'
import { NewDirectPanel } from '@/features/messages/components/NewDirectPanel'
import { RoomSidebar } from '@/features/rooms/components/RoomSidebar'
import type { UUID } from '@/shared/types/api'
import { isUuid } from '@/shared/utils/uuid'
import { messageSequenceFrom, roomPath, roomsPath } from './paths'
import { useAppNavigation } from './useAppNavigation'
import { useRoomRouteSync } from './useRoomRouteSync'

export function MessagesRoute() {
  useRoomRouteSync()
  const { goToMessage } = useAppNavigation()
  const { search, key } = useLocation()
  const sequence = messageSequenceFrom(search)
  /* 같은 메시지를 다시 골라도 이동하도록 location마다 새로 만든다 */
  const target = useMemo(() => (sequence === null ? null : { sequence, key }), [key, sequence])

  return <MessagesPage target={target} onOpenMessage={goToMessage} />
}

export function NewDirectRoute() {
  useRoomRouteSync()
  const { participantId = '' } = useParams()
  const currentUserId = useAuthStore((state) => state.userId)
  const navigate = useNavigate()
  /* 방이 생기면 이 화면은 필요 없으므로 뒤로가기 이력에 남기지 않는다 */
  const openRoom = useCallback((roomId: UUID) => navigate(roomPath(roomId), { replace: true }), [navigate])

  if (!isUuid(participantId)) {
    return <Navigate to={roomsPath()} replace />
  }

  return (
    <NewDirectPanel
      key={participantId}
      participantId={participantId}
      currentUserId={currentUserId}
      onOpenRoom={openRoom}
    />
  )
}

export function MessagesSidebarRoute() {
  const { goToRoom, goToNewDirect } = useAppNavigation()

  return <RoomSidebar onSelectRoom={goToRoom} onStartDirect={goToNewDirect} />
}
