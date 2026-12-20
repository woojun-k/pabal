import { findRoom } from '@/features/rooms/findRoom'
import { roomDisplayName } from '@/features/rooms/roomName'
import { useUserStore } from '@/features/users/userStore'
import type { UUID } from '@/shared/types/api'
import type { MessageSentRealtimePayload } from '@/shared/types/realtime'
import { imageLabel, parseContent, unknownUserName } from '@/shared/utils/mentions'
import { contentOrFileLabel } from '@/shared/utils/messageText'
import { sleep } from '@/shared/utils/sleep'

/* 이름을 받지 못해도 알림은 나가야 한다 */
const nameTimeoutMs = 2_000

const userName = (userId: UUID) => useUserStore.getState().users[userId]?.name ?? unknownUserName

/* describeMessage가 쓸 이름을 미리 받는다 */
export const loadNames = ({ senderId, content }: MessageSentRealtimePayload) => {
  const mentionedIds = parseContent(content).flatMap((part) => (part.type === 'mention' ? [part.userId] : []))
  const { loadUser } = useUserStore.getState()
  return Promise.race([Promise.all([senderId, ...mentionedIds].map(loadUser)), sleep(nameTimeoutMs)])
}

export const describeMessage = ({ chatRoomId, senderId, content }: MessageSentRealtimePayload) => {
  const room = findRoom(chatRoomId)
  const sender = userName(senderId)
  const text = contentOrFileLabel(
    parseContent(content)
      .map((part) => {
        switch (part.type) {
          case 'text':
            return part.text
          case 'mention':
            return `@${userName(part.userId)}`
          case 'image':
            return imageLabel
        }
      })
      .join(''),
  )

  /* 1:1 대화방의 이름은 보낸 사람의 이름과 같다 */
  return !room || room.type === 'DIRECT'
    ? { title: sender, body: text }
    : { title: roomDisplayName(room), body: `${sender}: ${text}` }
}
