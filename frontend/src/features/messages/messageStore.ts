import { create } from 'zustand'
import { toApiError, type ApiError } from '../../shared/api/apiError'
import {
  isMessageDeletedEvent,
  isMessageEditedEvent,
  isMessageReactionChangedEvent,
  isMessageSentEvent,
} from '../../shared/realtime/eventGuards'
import type { MessagePageResponse, UUID } from '../../shared/types/api'
import type { RoomEventEnvelope } from '../../shared/types/realtime'
import {
  applyMessageDeletedPayload,
  applyMessageEditedPayload,
  applyReactionChangedPayload,
  createOptimisticMessage,
  isOptimisticMessage,
  mapPageMessagesToSent,
  markMessageDeliveryFailed,
  mergeMessagesByClientMessageId,
  messageFromSentPayload,
  type MessageDeliveryStatus,
  type ReconciledMessage,
} from '../../shared/utils/messageReconciliation'
import { canLoadNextPage } from '../../shared/utils/pagination'
import { createUuid } from '../../shared/utils/uuid'
import {
  deleteMessage,
  editMessage,
  listMessages,
  markRead,
  sendMessage,
  sendReply,
  setReaction,
} from './messagesApi'

export type { MessageDeliveryStatus }
export type MessageView = ReconciledMessage

type RoomMessageState = {
  messages: MessageView[]
  nextCursor: number | null
  hasNext: boolean
}

type MessageState = {
  rooms: Record<UUID, RoomMessageState>
  isLoading: boolean
  isSending: boolean
  error: ApiError | null
  loadMessages: (chatRoomId: UUID, reset?: boolean) => Promise<void>
  sendTextMessage: (chatRoomId: UUID, senderId: UUID, content: string) => Promise<void>
  replyTextMessage: (
    chatRoomId: UUID,
    senderId: UUID,
    replyToMessageId: UUID,
    content: string,
  ) => Promise<void>
  editTextMessage: (chatRoomId: UUID, messageId: UUID, newContent: string) => Promise<void>
  deleteTextMessage: (chatRoomId: UUID, messageId: UUID) => Promise<void>
  toggleReaction: (chatRoomId: UUID, messageId: UUID, userId: UUID, emoji: string) => Promise<void>
  markRoomRead: (chatRoomId: UUID) => Promise<void>
  applyRoomEvent: (event: RoomEventEnvelope) => void
  resetMessages: () => void
}

const emptyRoomState = (): RoomMessageState => ({
  messages: [],
  nextCursor: null,
  hasNext: false,
})

const messagePageToState = (
  previous: RoomMessageState | undefined,
  page: MessagePageResponse,
  reset: boolean,
) => {
  const pageMessages = mapPageMessagesToSent(page.messages)
  const previousMessages = previous?.messages ?? []
  const maxPageSequence = pageMessages.reduce(
    (max, message) => Math.max(max, message.sequence),
    0,
  )
  const baseMessages = reset
    ? previousMessages.filter(
        (message) =>
          isOptimisticMessage(message) ||
          maxPageSequence === 0 ||
          message.sequence > maxPageSequence,
      )
    : previousMessages

  return {
    messages: mergeMessagesByClientMessageId(baseMessages, pageMessages),
    nextCursor: page.nextCursor,
    hasNext: page.hasNext,
  }
}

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

