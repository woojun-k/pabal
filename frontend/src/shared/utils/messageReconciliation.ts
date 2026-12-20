import { apiContract } from '../constants/apiContract'
import type { Instant, MessageFile, MessageReaction, MessageResponse, UUID } from '../types/api'
import type {
  MessageDeletedRealtimePayload,
  MessageEditedRealtimePayload,
  MessageReactionChangedRealtimePayload,
  MessageSentRealtimePayload,
} from '../types/realtime'

export type MessageDeliveryStatus = 'sending' | 'sent' | 'failed'

export type ReconciledMessage = MessageResponse & {
  deliveryStatus?: MessageDeliveryStatus
}

export const optimisticMessageId = (clientMessageId: UUID) => `optimistic-${clientMessageId}`

export const isOptimisticMessage = (message: Pick<MessageResponse, 'messageId' | 'sequence'>) =>
  message.sequence === apiContract.message.optimisticSequence ||
  message.messageId.startsWith('optimistic-')

export const createOptimisticMessage = (params: {
  chatRoomId: UUID
  senderId: UUID
  clientMessageId: UUID
  content: string
  replyToMessageId?: UUID | null
  files?: MessageFile[]
  createdAt?: Instant
}): ReconciledMessage => ({
  messageId: optimisticMessageId(params.clientMessageId),
  chatRoomId: params.chatRoomId,
  senderId: params.senderId,
  clientMessageId: params.clientMessageId,
  sequence: apiContract.message.optimisticSequence,
  content: params.content,
  status: 'ACTIVE',
  replyToMessageId: params.replyToMessageId ?? null,
  createdAt: params.createdAt ?? new Date().toISOString(),
  updatedAt: null,
  deletedAt: null,
  reactions: [],
  files: params.files ?? [],
  deliveryStatus: 'sending',
})

export const sortMessagesBySequence = <TMessage extends Pick<MessageResponse, 'sequence' | 'createdAt'>>(
  messages: TMessage[],
): TMessage[] =>
  [...messages].sort((a, b) => {
    if (a.sequence === apiContract.message.optimisticSequence && b.sequence !== apiContract.message.optimisticSequence) {
      return 1
    }
    if (b.sequence === apiContract.message.optimisticSequence && a.sequence !== apiContract.message.optimisticSequence) {
      return -1
    }
    return a.sequence - b.sequence || a.createdAt.localeCompare(b.createdAt)
  })

export const mergeMessagesByClientMessageId = <TMessage extends ReconciledMessage>(
  current: TMessage[],
  incoming: TMessage[],
): TMessage[] => {
  const byMessageId = new Map<string, TMessage>()
  const bySenderClientMessageId = new Map<string, TMessage>()

  const senderClientMessageKey = (message: Pick<MessageResponse, 'senderId' | 'clientMessageId'>) =>
    `${message.senderId}:${message.clientMessageId}`

  const upsert = (message: TMessage) => {
    const clientKey = senderClientMessageKey(message)
    const existing =
      byMessageId.get(message.messageId) ?? bySenderClientMessageId.get(clientKey)
    const merged = existing ? ({ ...existing, ...message } as TMessage) : message

    if (existing) {
      byMessageId.delete(existing.messageId)
      bySenderClientMessageId.delete(senderClientMessageKey(existing))
    }

    byMessageId.set(merged.messageId, merged)
    bySenderClientMessageId.set(senderClientMessageKey(merged), merged)
  }

  for (const message of current) {
    upsert(message)
  }

  for (const message of incoming) {
    upsert(message)
  }

  return sortMessagesBySequence([...byMessageId.values()])
}

/* 전송 응답과 MESSAGE_SENT는 순서가 바뀌거나 다시 올 수 있고, 보낸 시점의 내용만 담고 있다.
   이미 확정된 메시지에는 그 뒤의 수정, 삭제, 반응이 반영돼 있으므로 덮어쓰지 않는다 */
