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

export const lastMessageText = (room: RoomResponse) =>
  room.lastMessageId ? (room.lastMessagePreview ?? '삭제된 메시지입니다') : '아직 메시지가 없습니다'
