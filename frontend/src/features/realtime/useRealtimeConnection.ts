import { useEffect, useRef } from 'react'
import { useAuthStore } from '../auth/authStore'
import { useMessageStore } from '../messages/messageStore'
import { useRoomStore } from '../rooms/roomStore'
import { useRealtimeStore } from './realtimeStore'

export function useRealtimeConnection() {
  const accessToken = useAuthStore((state) => state.accessToken)
  const status = useRealtimeStore((state) => state.status)
  const rejectedFrame = useRealtimeStore((state) => state.error?.frame)
  const connect = useRealtimeStore((state) => state.connect)
  const disconnect = useRealtimeStore((state) => state.disconnect)
  const clearSubscriptions = useRealtimeStore((state) => state.clearSubscriptions)
  const loadRooms = useRoomStore((state) => state.loadRooms)
  const connectedTokenRef = useRef<string | null>(null)

  useEffect(() => {
    if (!accessToken) {
      clearSubscriptions()
      void disconnect()
      return
    }

    connect()
    void loadRooms()
  }, [accessToken, clearSubscriptions, connect, disconnect, loadRooms])

  /* 연결되지 않은 동안의 알림은 다시 오지 않으므로 연결될 때마다 목록을 다시 읽는다 */
  useEffect(() => {
    if (!accessToken || status !== 'connected') {
      return
    }

    const isReconnected = connectedTokenRef.current === accessToken
    connectedTokenRef.current = accessToken

    const { activeRoomId } = useRoomStore.getState()
    const { loadMessages, syncMessages } = useMessageStore.getState()

    /* 연결되기 전에 온 메시지는 event로 오지 않으므로 열어 둔 방을 다시 읽는다 */
    if (isReconnected) {
      void syncMessages(activeRoomId)
    } else if (activeRoomId) {
      void loadMessages(activeRoomId)
    }

    void loadRooms()
  }, [accessToken, loadRooms, status])

  /* 서버가 연결을 거부한 이유가 만료된 token이면 HTTP 요청도 401을 받아 로그인 정보가 지워진다.
     확인하지 않으면 같은 token으로 계속 다시 연결한다 */
  useEffect(() => {
    if (accessToken && rejectedFrame) {
      void loadRooms()
    }
  }, [accessToken, loadRooms, rejectedFrame])
}
