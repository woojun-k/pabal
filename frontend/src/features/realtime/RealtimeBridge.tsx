import { useEffect, useMemo, useRef } from 'react'
import { useAuthStore } from '../auth/authStore'
import { useMessageStore } from '../messages/messageStore'
import { notify, notifyMention, notifyRoomClosed, notifyRoomMessage } from '../notifications/notifications'
import { roomDisplayName } from '../rooms/roomName'
import { useRoomStore } from '../rooms/roomStore'
import { useRealtimeStore } from './realtimeStore'
import {
  isMemberJoinedEvent,
  isMemberLeftEvent,
  isMessageDeletedEvent,
  isMessageEditedEvent,
  isMessageSentEvent,
  isRoomDeletedEvent,
} from '../../shared/realtime/eventGuards'
import type { RoomResponse, UUID } from '../../shared/types/api'
import type { RoomEventEnvelope } from '../../shared/types/realtime'
import { mentionsUser } from '../../shared/utils/mentions'

const findRoom = (roomId: UUID) =>
  useRoomStore.getState().rooms.find((room) => room.roomId === roomId)

/* event만으로 방 목록의 새 값을 알 수 없어 서버에서 다시 읽어야 하는가 */
const needsRoomReload = (room: RoomResponse, event: RoomEventEnvelope, userId: UUID | null) => {
  /* 이름을 정하지 않은 그룹은 멤버가 바뀌면 이름도 바뀐다 */
  if (isMemberJoinedEvent(event) || isMemberLeftEvent(event)) {
    return room.type === 'GROUP'
  }

  /* 열지 않은 방은 읽지 않은 메시지의 내용을 모르므로, 읽지 않은 수나 멘션이 바뀔 수 있으면 다시 읽는다 */
  if (room.unreadCount === 0) {
    return false
  }
  if (isMessageEditedEvent(event)) {
    return room.hasUnreadMention !== mentionsUser(event.payload.content, userId)
  }
  return isMessageDeletedEvent(event)
}

export function RealtimeBridge() {
  const accessToken = useAuthStore((state) => state.accessToken)
  const userId = useAuthStore((state) => state.userId)
  const tenantId = useAuthStore((state) => state.tenantId)
  const activeRoomId = useRoomStore((state) => state.activeRoomId)
  const roomIdsKey = useRoomStore((state) =>
    state.rooms.map((room) => room.roomId).sort().join('|'),
  )
  const connect = useRealtimeStore((state) => state.connect)
  const disconnect = useRealtimeStore((state) => state.disconnect)
  const clearSubscriptions = useRealtimeStore((state) => state.clearSubscriptions)
  const subscribeRoomEvents = useRealtimeStore((state) => state.subscribeRoomEvents)
  const subscribeTyping = useRealtimeStore((state) => state.subscribeTyping)
  const subscribeUserControl = useRealtimeStore((state) => state.subscribeUserControl)
  const applyMessageEvent = useMessageStore((state) => state.applyRoomEvent)
  const applyRoomEvent = useRoomStore((state) => state.applyRoomEvent)
  const loadRooms = useRoomStore((state) => state.loadRooms)
  const markReadUpTo = useRoomStore((state) => state.markReadUpTo)
  const roomIds = useMemo(() => (roomIdsKey ? roomIdsKey.split('|') : []), [roomIdsKey])
  const activeRoomIdRef = useRef(activeRoomId)

  useEffect(() => {
    activeRoomIdRef.current = activeRoomId
  }, [activeRoomId])

  useEffect(() => {
    if (!accessToken) {
      clearSubscriptions()
      void disconnect()
      return
    }

    connect()
    void loadRooms()
  }, [accessToken, clearSubscriptions, connect, disconnect, loadRooms])

  useEffect(() => {
    if (!accessToken) {
      return
    }

    const subscription = subscribeUserControl((payload) => {
      const room = findRoom(payload.chatRoomId)

      if (room) {
        notifyRoomClosed(room.roomId, 'Room subscription revoked', roomDisplayName(room))
      }

      void loadRooms()
    })

    return () => subscription.unsubscribe()
  }, [accessToken, loadRooms, subscribeUserControl])

  useEffect(() => {
    if (!accessToken || !tenantId || roomIds.length === 0) {
      return
    }

    const subscriptions = roomIds.map((roomId) =>
      subscribeRoomEvents(tenantId, roomId, (event) => {
        if (isRoomDeletedEvent(event)) {
          const room = findRoom(event.chatRoomId)
          notifyRoomClosed(event.chatRoomId, '채널이 삭제되었습니다', room ? roomDisplayName(room) : event.chatRoomId)
        }

        applyMessageEvent(event)
        applyRoomEvent(event, userId)

        const room = findRoom(event.chatRoomId)

        if (room && needsRoomReload(room, event, userId)) {
          void loadRooms()
        }

        if (!isMessageSentEvent(event) || event.payload.senderId === userId) {
          return
        }

        if (event.chatRoomId === activeRoomIdRef.current) {
          void markReadUpTo(event.chatRoomId, event.payload.messageId)
        } else if (mentionsUser(event.payload.content, userId)) {
          notifyMention(event.chatRoomId, room ? roomDisplayName(room) : event.chatRoomId)
        } else {
          notifyRoomMessage(event.chatRoomId)
        }
      }),
    )

    return () => {
      subscriptions.forEach((subscription) => subscription.unsubscribe())
    }
  }, [
    accessToken,
    applyMessageEvent,
    applyRoomEvent,
    loadRooms,
    markReadUpTo,
    roomIds,
    subscribeRoomEvents,
    tenantId,
    userId,
  ])

  useEffect(() => {
    if (!accessToken || !tenantId || !activeRoomId) {
      return
    }

    const subscription = subscribeTyping(tenantId, activeRoomId, (payload) => {
      if (payload.userId === userId) {
        return
      }

      notify({
        kind: 'info',
        title: payload.status === 'STARTED' ? 'Typing started' : 'Typing stopped',
        message: payload.userId,
        key: `typing:${payload.userId}`,
      })
    })

    return () => {
      subscription.unsubscribe()
    }
  }, [
    activeRoomId,
    accessToken,
    subscribeTyping,
    tenantId,
    userId,
  ])

  return null
}
