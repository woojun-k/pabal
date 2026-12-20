import type {
  CreateChannelRoomRequest,
  CreateGroupRoomRequest,
  DeleteMessageResponse,
  EditMessageResponse,
  Instant,
  MessageFile,
  MessagePageResponse,
  MessageResponse,
  MessageSearchPageResponse,
  RoomMemberResponse,
  RoomResponse,
  SendDirectMessageRequest,
  SendMessageRequest,
  SendMessageResponse,
  UserResponse,
  UUID,
} from '../shared/types/api'
import type {
  MessageDeletedRealtimePayload,
  MessageEditedRealtimePayload,
  MessageReadRealtimePayload,
  MessageSentRealtimePayload,
  RoomEventEnvelope,
  RoomEventPayload,
  RoomEventType,
} from '../shared/types/realtime'
import { setReaction } from '../shared/utils/messageReconciliation'
import { imageLabel, mentionsUser, parseContent } from '../shared/utils/mentions'
import type { MockPrincipal } from './mockAuth'

type MockRoom = Omit<RoomResponse, 'joinedAt' | 'unreadCount' | 'lastMessagePreview' | 'directPartnerId' | 'hasUnreadMention'> & {
  tenantId: UUID
  memberIds: UUID[]
  joinedAtByUser: Record<UUID, Instant>
  unreadByUser: Record<UUID, number>
}

type SendMessageResult = {
  response: SendMessageResponse
  event: RoomEventEnvelope<MessageSentRealtimePayload> | null
}

type EditMessageResult = {
  response: EditMessageResponse
  event: RoomEventEnvelope<MessageEditedRealtimePayload>
}

type DeleteMessageResult = {
  response: DeleteMessageResponse
  event: RoomEventEnvelope<MessageDeletedRealtimePayload>
}

type MarkReadResult = {
  event: RoomEventEnvelope<MessageReadRealtimePayload> | null
}

const rooms = new Map<UUID, MockRoom>()
const messagesByRoomId = new Map<UUID, MessageResponse[]>()
const seededPrincipals = new Set<string>()

/* 본문 사진의 base64 */
const imageData = new Map<UUID, string>()
const uploadedFiles = new Map<UUID, { file: MessageFile; data: Blob }>()

let idCounter = 100
let eventCounter = 1

const now = () => new Date().toISOString()

const stableUuid = (value: number): UUID =>
  `00000000-0000-4000-8000-${value.toString().padStart(12, '0')}`

const nextUuid = (): UUID => stableUuid(idCounter++)

const principalKey = (principal: MockPrincipal) => `${principal.tenantId}:${principal.userId}`

const sequenceForRoom = (chatRoomId: UUID) => (messagesByRoomId.get(chatRoomId)?.length ?? 0) + 1

const roomMessages = (chatRoomId: UUID) => messagesByRoomId.get(chatRoomId) ?? []

const addMessage = (
  principal: MockPrincipal,
  chatRoomId: UUID,
  params: SendMessageRequest & {
    replyToMessageId?: UUID | null
  },
) => {
  const room = rooms.get(chatRoomId)

  if (!room || room.tenantId !== principal.tenantId || !room.memberIds.includes(principal.userId)) {
    return null
  }

  const existing = roomMessages(chatRoomId).find(
    (message) =>
      message.senderId === principal.userId &&
      message.clientMessageId === params.clientMessageId,
  )

  if (existing) {
    return {
      response: {
        chatRoomId,
        messageId: existing.messageId,
        sequence: existing.sequence,
        clientMessageId: existing.clientMessageId,
        createdAt: existing.createdAt,
        duplicated: true,
      },
      event: null,
    } satisfies SendMessageResult
  }

  const createdAt = now()
  const files = params.fileIds.flatMap((fileId) => {
    const upload = uploadedFiles.get(fileId)
    return upload ? [upload.file] : []
  })
  const message: MessageResponse = {
    messageId: nextUuid(),
    chatRoomId,
    senderId: principal.userId,
    clientMessageId: params.clientMessageId,
    sequence: sequenceForRoom(chatRoomId),
    content: params.content,
    files,
    status: 'ACTIVE',
    replyToMessageId: params.replyToMessageId ?? null,
    createdAt,
    updatedAt: null,
    deletedAt: null,
    reactions: [],
  }

  const messages = roomMessages(chatRoomId)
  messagesByRoomId.set(chatRoomId, [...messages, message])
  room.lastMessageId = message.messageId
  room.lastMessageSequence = message.sequence
  room.lastMessageAt = message.createdAt

  for (const memberId of room.memberIds) {
    if (memberId !== principal.userId) {
      room.unreadByUser[memberId] = (room.unreadByUser[memberId] ?? 0) + 1
    }
  }

  return {
    response: {
      chatRoomId,
      messageId: message.messageId,
      sequence: message.sequence,
      clientMessageId: message.clientMessageId,
      createdAt: message.createdAt,
      duplicated: false,
    },
    event: roomEvent('MESSAGE_SENT', principal.tenantId, chatRoomId, message.sequence, {
      messageId: message.messageId,
      chatRoomId,
      sequence: message.sequence,
      senderId: message.senderId,
      clientMessageId: message.clientMessageId,
      replyToMessageId: message.replyToMessageId,
      content: message.content,
      files: message.files,
      createdAt: message.createdAt,
    }),
  } satisfies SendMessageResult
}

