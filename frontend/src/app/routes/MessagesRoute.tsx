import { useCallback } from 'react'
import { Navigate, useNavigate, useParams } from 'react-router'
import { MessagesPage } from '@/app/pages/MessagesPage'
import { useAuthStore } from '@/features/auth/authStore'
import { NewDirectPanel } from '@/features/messages/components/NewDirectPanel'
import { RoomSidebar } from '@/features/rooms/components/RoomSidebar'
import type { UUID } from '@/shared/types/api'
import { isUuid } from '@/shared/utils/uuid'
import { roomPath, roomsPath } from './paths'
import { useAppNavigation } from './useAppNavigation'
import { useRoomRouteSync } from './useRoomRouteSync'

export function MessagesRoute() {
  useRoomRouteSync()

  return <MessagesPage />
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
