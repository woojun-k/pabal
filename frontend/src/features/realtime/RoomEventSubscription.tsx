import { useEffect, useEffectEvent } from 'react'
import { useMessageStore } from '../messages/messageStore'
import { announceMessage } from '../notifications/announceMessage'
import { notifyRoomClosed } from '../notifications/notifications'
import { findRoom } from '../rooms/findRoom'
import { roomDisplayName } from '../rooms/roomName'
import { useRoomStore } from '../rooms/roomStore'
import { useRealtimeStore } from './realtimeStore'
import {
  isMemberJoinedEvent,
  isMemberLeftEvent,
  isMessageDeletedEvent,
  isMessageEditedEvent,
  isMessageReadEvent,
  isMessageSentEvent,
  isRoomDeletedEvent,
} from '../../shared/realtime/eventGuards'
import type { RoomResponse, UUID } from '../../shared/types/api'
import type { RoomEventEnvelope } from '../../shared/types/realtime'
import { mentionsUser } from '../../shared/utils/mentions'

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

type RoomEventSubscriptionProps = {
  tenantId: UUID
  roomId: UUID
  userId: UUID | null
  onOpenRoom: (roomId: UUID) => void
}

/* 방 목록이 바뀌어도 다른 방의 구독이 끊기지 않도록 방마다 따로 구독한다 */
export function RoomEventSubscription({ tenantId, roomId, userId, onOpenRoom }: RoomEventSubscriptionProps) {
  const subscribeRoomEvents = useRealtimeStore((state) => state.subscribeRoomEvents)
  const applyMessageEvent = useMessageStore((state) => state.applyRoomEvent)
  const applyRoomEvent = useRoomStore((state) => state.applyRoomEvent)
  const loadRooms = useRoomStore((state) => state.loadRooms)
  const markReadUpTo = useRoomStore((state) => state.markReadUpTo)

  /* 화면을 옮길 때마다 함수가 바뀌어도 다시 구독하지 않는다 */
  const openRoom = useEffectEvent(onOpenRoom)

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
      }

      announceMessage(event.payload, userId, (openedRoomId) => openRoom(openedRoomId))
    })

    return () => subscription.unsubscribe()
  }, [applyMessageEvent, applyRoomEvent, loadRooms, markReadUpTo, roomId, subscribeRoomEvents, tenantId, userId])

  return null
}
