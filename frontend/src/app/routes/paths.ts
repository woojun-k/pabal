import type { UUID } from '@/shared/types/api'

export const settingsPath = () => '/settings'

export const roomsPath = () => '/rooms'

export const contactsPath = () => '/contacts'

export const roomPath = (roomId: UUID) => `/rooms/${roomId}`

const messageParam = 'message'

/* 방을 열고 그 메시지로 이동한다. 메시지는 방 안의 순서 번호로 가리킨다 */
export const messagePath = (roomId: UUID, sequence: number) => `${roomPath(roomId)}?${messageParam}=${sequence}`

export const messageSequenceFrom = (search: string) => {
  const sequence = Number(new URLSearchParams(search).get(messageParam))
  return Number.isSafeInteger(sequence) && sequence > 0 ? sequence : null
}

/* 아직 대화방이 없는 상대와의 대화 */
export const newDirectPath = (participantId: UUID) => `/rooms/new/${participantId}`
