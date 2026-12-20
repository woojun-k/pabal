import { create } from 'zustand'
import { toApiError, type ApiError } from '../../shared/api/apiError'
import {
  isMessageDeletedEvent,
  isMessageEditedEvent,
  isMessageReactionChangedEvent,
  isMessageSentEvent,
} from '../../shared/realtime/eventGuards'
import { apiContract } from '../../shared/constants/apiContract'
import type { MessageFile, UUID } from '../../shared/types/api'
import type { RoomEventEnvelope } from '../../shared/types/realtime'
import {
  applyMessageDeletedPayload,
  applyMessageEditedPayload,
  applyReactionChangedPayload,
  confirmSentMessage,
  createOptimisticMessage,
  isOptimisticMessage,
  mapPageMessagesToSent,
  markMessageDeliveryFailed,
  mergeMessagesByClientMessageId,
  messageFromSentPayload,
  type MessageDeliveryStatus,
  type ReconciledMessage,
} from '../../shared/utils/messageReconciliation'
import { createUuid } from '../../shared/utils/uuid'
import {
  deleteMessage,
  editMessage,
  listMessages,
  readMessage,
  sendMessage,
  sendReply,
  setReaction,
} from './messagesApi'
import { clearLocalImages } from './localImages'

export type { MessageDeliveryStatus }
export type MessageView = ReconciledMessage

type RoomMessageState = {
  messages: MessageView[]
  /* 가장 최근 페이지를 받았는가. 다시 읽기 시작하면 받을 때까지 false다. false면 놓친 메시지가 있을 수 있어 읽음 처리하지 않는다 */
  isLatestLoaded: boolean
  /* messages에 없어서 따로 읽은 답글의 원문. 읽지 못했으면 null이다 */
  originals: Record<UUID, MessageView | null>
}

type MessageState = {
  rooms: Record<UUID, RoomMessageState>
  isLoading: boolean
  isSending: boolean
  error: ApiError | null
  loadMessages: (chatRoomId: UUID) => Promise<void>
  /* beforeSequence보다 앞의 메시지를 읽는다. 실패하면 부른 쪽이 다시 시도하도록 error에 남기지 않고 던진다 */
  loadMessagesBefore: (chatRoomId: UUID, beforeSequence: number) => Promise<void>
  /* sequence의 메시지를 앞뒤 메시지와 함께 읽는다. 이미 읽었으면 요청하지 않는다 */
  loadMessagesAround: (chatRoomId: UUID, sequence: number) => Promise<void>
  /* 답글의 원문을 읽어 originals에 둔다 */
  loadOriginal: (chatRoomId: UUID, messageId: UUID) => Promise<void>
  /* 연결이 끊긴 동안 놓친 메시지와 변경을 반영한다. 열어 둔 방은 이미 읽은 범위를 다시 읽고, 다른 방은 열 때 읽도록 비운다 */
  syncMessages: (activeRoomId: UUID | null) => Promise<void>
  sendTextMessage: (chatRoomId: UUID, senderId: UUID, content: string, files: MessageFile[]) => Promise<void>
  replyTextMessage: (
    chatRoomId: UUID,
    senderId: UUID,
    replyToMessageId: UUID,
    content: string,
    files: MessageFile[],
  ) => Promise<void>
  editTextMessage: (chatRoomId: UUID, messageId: UUID, newContent: string) => Promise<void>
  deleteTextMessage: (chatRoomId: UUID, messageId: UUID) => Promise<void>
  toggleReaction: (chatRoomId: UUID, messageId: UUID, userId: UUID, emoji: string) => Promise<void>
  applyRoomEvent: (event: RoomEventEnvelope) => void
  resetMessages: () => void
}

const emptyRoomState = (): RoomMessageState => ({
  messages: [],
  isLatestLoaded: false,
  originals: {},
})

const updateRoomMessages = (
  rooms: Record<UUID, RoomMessageState>,
  chatRoomId: UUID,
  update: (roomState: RoomMessageState) => MessageView[],
) => {
  const roomState = rooms[chatRoomId] ?? emptyRoomState()

  return {
    ...rooms,
    [chatRoomId]: {
      ...roomState,
      messages: update(roomState),
    },
  }
}

