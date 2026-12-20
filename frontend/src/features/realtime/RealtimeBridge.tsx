import { useEffect } from 'react'
import { useAuthStore } from '../auth/authStore'
import { useMessageStore } from '../messages/messageStore'
import { useRoomStore } from '../rooms/roomStore'
import { useTypingStore } from '../typing/typingStore'
import { useRealtimeStore } from './realtimeStore'
import { RoomEventSubscription } from './RoomEventSubscription'
import { useRealtimeConnection } from './useRealtimeConnection'
import { useUserControlSubscription } from './useUserControlSubscription'
import type { UUID } from '../../shared/types/api'

/* 보고 있는 방의 읽지 않은 메시지는 본문을 받은 뒤에 읽음 처리한다.
   서버의 읽은 위치는 되돌릴 수 없어, 받지 못한 메시지를 지나치면 읽지 않았다는 표시를 잃는다 */
function useReadActiveRoom() {
  const room = useRoomStore((state) => state.rooms.find(({ roomId }) => roomId === state.activeRoomId))
  const markReadUpTo = useRoomStore((state) => state.markReadUpTo)
  const roomId = room?.roomId
  const lastMessageId = room?.lastMessageId
  const hasUnread = room !== undefined && room.unreadCount > 0
  const hasReceived = useMessageStore((state) => {
    const loaded = hasUnread ? state.rooms[room.roomId] : undefined
    return loaded?.isLatestLoaded === true && loaded.messages.some(({ messageId }) => messageId === lastMessageId)
  })

  useEffect(() => {
    if (roomId && lastMessageId && hasReceived) {
      void markReadUpTo(roomId, lastMessageId)
    }
  }, [hasReceived, lastMessageId, markReadUpTo, roomId])
}

function useTypingSubscription() {
  const accessToken = useAuthStore((state) => state.accessToken)
  const userId = useAuthStore((state) => state.userId)
  const tenantId = useAuthStore((state) => state.tenantId)
  const activeRoomId = useRoomStore((state) => state.activeRoomId)
  const subscribeTyping = useRealtimeStore((state) => state.subscribeTyping)
  const applyTypingEvent = useTypingStore((state) => state.applyTypingEvent)
  const resetTyping = useTypingStore((state) => state.resetTyping)

  useEffect(() => {
    if (!accessToken || !tenantId || !activeRoomId) {
      return
    }

    const subscription = subscribeTyping(tenantId, activeRoomId, (payload) => {
      if (payload.userId !== userId) {
        applyTypingEvent(payload)
      }
    })

    return () => {
      subscription.unsubscribe()
      resetTyping()
    }
  }, [
    activeRoomId,
    accessToken,
    applyTypingEvent,
    resetTyping,
    subscribeTyping,
    tenantId,
    userId,
  ])
}

export function RealtimeBridge({ onOpenRoom }: { onOpenRoom: (roomId: UUID) => void }) {
  const accessToken = useAuthStore((state) => state.accessToken)
  const userId = useAuthStore((state) => state.userId)
  const tenantId = useAuthStore((state) => state.tenantId)
  const rooms = useRoomStore((state) => state.rooms)

  /* effect는 hook을 호출한 순서대로 실행된다 */
  useReadActiveRoom()
  useRealtimeConnection()
  const grantedRoomIds = useUserControlSubscription(onOpenRoom)
  useTypingSubscription()

  const roomIds = new Set([...rooms.map((room) => room.roomId), ...grantedRoomIds])

  if (!accessToken || !tenantId) {
    return null
  }

  return [...roomIds].map((roomId) => (
    <RoomEventSubscription
      key={roomId}
      tenantId={tenantId}
      roomId={roomId}
      userId={userId}
      onOpenRoom={onOpenRoom}
    />
  ))
}
