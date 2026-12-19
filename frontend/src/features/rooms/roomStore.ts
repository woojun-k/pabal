import { useMemo } from 'react'
import { create } from 'zustand'
import { toApiError, type ApiError } from '../../shared/api/apiError'
import {
  isMessageDeletedEvent,
  isMessageEditedEvent,
  isMessageReadEvent,
  isMessageSentEvent,
  isRoomDeletedEvent,
} from '../../shared/realtime/eventGuards'
import type { RoomResponse, SendDirectMessageRequest, UUID } from '../../shared/types/api'
import type { RoomEventEnvelope } from '../../shared/types/realtime'
import { mentionsUser } from '../../shared/utils/mentions'
import { tokenStorage } from '../../shared/security/tokenStorage'
import { listRooms, markRoomRead, sendDirectMessage } from './roomsApi'

/* 비동기 응답 적용 가드 — 더 새 요청이 시작됐거나(세대) 세션 토큰이 바뀐 뒤
   도착한 응답은 버린다. 세션 전환·연속 새로고침에서 stale 응답이 최신 상태를
   덮어쓰는 것을 방지 (요청 헤더는 전송 시점 토큰으로 굳으므로 store가 걸러야 함) */
let loadGeneration = 0
let latestLoad: Promise<void> = Promise.resolve()
const sessionToken = () => tokenStorage.load()?.accessToken ?? null

/* loadStatus는 "목록을 신뢰할 수 있는가"의 latch — 'ready' 도달 후에는 새로고침이
   실패해도 'ready'를 유지한다(stale-while-revalidate). 요청 in-flight 여부는
   isFetching이 별도로 담당. 'loading'은 신뢰할 목록이 아직 없는 상태(초기·리셋 직후) */
export type RoomLoadStatus = 'loading' | 'ready' | 'error'

type RoomState = {
  rooms: RoomResponse[]
  /* 지금 화면에 보이는 방. 여기로 온 메시지는 알리지 않고 바로 읽음 처리한다 */
  activeRoomId: UUID | null
  /* 다른 화면에서 메시지 화면으로 돌아올 때 다시 열 방 */
  lastRoomId: UUID | null
  loadStatus: RoomLoadStatus
  isFetching: boolean
  isMutating: boolean
  error: ApiError | null
  loadRooms: () => Promise<void>
  selectRoom: (roomId: UUID | null) => void
  hideActiveRoom: () => void
  /* 읽음 처리는 모두 이 함수를 거친다. 저장했으면 true를 돌려준다 */
  markReadUpTo: (roomId: UUID, lastReadMessageId: UUID) => Promise<boolean>
  resetRooms: () => void
  /* 1:1 대화방이 없는 상대에게 첫 메시지를 보낸다. 보낸 방의 ID를 돌려주고, 실패하면 null이다 */
  sendFirstMessage: (request: SendDirectMessageRequest) => Promise<UUID | null>
  /* isReading이면 받은 메시지를 바로 읽음 처리하므로 읽지 않은 수에 넣지 않는다 */
  applyRoomEvent: (event: RoomEventEnvelope, currentUserId: UUID | null, isReading: boolean) => void
}

const sortRooms = (rooms: RoomResponse[]) =>
  [...rooms].sort((a, b) => {
    const aTime = a.lastMessageAt ?? a.joinedAt
    const bTime = b.lastMessageAt ?? b.joinedAt
    return bTime.localeCompare(aTime)
  })

const applyEvent = (
  rooms: RoomResponse[],
  event: RoomEventEnvelope,
  currentUserId: UUID | null,
  isReading: boolean,
): RoomResponse[] => {
  if (isRoomDeletedEvent(event)) {
    return rooms.filter((room) => room.roomId !== event.chatRoomId)
  }

  return rooms.map((room) => {
    if (room.roomId !== event.chatRoomId) {
      return room
    }

    if (isMessageSentEvent(event)) {
      const payload = event.payload

      /* 다시 온 event이거나, 목록을 읽을 때 이미 들어 있던 메시지다 */
      if (payload.sequence <= room.lastMessageSequence) {
        return room
      }

      const shouldCountUnread = payload.senderId !== currentUserId && !isReading

      return {
        ...room,
        lastMessageId: payload.messageId,
        lastMessageSequence: payload.sequence,
        lastMessageAt: payload.createdAt,
        lastMessagePreview: payload.content,
        unreadCount: shouldCountUnread ? room.unreadCount + 1 : room.unreadCount,
        hasUnreadMention:
          room.hasUnreadMention ||
          (shouldCountUnread && mentionsUser(payload.content, currentUserId)),
      }
    }

    if (isMessageEditedEvent(event) && event.payload.messageId === room.lastMessageId) {
      return { ...room, lastMessagePreview: event.payload.content }
    }

    if (isMessageDeletedEvent(event) && event.payload.messageId === room.lastMessageId) {
      return { ...room, lastMessagePreview: null }
    }

    if (
      isMessageReadEvent(event) &&
      event.payload.userId === currentUserId &&
      event.payload.sequence >= room.lastMessageSequence
    ) {
      return {
        ...room,
        unreadCount: 0,
        hasUnreadMention: false,
      }
    }

    return room
  })
}