/* 사용자를 바꾸기 전에 보낸 요청의 응답이 새 사용자의 상태에 섞이지 않게 한다.
   resetMessages가 세대를 올리면 이전 세대의 요청은 결과를 반영하지 못한다 */
let sessionGeneration = 0

/* 응답을 기다리는 반응. 추가와 취소 요청의 순서가 뒤바뀌지 않도록 끝날 때까지 같은 반응을 다시 보내지 않는다 */
const pendingReactions = new Set<string>()

type MessageStateUpdate = Partial<MessageState> | ((state: MessageState) => Partial<MessageState>)

const currentSessionSet = () => {
  const generation = sessionGeneration

  return (update: MessageStateUpdate) => {
    if (generation === sessionGeneration) {
      useMessageStore.setState(update)
    }
  }
}

const applyEvent = (messages: MessageView[], event: RoomEventEnvelope): MessageView[] => {
  if (isMessageSentEvent(event)) {
    return confirmSentMessage(messages, messageFromSentPayload(event.payload))
  }
  if (isMessageEditedEvent(event)) {
    return applyMessageEditedPayload(messages, event.payload)
  }
  if (isMessageReactionChangedEvent(event)) {
    return applyReactionChangedPayload(messages, event.payload)
  }
  if (isMessageDeletedEvent(event)) {
    return applyMessageDeletedPayload(messages, event.payload)
  }
  return messages
}

const updateOriginal = (
  room: RoomMessageState,
  event: RoomEventEnvelope,
  messageId: UUID,
): RoomMessageState => {
  const original = room.originals[messageId]

  return original
    ? { ...room, originals: { ...room.originals, [messageId]: applyEvent([original], event)[0] } }
    : room
}

/* 한 원문에 답글이 여럿이어도 한 번만 읽는다. 원문의 ID마다 그 방의 ID를 둔다. 사용자를 바꾸거나 다시 연결하면 새 Map으로 바꾼다.
   바꾸기 전에 보낸 요청은 새 요청을 막지 못하고, 그 응답은 옛 내용일 수 있으므로 버린다 */
let pendingOriginals = new Map<UUID, UUID>()

/* 응답을 기다리는 조회마다 그동안 온 event. 응답은 event보다 먼저 만들어졌을 수 있으므로 합친 뒤 다시 적용한다 */
const eventsDuringLoads = new Set<RoomEventEnvelope[]>()

const loadPage = async (chatRoomId: UUID, beforeSequence?: number, size?: number) => {
  const set = currentSessionSet()
  const events: RoomEventEnvelope[] = []
  eventsDuringLoads.add(events)

  if (beforeSequence === undefined) {
    set((state) => ({
      rooms: {
        ...state.rooms,
        [chatRoomId]: { ...(state.rooms[chatRoomId] ?? emptyRoomState()), isLatestLoaded: false },
      },
    }))
  }

  try {
    const { messages } = await listMessages(chatRoomId, beforeSequence, size)
    set((state) => {
      const rooms = updateRoomMessages(state.rooms, chatRoomId, (roomState) =>
        events
          .filter((event) => event.chatRoomId === chatRoomId)
          .reduce(
            applyEvent,
            mergeMessagesByClientMessageId(roomState.messages, mapPageMessagesToSent(messages)),
          ),
      )

      return {
        rooms:
          beforeSequence === undefined
            ? { ...rooms, [chatRoomId]: { ...rooms[chatRoomId], isLatestLoaded: true } }
            : rooms,
      }
    })
    return messages
  } finally {
    eventsDuringLoads.delete(events)
  }
}

