import type { RoomResponse } from '@/shared/types/api'

export const roomDisplayName = (room: RoomResponse) => {
  if (room.name) {
    return room.name
  }

  switch (room.type) {
    case 'DIRECT':
      return '다이렉트 메시지'
    case 'GROUP':
      return '그룹 메시지'
    case 'CHANNEL':
      return room.roomId
  }
}