const roomEvent = <TPayload extends RoomEventPayload>(
  type: RoomEventType,
  tenantId: UUID,
  chatRoomId: UUID,
  sequence: number,
  payload: TPayload,
): RoomEventEnvelope<TPayload> => ({
  eventId: stableUuid(900_000 + eventCounter++),
  schemaVersion: 1,
  type,
  tenantId,
  chatRoomId,
  sequence,
  aggregateVersion: sequence,
  occurredAt: now(),
  payload,
})

const createRoom = (params: {
  tenantId: UUID
  memberIds: UUID[]
  name: string | null
  type: MockRoom['type']
  joinedAt?: Instant
}) => {
  const joinedAt = params.joinedAt ?? now()
  const room: MockRoom = {
    roomId: nextUuid(),
    tenantId: params.tenantId,
    name: params.name,
    type: params.type,
    status: 'ACTIVE',
    lastMessageId: null,
    lastMessageSequence: 0,
    lastMessageAt: null,
    memberIds: [...new Set(params.memberIds)],
    joinedAtByUser: Object.fromEntries(
      [...new Set(params.memberIds)].map((memberId) => [memberId, joinedAt]),
    ),
    unreadByUser: Object.fromEntries(
      [...new Set(params.memberIds)].map((memberId) => [memberId, 0]),
    ),
  }

  rooms.set(room.roomId, room)
  messagesByRoomId.set(room.roomId, [])

  return room
}

const appendSeedMessage = (
  principal: MockPrincipal,
  chatRoomId: UUID,
  senderId: UUID,
  content: string,
  createdAt: Instant,
) => {
  const room = rooms.get(chatRoomId)

  if (!room) {
    return
  }

  const message: MessageResponse = {
    messageId: nextUuid(),
    chatRoomId,
    senderId,
    clientMessageId: nextUuid(),
    sequence: sequenceForRoom(chatRoomId),
    content,
    files: [],
    status: 'ACTIVE',
    replyToMessageId: null,
    createdAt,
    updatedAt: null,
    deletedAt: null,
    reactions: [],
  }

  messagesByRoomId.set(chatRoomId, [...roomMessages(chatRoomId), message])
  room.lastMessageId = message.messageId
  room.lastMessageSequence = message.sequence
  room.lastMessageAt = message.createdAt

  if (senderId !== principal.userId) {
    room.unreadByUser[principal.userId] = (room.unreadByUser[principal.userId] ?? 0) + 1
  }
}

const adaId = stableUuid(101)
const linusId = stableUuid(102)
const workspaceBotId = stableUuid(103)

const users = new Map<UUID, UserResponse>([
  [adaId, { userId: adaId, name: 'Ada', profileImageUrl: '/favicon.svg' }],
  [linusId, { userId: linusId, name: 'Linus', profileImageUrl: null }],
  [workspaceBotId, { userId: workspaceBotId, name: 'Workspace bot', profileImageUrl: null }],
])

const getUser = (userId: UUID): UserResponse =>
  users.get(userId) ?? { userId, name: `Local ${userId.slice(-4)}`, profileImageUrl: null }

const roomNameFor = (room: MockRoom, principal: MockPrincipal) =>
  room.name ||
  room.memberIds
    .filter((memberId) => memberId !== principal.userId)
    .map((memberId) => getUser(memberId).name)
    .join(', ') ||
  null

const lastMessagePreview = (room: MockRoom) => {
  const message = roomMessages(room.roomId).find(({ messageId }) => messageId === room.lastMessageId)
  return message && message.status !== 'DELETED' ? message.content : null
}