/* 서버의 응답을 기다리지 않고 먼저 보여 준 뒤, 응답에 따라 확정하거나 실패로 표시한다 */
const sendOptimistically = async (
  chatRoomId: UUID,
  senderId: UUID,
  content: string,
  files: MessageFile[],
  replyToMessageId?: UUID,
) => {
  const set = currentSessionSet()
  const clientMessageId = createUuid()
  const optimisticMessage = createOptimisticMessage({
    chatRoomId,
    senderId,
    clientMessageId,
    content,
    replyToMessageId,
    files,
  })

  set((state) => ({
    isSending: true,
    error: null,
    rooms: updateRoomMessages(state.rooms, chatRoomId, (roomState) =>
      mergeMessagesByClientMessageId(roomState.messages, [optimisticMessage]),
    ),
  }))

  try {
    const request = { clientMessageId, content, fileIds: files.map(({ fileId }) => fileId) }
    const response = replyToMessageId
      ? await sendReply(chatRoomId, replyToMessageId, request)
      : await sendMessage(chatRoomId, request)
    const confirmed: MessageView = {
      ...optimisticMessage,
      messageId: response.messageId,
      sequence: response.sequence,
      createdAt: response.createdAt,
      deliveryStatus: 'sent' as const,
    }

    set((state) => ({
      isSending: false,
      rooms: updateRoomMessages(state.rooms, chatRoomId, (roomState) =>
        confirmSentMessage(roomState.messages, confirmed),
      ),
    }))
  } catch (error) {
    set((state) => ({
      isSending: false,
      error: toApiError(error),
      rooms: updateRoomMessages(state.rooms, chatRoomId, (roomState) =>
        markMessageDeliveryFailed(roomState.messages, clientMessageId),
      ),
    }))
  }
}

