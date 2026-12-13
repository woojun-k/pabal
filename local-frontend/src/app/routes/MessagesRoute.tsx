import { MessagesPage } from '@/app/pages/MessagesPage'
import { RoomSidebar } from '@/features/rooms/components/RoomSidebar'
import { useAppNavigation } from './useAppNavigation'
import { useRoomRouteSync } from './useRoomRouteSync'

export function MessagesRoute() {
  useRoomRouteSync()

  return <MessagesPage />
}

export function MessagesSidebarRoute() {
  const { goToRoom } = useAppNavigation()

  return <RoomSidebar onSelectRoom={goToRoom} />
}
