import type { UUID } from '@/shared/types/api'

export const settingsPath = () => '/settings'

export const roomsPath = () => '/rooms'

export const contactsPath = () => '/contacts'

export const roomPath = (roomId: UUID) => `/rooms/${roomId}`
