import { ContactsPanel } from '@/features/rooms/components/ContactsPanel'
import { ContactsSidebar } from '@/features/rooms/components/ContactsSidebar'
import { useAppNavigation } from './useAppNavigation'

export function ContactsRoute() {
  const { goToRoom } = useAppNavigation()

  return <ContactsPanel onOpenRoom={goToRoom} />
}

export function ContactsSidebarRoute() {
  const { goToRoom } = useAppNavigation()

  return <ContactsSidebar onSelectRoom={goToRoom} />
}