export const useMessageStore = create<MessageState>((setState, get) => ({
  rooms: {},
  isLoading: false,
  isSending: false,
  error: null,

  loadMessages: async (chatRoomId, reset = true) => {
    const set = currentSessionSet()
    const previous = get().rooms[chatRoomId]
    if (!reset && !canLoadNextPage(previous)) {
      return
    }

    set({ isLoading: true, error: null })

    try {
      const page = await listMessages(chatRoomId, reset ? null : previous?.nextCursor)
      set((state) => ({
        isLoading: false,
        rooms: {
          ...state.rooms,
          [chatRoomId]: messagePageToState(state.rooms[chatRoomId], page, reset),
        },
      }))
    } catch (error) {
      set({ isLoading: false, error: toApiError(error) })
    }
  },

  sendTextMessage: async (chatRoomId, senderId, content) => {
    const set = currentSessionSet()
    const clientMessageId = createUuid()
    const optimisticMessage = createOptimisticMessage({
      chatRoomId,
      senderId,
      clientMessageId,
      content,
    })

    set((state) => ({
      isSending: true,
      error: null,
      rooms: updateRoomMessages(state.rooms, chatRoomId, (roomState) =>
        mergeMessagesByClientMessageId(roomState.messages, [optimisticMessage]),
      ),
    }))

    try {
      const response = await sendMessage(chatRoomId, { clientMessageId, content })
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
          mergeMessagesByClientMessageId(roomState.messages, [confirmed]),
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
  },

  replyTextMessage: async (chatRoomId, senderId, replyToMessageId, content) => {
    const set = currentSessionSet()
    const clientMessageId = createUuid()
    const optimisticMessage = createOptimisticMessage({
      chatRoomId,
      senderId,
      clientMessageId,
      content,
      replyToMessageId,
    })

    set((state) => ({
      isSending: true,
      error: null,
      rooms: updateRoomMessages(state.rooms, chatRoomId, (roomState) =>
        mergeMessagesByClientMessageId(roomState.messages, [optimisticMessage]),
      ),
    }))

    try {
      const response = await sendReply(chatRoomId, replyToMessageId, {
        clientMessageId,
        content,
      })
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
          mergeMessagesByClientMessageId(roomState.messages, [confirmed]),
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
  },

  editTextMessage: async (chatRoomId, messageId, newContent) => {
    const set = currentSessionSet()
    set({ error: null })

    try {
      const response = await editMessage(chatRoomId, messageId, { newContent })
      set((state) => ({
        rooms: updateRoomMessages(state.rooms, chatRoomId, (roomState) =>
          roomState.messages.map((message) =>
            message.messageId === response.messageId
              ? {
                  ...message,
                  content: response.content,
                  sequence: response.sequence,
                  status: 'EDITED' as const,
                  updatedAt: response.updatedAt,
                }
              : message,
          ),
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

  markRoomRead: async (chatRoomId) => {
    const set = currentSessionSet()
    const lastMessage = [...(get().rooms[chatRoomId]?.messages ?? [])]
      .filter((message) => message.sequence > 0)
      .at(-1)

    if (!lastMessage) {
      return
    }

    try {
      await markRead(chatRoomId, { lastReadMessageId: lastMessage.messageId })
    } catch (error) {
      set({ error: toApiError(error) })
    }
  },

  applyRoomEvent: (event) => {
    if (isMessageSentEvent(event)) {
      const message = messageFromSentPayload(event.payload)
      setState((state) => ({
        rooms: updateRoomMessages(state.rooms, event.chatRoomId, (roomState) =>
          mergeMessagesByClientMessageId(roomState.messages, [message]),
        ),
      }))
      return
    }

    if (isMessageEditedEvent(event)) {
      setState((state) => ({
        rooms: updateRoomMessages(state.rooms, event.chatRoomId, (roomState) =>
          applyMessageEditedPayload(roomState.messages, event.payload),
        ),
      }))
      return
    }

    if (isMessageReactionChangedEvent(event)) {
      setState((state) => ({
        rooms: updateRoomMessages(state.rooms, event.chatRoomId, (roomState) =>
          applyReactionChangedPayload(roomState.messages, event.payload),
        ),
      }))
      return
    }

    if (isMessageDeletedEvent(event)) {
      setState((state) => ({
        rooms: updateRoomMessages(state.rooms, event.chatRoomId, (roomState) =>
          applyMessageDeletedPayload(roomState.messages, event.payload),
        ),
      }))
    }
  },

  resetMessages: () => {
    sessionGeneration += 1
    setState({ rooms: {}, isLoading: false, isSending: false, error: null })
  },
}))
