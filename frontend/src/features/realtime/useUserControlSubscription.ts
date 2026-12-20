import { useEffect, useState } from 'react'
import { flushSync } from 'react-dom'
import { useAuthStore } from '../auth/authStore'
import { notifyRoomClosed } from '../notifications/notifications'
import { findRoom } from '../rooms/findRoom'
import { roomDisplayName } from '../rooms/roomName'
import { useRoomStore } from '../rooms/roomStore'
import { useRealtimeStore } from './realtimeStore'
import { isRoomSubscriptionRevokedPayload } from '../../shared/realtime/eventGuards'
import type { UUID } from '../../shared/types/api'

/* 구독 권한을 받았지만 방 목록에는 아직 없을 수 있는 방의 ID를 돌려준다 */
export function useUserControlSubscription() {
  const accessToken = useAuthStore((state) => state.accessToken)
  const subscribeUserControl = useRealtimeStore((state) => state.subscribeUserControl)
  const loadRooms = useRoomStore((state) => state.loadRooms)
  const [grantedRoomIds, setGrantedRoomIds] = useState<UUID[]>([])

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
      } else {
        /* 목록을 읽는 동안 온 메시지도 놓치지 않도록 먼저 구독한다 */
        flushSync(() => setGrantedRoomIds((ids) => [...ids, payload.chatRoomId]))
      }

      void loadRooms()
    })

    return () => {
      subscription.unsubscribe()
      setGrantedRoomIds([])
    }
  }, [accessToken, loadRooms, subscribeUserControl])

  return grantedRoomIds
}
