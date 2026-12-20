import { useEffect, useEffectEvent, useState } from 'react'
import { flushSync } from 'react-dom'
import { useAuthStore } from '../auth/authStore'
import { readMessage } from '../messages/messagesApi'
import { announceMessage } from '../notifications/announceMessage'
import { notifyRoomClosed } from '../notifications/notifications'
import { findRoom } from '../rooms/findRoom'
import { roomDisplayName } from '../rooms/roomName'
import { useRoomStore } from '../rooms/roomStore'
import { useRealtimeStore } from './realtimeStore'
import { isRoomSubscriptionRevokedPayload } from '../../shared/realtime/eventGuards'
import type { UUID } from '../../shared/types/api'

/* 새 1:1 대화방은 첫 메시지와 함께 생겨서, 구독하기 전에 지나간 첫 메시지는 event로 오지 않는다.
   구독한 뒤에 읽은 목록에 안 읽은 메시지가 있으면 직접 읽어 알린다 */
const announceFirstMessage = async (roomId: UUID, onOpenRoom: (roomId: UUID) => void) => {
  const { userId } = useAuthStore.getState()
  await useRoomStore.getState().loadRooms()
  const room = findRoom(roomId)

  if (room?.type !== 'DIRECT' || !room.lastMessageId || room.unreadCount === 0) {
    return
  }

  try {
    const message = await readMessage(roomId, room.lastMessageId)
    if (message.senderId !== userId) {
      announceMessage(message, userId, onOpenRoom)
    }
  } catch {
    /* 읽지 못해도 방 목록에는 안 읽은 메시지로 보인다 */
  }
}

/* 구독 권한을 받았지만 방 목록에는 아직 없을 수 있는 방의 ID를 돌려준다 */
export function useUserControlSubscription(onOpenRoom: (roomId: UUID) => void) {
  const accessToken = useAuthStore((state) => state.accessToken)
  const subscribeUserControl = useRealtimeStore((state) => state.subscribeUserControl)
  const loadRooms = useRoomStore((state) => state.loadRooms)
  const [grantedRoomIds, setGrantedRoomIds] = useState<UUID[]>([])
  /* 화면을 옮길 때마다 함수가 바뀌어도 다시 구독하지 않는다 */
  const openRoom = useEffectEvent(onOpenRoom)

  useEffect(() => {
    if (!accessToken) {
      return
    }

    const subscription = subscribeUserControl((payload) => {
      if (isRoomSubscriptionRevokedPayload(payload)) {
        const room = findRoom(payload.chatRoomId)

        if (room) {
          notifyRoomClosed(room.roomId, 'Room subscription revoked', roomDisplayName(room))
        }

        setGrantedRoomIds((ids) => ids.filter((id) => id !== payload.chatRoomId))
        void loadRooms()
      } else {
        /* 목록을 읽는 동안 온 메시지도 놓치지 않도록 먼저 구독한다 */
        flushSync(() => setGrantedRoomIds((ids) => [...ids, payload.chatRoomId]))
        void announceFirstMessage(payload.chatRoomId, (openedRoomId) => openRoom(openedRoomId))
      }
    })

    return () => {
      subscription.unsubscribe()
      setGrantedRoomIds([])
    }
  }, [accessToken, loadRooms, subscribeUserControl])

  return grantedRoomIds
}