export const confirmSentMessage = (
  messages: ReconciledMessage[],
  sent: ReconciledMessage,
): ReconciledMessage[] => {
  const isConfirmed = messages.some(
    (message) =>
      !isOptimisticMessage(message) &&
      (message.messageId === sent.messageId ||
        (message.senderId === sent.senderId && message.clientMessageId === sent.clientMessageId)),
  )

  return isConfirmed ? messages : mergeMessagesByClientMessageId(messages, [sent])
}

export const mapPageMessagesToSent = (messages: MessageResponse[]): ReconciledMessage[] =>
  messages.map((message) => ({
    ...message,
    deliveryStatus: 'sent' as const,
  }))

export const messageFromSentPayload = (
  payload: MessageSentRealtimePayload,
): ReconciledMessage => ({
  messageId: payload.messageId,
  chatRoomId: payload.chatRoomId,
  senderId: payload.senderId,
  clientMessageId: payload.clientMessageId,
  sequence: payload.sequence,
  content: payload.content,
  status: 'ACTIVE',
  replyToMessageId: payload.replyToMessageId,
  createdAt: payload.createdAt,
  updatedAt: null,
  deletedAt: null,
  reactions: [],
  files: payload.files,
  deliveryStatus: 'sent',
})

/* 수정 응답이나 event가 삭제보다 늦게 와도 삭제된 메시지는 되돌리지 않는다 */
export const applyMessageEditedPayload = (
  messages: ReconciledMessage[],
  payload: Pick<MessageEditedRealtimePayload, 'messageId' | 'content' | 'updatedAt'>,
): ReconciledMessage[] =>
  messages.map((message) =>
    message.messageId === payload.messageId && message.status !== 'DELETED'
      ? {
          ...message,
          content: payload.content,
          status: 'EDITED' as const,
          updatedAt: payload.updatedAt,
        }
      : message,
  )

export const applyMessageDeletedPayload = (
  messages: ReconciledMessage[],
  payload: MessageDeletedRealtimePayload,
): ReconciledMessage[] =>
  messages.map((message) =>
    message.messageId === payload.messageId
      ? {
          ...message,
          status: 'DELETED' as const,
          deletedAt: payload.deletedAt,
        }
      : message,
  )

/* 같은 변경을 여러 번 적용해도 결과가 같다. 내가 누른 반응은 화면에 먼저 반영되고 event로 다시 온다 */
export const setReaction = (
  reactions: MessageReaction[],
  { emoji, userId, reacted }: { emoji: string; userId: UUID; reacted: boolean },
): MessageReaction[] => {
  const userIds = reactions.find((reaction) => reaction.emoji === emoji)?.userIds ?? []

  if (userIds.includes(userId) === reacted) {
    return reactions
  }
  if (userIds.length === 0) {
    return [...reactions, { emoji, userIds: [userId] }]
  }

  return reactions
    .map((reaction) =>
      reaction.emoji === emoji
        ? { emoji, userIds: reacted ? [...userIds, userId] : userIds.filter((id) => id !== userId) }
        : reaction,
    )
    .filter((reaction) => reaction.userIds.length > 0)
}

export const applyReactionChangedPayload = (
  messages: ReconciledMessage[],
  payload: Pick<MessageReactionChangedRealtimePayload, 'messageId' | 'userId' | 'emoji' | 'reacted'>,
): ReconciledMessage[] =>
  messages.map((message) =>
    message.messageId === payload.messageId
      ? { ...message, reactions: setReaction(message.reactions, payload) }
      : message,
  )

/* 응답을 받지 못했어도 MESSAGE_SENT로 확정된 메시지는 전송된 것이다 */
export const markMessageDeliveryFailed = (
  messages: ReconciledMessage[],
  clientMessageId: UUID,
): ReconciledMessage[] =>
  messages.map((message) =>
    message.clientMessageId === clientMessageId && isOptimisticMessage(message)
      ? {
          ...message,
          deliveryStatus: 'failed' as const,
        }
      : message,
  )