const ensureSeeded = (principal: MockPrincipal) => {
  const key = principalKey(principal)

  if (seededPrincipals.has(key)) {
    return
  }

  seededPrincipals.add(key)

  const baseTime = Date.now() - 1000 * 60 * 45
  const at = (minutes: number) => new Date(baseTime + minutes * 60_000).toISOString()

  const direct = createRoom({
    tenantId: principal.tenantId,
    memberIds: [principal.userId, adaId],
    name: '',
    type: 'DIRECT',
    joinedAt: at(1),
  })
  appendSeedMessage(principal, direct.roomId, adaId, 'Mock direct room is ready.', at(2))
  appendSeedMessage(principal, direct.roomId, principal.userId, 'I can keep building without backend data.', at(3))
  appendSeedMessage(principal, direct.roomId, adaId, 'Realtime mock messages will merge into this room.', at(4))

  const group = createRoom({
    tenantId: principal.tenantId,
    memberIds: [principal.userId, adaId, linusId],
    name: 'Frontend mock group',
    type: 'GROUP',
    joinedAt: at(5),
  })
  appendSeedMessage(principal, group.roomId, principal.userId, 'Group room fixture loaded.', at(6))
  appendSeedMessage(principal, group.roomId, linusId, 'Pagination can be tested here.', at(7))

  const channel = createRoom({
    tenantId: principal.tenantId,
    memberIds: [principal.userId, adaId, linusId, workspaceBotId],
    name: 'frontend-updates',
    type: 'CHANNEL',
    joinedAt: at(8),
  })
  appendSeedMessage(principal, channel.roomId, workspaceBotId, 'Channel fixture is available.', at(9))
  appendSeedMessage(principal, channel.roomId, adaId, 'Unread badges are backed by mock state.', at(10))
}

const toRoomResponse = (room: MockRoom, principal: MockPrincipal): RoomResponse => ({
  roomId: room.roomId,
  name: roomNameFor(room, principal),
  type: room.type,
  directPartnerId:
    room.type === 'DIRECT'
      ? (room.memberIds.find((memberId) => memberId !== principal.userId) ?? null)
      : null,
  status: room.status,
  lastMessageId: room.lastMessageId,
  lastMessageSequence: room.lastMessageSequence,
  lastMessageAt: room.lastMessageAt,
  lastMessagePreview: lastMessagePreview(room),
  unreadCount: room.unreadByUser[principal.userId] ?? 0,
  hasUnreadMention: hasUnreadMention(room, principal.userId),
  joinedAt: room.joinedAtByUser[principal.userId] ?? now(),
})

const hasUnreadMention = (room: MockRoom, userId: UUID) => {
  const unreadCount = room.unreadByUser[userId] ?? 0
  const received = roomMessages(room.roomId).filter(({ senderId }) => senderId !== userId)
  return received
    .slice(received.length - unreadCount)
    .some(({ status, content }) => status !== 'DELETED' && mentionsUser(content, userId))
}