export const useMessageStore = create<MessageState>((setState, get) => ({
  rooms: {},
  isLoading: false,
  isSending: false,
  error: null,

  loadMessages: async (chatRoomId) => {
    const set = currentSessionSet()
    set({ isLoading: true, error: null })

    try {
      await loadPage(chatRoomId)
      set({ isLoading: false })
    } catch (error) {
      set({ isLoading: false, error: toApiError(error) })
    }
  },

  loadMessagesBefore: async (chatRoomId, beforeSequence) => {
    await loadPage(chatRoomId, beforeSequence)
  },

  loadMessagesAround: async (chatRoomId, sequence) => {
    const set = currentSessionSet()

    if (get().rooms[chatRoomId]?.messages.some((message) => message.sequence === sequence)) {
      return
    }

    try {
      await loadPage(chatRoomId, sequence + Math.floor(apiContract.message.pageSizeDefault / 2) + 1)
    } catch (error) {
      set({ error: toApiError(error) })
    }
  },

  loadOriginal: async (chatRoomId, messageId) => {
    const pending = pendingOriginals

    if (pending.has(messageId)) {
      return
    }

    const events: RoomEventEnvelope[] = []
    let original: MessageView | null = null
    pending.set(messageId, chatRoomId)
    eventsDuringLoads.add(events)

    try {
      const message = await readMessage(chatRoomId, messageId)
      original =
        events
          .filter((event) => event.chatRoomId === chatRoomId)
          .reduce(applyEvent, mapPageMessagesToSent([message]))
          .find((candidate) => candidate.messageId === messageId) ?? null
    } catch {
      /* 원문을 읽지 못해도 답글은 읽을 수 있으므로 그 자리에만 알린다 */
    } finally {
      pending.delete(messageId)
      eventsDuringLoads.delete(events)
    }

    if (pending !== pendingOriginals) {
      return
    }

    setState((state) => {
      const room = state.rooms[chatRoomId] ?? emptyRoomState()
      return {
        rooms: {
          ...state.rooms,
          [chatRoomId]: { ...room, originals: { ...room.originals, [messageId]: original } },
        },
      }
    })
  },

  syncMessages: async (activeRoomId) => {
    const set = currentSessionSet()
    const loadedSequences = (activeRoomId ? get().rooms[activeRoomId]?.messages ?? [] : [])
      .filter((message) => !isOptimisticMessage(message))
      .map((message) => message.sequence)

    const interruptedOriginals = pendingOriginals
    pendingOriginals = new Map()

    /* 보내지 못한 메시지는 서버에 없으므로 남긴다 */
    set((state) => ({
      rooms: Object.fromEntries(
        Object.entries(state.rooms).map(([roomId, room]) => [
          roomId,
          roomId === activeRoomId
            ? { ...room, originals: {} }
            : { ...emptyRoomState(), messages: room.messages.filter(isOptimisticMessage) },
        ]),
      ),
    }))

    if (!activeRoomId) {
      return
    }

    /* 읽고 있던 원문은 화면에서 계속 없는 상태라 답글이 다시 요청하지 않는다.
       다른 방의 원문은 그 방을 다시 열 때 읽는다 */
    interruptedOriginals.forEach((chatRoomId, messageId) => {
      if (chatRoomId === activeRoomId) {
        void get().loadOriginal(chatRoomId, messageId)
      }
    })

    try {
      let beforeSequence: number | undefined

      do {
        const page = await loadPage(activeRoomId, beforeSequence, apiContract.message.pageSizeMax)
        const pageStart = page[0]?.sequence ?? 0
        const nextLoaded = loadedSequences.findLast((sequence) => sequence < pageStart)
        beforeSequence = nextLoaded === undefined ? undefined : nextLoaded + 1
      } while (beforeSequence !== undefined)
    } catch (error) {
      set({ error: toApiError(error) })
    }
  },

  sendTextMessage: (chatRoomId, senderId, content, files) =>
    sendOptimistically(chatRoomId, senderId, content, files),

  replyTextMessage: (chatRoomId, senderId, replyToMessageId, content, files) =>
    sendOptimistically(chatRoomId, senderId, content, files, replyToMessageId),

  editTextMessage: async (chatRoomId, messageId, newContent) => {
    const set = currentSessionSet()
    set({ error: null })

    try {
      const response = await editMessage(chatRoomId, messageId, { newContent })
      set((state) => ({
        rooms: updateRoomMessages(state.rooms, chatRoomId, (roomState) =>
          applyMessageEditedPayload(roomState.messages, response),
        ),
      }))
    } catch (error) {
      set({ error: toApiError(error) })
    }
  },

  deleteTextMessage: async (chatRoomId, messageId) => {
    const set = currentSessionSet()
    set({ error: null })

    try {
      const response = await deleteMessage(chatRoomId, messageId)
      set((state) => ({
        rooms: updateRoomMessages(state.rooms, chatRoomId, (roomState) =>
          roomState.messages.map((message) =>
            message.messageId === response.messageId
              ? {
                  ...message,
                  sequence: response.sequence,
                  status: 'DELETED' as const,
                  deletedAt: response.deletedAt,
                }
              : message,
          ),
        ),
      }))
    } catch (error) {
      set({ error: toApiError(error) })
    }
  },

  toggleReaction: async (chatRoomId, messageId, userId, emoji) => {
    const set = currentSessionSet()
    const message = get().rooms[chatRoomId]?.messages.find(
      (candidate) => candidate.messageId === messageId,
    )
    const pendingKey = `${messageId}:${userId}:${emoji}`

    if (!message || isOptimisticMessage(message) || pendingReactions.has(pendingKey)) {
      return
    }

    const reacted = !message.reactions.some(
      (reaction) => reaction.emoji === emoji && reaction.userIds.includes(userId),
    )
    const apply = (isReacted: boolean) =>
      set((state) => ({
        rooms: updateRoomMessages(state.rooms, chatRoomId, (roomState) =>
          applyReactionChangedPayload(roomState.messages, {
            messageId,
            userId,
            emoji,
            reacted: isReacted,
          }),
        ),
      }))

    pendingReactions.add(pendingKey)
    set({ error: null })
    apply(reacted)

    try {
      await setReaction(chatRoomId, messageId, emoji, reacted)
    } catch (error) {
      apply(!reacted)
      set({ error: toApiError(error) })
    } finally {
      pendingReactions.delete(pendingKey)
    }
  },

  applyRoomEvent: (event) => {
    eventsDuringLoads.forEach((events) => events.push(event))

    if (
      isMessageSentEvent(event) ||
      isMessageEditedEvent(event) ||
      isMessageReactionChangedEvent(event) ||
      isMessageDeletedEvent(event)
    ) {
      const { messageId } = event.payload
      setState((state) => {
        const rooms = updateRoomMessages(state.rooms, event.chatRoomId, (roomState) =>
          applyEvent(roomState.messages, event),
        )
        return {
          rooms: { ...rooms, [event.chatRoomId]: updateOriginal(rooms[event.chatRoomId], event, messageId) },
        }
      })
    }
  },

  resetMessages: () => {
    sessionGeneration += 1
    pendingOriginals = new Map()
    clearLocalImages()
    setState({ rooms: {}, isLoading: false, isSending: false, error: null })
  },
}))