/* 목록 응답을 기다리는 동안 온 event. 응답은 event보다 먼저 만들어졌을 수 있으므로 응답에 다시 적용한다.
   가장 나중에 시작한 요청의 응답만 쓰므로 하나면 된다 */
let eventsDuringLoad: Parameters<RoomState['applyRoomEvent']>[] = []

/* 응답을 기다리는 읽음 처리. 그동안 메시지를 다시 읽어도 같은 요청을 또 보내지 않는다 */
const pendingReads = new Map<string, Promise<boolean>>()

export const useRoomStore = create<RoomState>((set, get) => ({
  rooms: [],
  activeRoomId: null,
  lastRoomId: null,
  loadStatus: 'loading',
  isFetching: false,
  isMutating: false,
  error: null,

  loadRooms: () => {
    const load = async () => {
      const generation = ++loadGeneration
      const token = sessionToken()
      const keepReady = get().loadStatus === 'ready'
      eventsDuringLoad = []
      set(
        keepReady
          ? { isFetching: true, error: null }
          : { loadStatus: 'loading', isFetching: true, error: null },
      )

      try {
        const rooms = await listRooms()

        if (generation !== loadGeneration) {
          /* 기다리던 쪽이 새 목록을 볼 수 있도록 나중에 시작한 요청까지 기다린다 */
          return latestLoad
        }

        if (token !== sessionToken()) {
          return
        }

        set({
          rooms: sortRooms(
            eventsDuringLoad.reduce((loaded, received) => applyEvent(loaded, ...received), rooms),
          ),
          loadStatus: 'ready',
          isFetching: false,
        })
      } catch (error) {
        if (generation !== loadGeneration) {
          return latestLoad
        }

        if (token !== sessionToken()) {
          return
        }

        set(
          keepReady
            ? { isFetching: false, error: toApiError(error) }
            : { loadStatus: 'error', isFetching: false, error: toApiError(error) },
        )
      }
    }

    latestLoad = load()
    return latestLoad
  },

  selectRoom: (roomId) => set({ activeRoomId: roomId, lastRoomId: roomId }),

  hideActiveRoom: () => set({ activeRoomId: null }),

  markReadUpTo: (roomId, lastReadMessageId) => {
    const token = sessionToken()
    const pendingKey = `${token}:${lastReadMessageId}`

    const request = async () => {
      try {
        await markRoomRead(roomId, { lastReadMessageId })

        if (token !== sessionToken()) {
          return false
        }

        set((state) => ({
          rooms: state.rooms.map((candidate) =>
            candidate.roomId === roomId && candidate.lastMessageId === lastReadMessageId
              ? { ...candidate, unreadCount: 0, hasUnreadMention: false }
              : candidate,
          ),
        }))
        return true
      } catch (error) {
        if (token === sessionToken()) {
          set({ error: toApiError(error) })
        }
        return false
      } finally {
        pendingReads.delete(pendingKey)
      }
    }

    const pending = pendingReads.get(pendingKey) ?? request()
    pendingReads.set(pendingKey, pending)
    return pending
  },

  resetRooms: () => {
    set({ rooms: [], activeRoomId: null, lastRoomId: null, loadStatus: 'loading', isFetching: false, error: null })
  },

  sendFirstMessage: async (request) => {
    set({ isMutating: true, error: null })

    try {
      const response = await sendDirectMessage(request)
      await get().loadRooms()
      set({ isMutating: false })
      return response.chatRoomId
    } catch (error) {
      set({ isMutating: false, error: toApiError(error) })
      return null
    }
  },

  applyRoomEvent: (...received) => {
    if (get().isFetching) {
      eventsDuringLoad.push(received)
    }

    set((state) => ({ rooms: sortRooms(applyEvent(state.rooms, ...received)) }))
  },
}))

const isDirectSectionRoom = (room: RoomResponse) => room.type === 'DIRECT' || room.type === 'GROUP'

export function useDirectRooms(): RoomResponse[] {
  const rooms = useRoomStore((state) => state.rooms)
  return useMemo(() => rooms.filter(isDirectSectionRoom), [rooms])
}
