import type { RoomResponse } from '@/shared/types/api'
import { contentOrFileLabel } from '@/shared/utils/messageText'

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

export const lastMessageText = ({ lastMessageId, lastMessagePreview }: RoomResponse) => {
  if (!lastMessageId) {
    return '아직 메시지가 없습니다'
  }
  return lastMessagePreview === null ? '삭제된 메시지입니다' : contentOrFileLabel(lastMessagePreview)
}
