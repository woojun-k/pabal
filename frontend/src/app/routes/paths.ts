import type { UUID } from '@/shared/types/api'

export const settingsPath = () => '/settings'

export const roomsPath = () => '/rooms'

export const contactsPath = () => '/contacts'

export const roomPath = (roomId: UUID) => `/rooms/${roomId}`

/* 아직 대화방이 없는 상대와의 대화 */
export const newDirectPath = (participantId: UUID) => `/rooms/new/${participantId}`