export const mockDb = {
  listRoomMembers(principal: MockPrincipal, chatRoomId: UUID): RoomMemberResponse[] | null {
    ensureSeeded(principal)
    const room = rooms.get(chatRoomId)
    return room?.memberIds.includes(principal.userId)
      ? room.memberIds.map((userId) => ({ userId, name: getUser(userId).name }))
      : null
  },

  getUser,

  createChannelRoom(principal: MockPrincipal, request: CreateChannelRoomRequest) {
    ensureSeeded(principal)
    const room = createRoom({
      tenantId: principal.tenantId,
      memberIds: [principal.userId, ...(request.participantIds ?? [])],
      name: request.channelName,
      type: 'CHANNEL',
    })

    return {
      chatRoomId: room.roomId,
      roomName: room.name,
    }
  },

  createGroupRoom(principal: MockPrincipal, request: CreateGroupRoomRequest) {
    ensureSeeded(principal)
    const room = createRoom({
      tenantId: principal.tenantId,
      memberIds: [principal.userId, ...request.participantIds],
      name: request.roomName || null,
      type: 'GROUP',
    })

    return {
      chatRoomId: room.roomId,
      roomName: roomNameFor(room, principal),
    }
  },

  deleteMessage(
    principal: MockPrincipal,
    chatRoomId: UUID,
    messageId: UUID,
  ): DeleteMessageResult | null {
    ensureSeeded(principal)
    const room = rooms.get(chatRoomId)
    const messages = roomMessages(chatRoomId)
    const message = messages.find((candidate) => candidate.messageId === messageId)

    if (!room || !message) {
      return null
    }

    const deletedAt = now()
    message.status = 'DELETED'
    message.deletedAt = deletedAt

    return {
      response: {
        messageId,
        sequence: message.sequence,
        deletedAt,
      },
      event: roomEvent('MESSAGE_DELETED', principal.tenantId, chatRoomId, message.sequence, {
        messageId,
        chatRoomId,
        sequence: message.sequence,
        deletedAt,
      }),
    }
  },

  setReaction(
    principal: MockPrincipal,
    chatRoomId: UUID,
    messageId: UUID,
    emoji: string,
    reacted: boolean,
  ) {
    const message = roomMessages(chatRoomId).find((candidate) => candidate.messageId === messageId)

    if (!message || message.status === 'DELETED') {
      return null
    }

    const change = { emoji, userId: principal.userId, reacted }
    message.reactions = setReaction(message.reactions, change)

    return roomEvent('MESSAGE_REACTION_CHANGED', principal.tenantId, chatRoomId, message.sequence, {
      messageId,
      chatRoomId,
      sequence: message.sequence,
      ...change,
    })
  },

  editMessage(
    principal: MockPrincipal,
    chatRoomId: UUID,
    messageId: UUID,
    newContent: string,
  ): EditMessageResult | null {
    ensureSeeded(principal)
    const message = roomMessages(chatRoomId).find((candidate) => candidate.messageId === messageId)

    if (!message) {
      return null
    }

    const updatedAt = now()
    message.content = newContent
    message.status = 'EDITED'
    message.updatedAt = updatedAt

    return {
      response: {
        messageId,
        sequence: message.sequence,
        content: newContent,
        updatedAt,
      },
      event: roomEvent('MESSAGE_EDITED', principal.tenantId, chatRoomId, message.sequence, {
        messageId,
        chatRoomId,
        sequence: message.sequence,
        content: newContent,
        updatedAt,
      }),
    }
  },

  getMessage(principal: MockPrincipal, chatRoomId: UUID, messageId: UUID) {
    ensureSeeded(principal)
    return roomMessages(chatRoomId).find((message) => message.messageId === messageId) ?? null
  },

  sendDirectMessage(principal: MockPrincipal, request: SendDirectMessageRequest) {
    ensureSeeded(principal)
    const { participantId, ...message } = request
    const room =
      [...rooms.values()].find(
        (candidate) =>
          candidate.tenantId === principal.tenantId &&
          candidate.type === 'DIRECT' &&
          candidate.memberIds.includes(principal.userId) &&
          candidate.memberIds.includes(participantId),
      ) ??
      createRoom({
        tenantId: principal.tenantId,
        memberIds: [principal.userId, participantId],
        name: '',
        type: 'DIRECT',
      })

    return addMessage(principal, room.roomId, message)
  },

  joinRoom(principal: MockPrincipal, chatRoomId: UUID) {
    ensureSeeded(principal)
    const room = rooms.get(chatRoomId)

    if (!room) {
      return false
    }

    if (!room.memberIds.includes(principal.userId)) {
      room.memberIds.push(principal.userId)
      room.joinedAtByUser[principal.userId] = now()
      room.unreadByUser[principal.userId] = 0
    }

    return true
  },

  leaveRoom(principal: MockPrincipal, chatRoomId: UUID) {
    ensureSeeded(principal)
    const room = rooms.get(chatRoomId)

    if (!room) {
      return false
    }

    room.memberIds = room.memberIds.filter((memberId) => memberId !== principal.userId)
    return true
  },

  listMessages(principal: MockPrincipal, chatRoomId: UUID, cursor: number | null, size: number) {
    ensureSeeded(principal)
    const messages = roomMessages(chatRoomId)
      .filter((message) => cursor === null || message.sequence < cursor)
      .sort((a, b) => b.sequence - a.sequence)
    const page = messages.slice(0, size)
    const response: MessagePageResponse = {
      messages: [...page].reverse(),
      nextCursor: page.at(-1)?.sequence ?? null,
      hasNext: messages.length > size,
    }

    return response
  },

  /* 읽을 수 없는 방을 고르면 null */
  searchMessages(
    principal: MockPrincipal,
    keyword: string,
    chatRoomId: UUID | null,
    cursor: UUID | null,
    size: number,
  ): MessageSearchPageResponse | null {
    ensureSeeded(principal)
    const readableRooms = [...rooms.values()].filter(
      (room) =>
        room.tenantId === principal.tenantId &&
        room.memberIds.includes(principal.userId) &&
        room.status === 'ACTIVE' &&
        (chatRoomId === null || room.roomId === chatRoomId),
    )

    if (chatRoomId && readableRooms.length === 0) {
      return null
    }

    const found = readableRooms
      .flatMap((room) => roomMessages(room.roomId))
      .filter((message) => message.status !== 'DELETED')
      .filter((message) =>
        parseContent(message.content).some(
          (part) => part.type === 'text' && part.text.toLowerCase().includes(keyword.toLowerCase()),
        ),
      )
      .sort((a, b) => b.createdAt.localeCompare(a.createdAt) || b.messageId.localeCompare(a.messageId))
    const start = cursor ? found.findIndex((message) => message.messageId === cursor) + 1 : 0
    const page = found.slice(start, start + size)
    const hasNext = found.length > start + size

    return {
      messages: page.map(({ messageId, chatRoomId: roomId, senderId, sequence, content, createdAt }) => ({
        messageId,
        chatRoomId: roomId,
        senderId,
        sequence,
        preview: parseContent(content)
          .map((part) => {
            switch (part.type) {
              case 'text':
                return part.text
              case 'mention':
                return `@${getUser(part.userId).name}`
              case 'image':
                return imageLabel
            }
          })
          .join(''),
        createdAt,
      })),
      nextCursor: hasNext ? (page.at(-1)?.messageId ?? null) : null,
      hasNext,
    }
  },

  listRooms(principal: MockPrincipal) {
    ensureSeeded(principal)
    return [...rooms.values()]
      .filter(
        (room) =>
          room.tenantId === principal.tenantId &&
          room.memberIds.includes(principal.userId) &&
          room.status === 'ACTIVE',
      )
      .map((room) => toRoomResponse(room, principal))
      .sort((a, b) => {
        const aTime = a.lastMessageAt ?? a.joinedAt
        const bTime = b.lastMessageAt ?? b.joinedAt
        return bTime.localeCompare(aTime)
      })
  },

  markRead(
    principal: MockPrincipal,
    chatRoomId: UUID,
    lastReadMessageId: UUID,
  ): MarkReadResult | null {
    ensureSeeded(principal)
    const room = rooms.get(chatRoomId)
    const message = roomMessages(chatRoomId).find(
      (candidate) => candidate.messageId === lastReadMessageId,
    )

    if (!room || !message) {
      return null
    }

    room.unreadByUser[principal.userId] = 0

    return {
      event: roomEvent('MESSAGE_READ', principal.tenantId, chatRoomId, message.sequence, {
        userId: principal.userId,
        chatRoomId,
        lastReadMessageId,
        sequence: message.sequence,
        readAt: now(),
      }),
    }
  },

  scheduleRoomDeletion(principal: MockPrincipal, chatRoomId: UUID) {
    ensureSeeded(principal)
    const room = rooms.get(chatRoomId)

    if (!room) {
      return false
    }

    room.status = 'PENDING_DELETION'
    return true
  },

  sendMessage(principal: MockPrincipal, chatRoomId: UUID, request: SendMessageRequest) {
    ensureSeeded(principal)
    return addMessage(principal, chatRoomId, request)
  },

  sendReply(
    principal: MockPrincipal,
    chatRoomId: UUID,
    replyToMessageId: UUID,
    request: SendMessageRequest,
  ) {
    ensureSeeded(principal)
    return addMessage(principal, chatRoomId, {
      ...request,
      replyToMessageId,
    })
  },

  addImage(data: string) {
    const imageId = nextUuid()
    imageData.set(imageId, data)
    return { imageId }
  },

  addFile(data: File): MessageFile {
    const file = { fileId: nextUuid(), name: data.name, contentType: data.type, size: data.size }
    uploadedFiles.set(file.fileId, { file, data })
    return file
  },

  getFile(fileId: UUID) {
    return uploadedFiles.get(fileId)?.data ?? null
  },

  getImage(imageId: UUID) {
    return imageData.get(imageId) ?? null
  },

  unreadCount(principal: MockPrincipal, chatRoomId: UUID) {
    ensureSeeded(principal)
    const room = rooms.get(chatRoomId)
    return room ? room.unreadByUser[principal.userId] ?? 0 : null
  },
}
