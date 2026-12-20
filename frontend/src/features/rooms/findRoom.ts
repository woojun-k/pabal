import { useRoomStore } from './roomStore'
import type { UUID } from '../../shared/types/api'

export const findRoom = (roomId: UUID) =>
  useRoomStore.getState().rooms.find((room) => room.roomId === roomId)
