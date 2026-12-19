import { useEffect, useRef, useState } from 'react'
import { flushSync } from 'react-dom'
import { useAuthStore } from '../auth/authStore'
import { useMessageStore } from '../messages/messageStore'
import { notifyMention, notifyRoomClosed, notifyRoomMessage } from '../notifications/notifications'
import { roomDisplayName } from '../rooms/roomName'
import { useRoomStore } from '../rooms/roomStore'
import { useTypingStore } from '../typing/typingStore'
import { useRealtimeStore } from './realtimeStore'
import {
  isMemberJoinedEvent,
  isMemberLeftEvent,
  isMessageDeletedEvent,
  isMessageEditedEvent,
  isMessageReadEvent,
  isMessageSentEvent,
  isRoomDeletedEvent,
  isRoomSubscriptionRevokedPayload,
} from '../../shared/realtime/eventGuards'
import type { RoomResponse, UUID } from '../../shared/types/api'
import type { RoomEventEnvelope } from '../../shared/types/realtime'
import { mentionsUser } from '../../shared/utils/mentions'

const findRoom = (roomId: UUID) =>
  useRoomStore.getState().rooms.find((room) => room.roomId === roomId)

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
  /* 마지막 메시지까지 읽었으면 이미 0이 됐다. 남아 있으면 중간까지만 읽은 것이다 */
  if (isMessageReadEvent(event)) {
    return event.payload.userId === userId
  }
  return isMessageDeletedEvent(event)
}

/* 방 목록이 바뀌어도 다른 방의 구독이 끊기지 않도록 방마다 따로 구독한다 */
function RoomEventSubscription({ tenantId, roomId, userId }: { tenantId: UUID; roomId: UUID; userId: UUID | null }) {
  const subscribeRoomEvents = useRealtimeStore((state) => state.subscribeRoomEvents)
  const applyMessageEvent = useMessageStore((state) => state.applyRoomEvent)
  const applyRoomEvent = useRoomStore((state) => state.applyRoomEvent)
  const loadRooms = useRoomStore((state) => state.loadRooms)
  const markReadUpTo = useRoomStore((state) => state.markReadUpTo)

  useEffect(() => {
    const handledEventIds = new Set<UUID>()
    const subscription = subscribeRoomEvents(tenantId, roomId, (event) => {
      /* 서버는 전달을 확인하지 못한 event를 같은 eventId로 다시 보낸다 */
      if (handledEventIds.has(event.eventId)) {
        return
      }
      handledEventIds.add(event.eventId)

      const isRoomDeleted = isRoomDeletedEvent(event)

      if (isRoomDeleted) {
        const room = findRoom(event.chatRoomId)
        notifyRoomClosed(event.chatRoomId, '채널이 삭제되었습니다', room ? roomDisplayName(room) : event.chatRoomId)
      }

      const isReading =
        event.chatRoomId === useRoomStore.getState().activeRoomId &&
        useMessageStore.getState().rooms[event.chatRoomId]?.isLatestLoaded === true

      applyMessageEvent(event)
      applyRoomEvent(event, userId, isReading)

      const room = findRoom(event.chatRoomId)

      /* 목록보다 먼저 구독한 방의 event는 반영할 곳이 없으므로 목록을 다시 읽는다 */
      if (room ? needsRoomReload(room, event, userId) : !isRoomDeleted) {
        void loadRooms()
      }

      if (!isMessageSentEvent(event) || event.payload.senderId === userId) {
        return
      }

      if (event.chatRoomId === useRoomStore.getState().activeRoomId) {
        /* 읽지 않은 메시지가 남아 있으면 useReadActiveRoom이 함께 읽음 처리한다 */
        if (isReading && !room?.unreadCount) {
          void markReadUpTo(event.chatRoomId, event.payload.messageId)
        }
      } else if (mentionsUser(event.payload.content, userId)) {
        notifyMention(event.chatRoomId, room ? roomDisplayName(room) : event.chatRoomId)
      } else {
        notifyRoomMessage(event.chatRoomId)
      }
    })

    return () => subscription.unsubscribe()
  }, [applyMessageEvent, applyRoomEvent, loadRooms, markReadUpTo, roomId, subscribeRoomEvents, tenantId, userId])

  return null
}

export function RealtimeBridge() {
  const accessToken = useAuthStore((state) => state.accessToken)
  const userId = useAuthStore((state) => state.userId)
  const tenantId = useAuthStore((state) => state.tenantId)
  const activeRoomId = useRoomStore((state) => state.activeRoomId)
  const rooms = useRoomStore((state) => state.rooms)
  const [grantedRoomIds, setGrantedRoomIds] = useState<UUID[]>([])
  const roomIds = new Set([...rooms.map((room) => room.roomId), ...grantedRoomIds])
  const status = useRealtimeStore((state) => state.status)
  const rejectedFrame = useRealtimeStore((state) => state.error?.frame)
  const connect = useRealtimeStore((state) => state.connect)
  const disconnect = useRealtimeStore((state) => state.disconnect)
  const clearSubscriptions = useRealtimeStore((state) => state.clearSubscriptions)
  const subscribeTyping = useRealtimeStore((state) => state.subscribeTyping)
  const applyTypingEvent = useTypingStore((state) => state.applyTypingEvent)
  const resetTyping = useTypingStore((state) => state.resetTyping)
  const subscribeUserControl = useRealtimeStore((state) => state.subscribeUserControl)
  const loadRooms = useRoomStore((state) => state.loadRooms)
  const connectedTokenRef = useRef<string | null>(null)

  useReadActiveRoom()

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

  if (!accessToken || !tenantId) {
    return null
  }

  return [...roomIds].map((roomId) => (
    <RoomEventSubscription key={roomId} tenantId={tenantId} roomId={roomId} userId={userId} />
  ))
}
