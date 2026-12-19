import { useCallback, useEffect, useState } from 'react'
import { BellIcon, CheckCheckIcon, EllipsisIcon, SearchIcon } from 'lucide-react'
import { notify } from '@/features/notifications/notifications'
import { RoomTypeIcon } from '@/features/rooms/components/RoomTypeIcon'
import { roomDisplayName } from '@/features/rooms/roomName'
import { listRoomMembers } from '@/features/rooms/roomsApi'
import { useRoomStore } from '@/features/rooms/roomStore'
import { useSearchStore } from '@/features/search/searchStore'
import { TypingIndicator } from '@/features/typing/components/TypingIndicator'
import { useTypingSender } from '@/features/typing/useTypingSender'
import { useUserStore } from '@/features/users/userStore'
import { IconButton } from '@/shared/components/IconButton'
import { PageHeader } from '@/shared/components/PageHeader'
import type { RoomResponse, UUID } from '@/shared/types/api'
import { Alert, AlertDescription } from '@/shared/ui/alert'
import { unknownUserName } from '@/shared/utils/mentions'
import { contentFromDraft, draftFromContent, emptyDraft, type MessageDraft } from '../messageDraft'
import { useMessageStore, type MessageView } from '../messageStore'
import { MessageComposer } from './MessageComposer'
import { MessageList, type MessageTarget } from './MessageList'

type MessagePanelProps = {
  room: RoomResponse
  currentUserId: UUID | null
  /* 방을 연 뒤 이동할 메시지 */
  target: MessageTarget | null
}

const noMessages: MessageView[] = []

/* 작성 중인 내용과 스크롤 위치는 방마다 따로 가져야 하므로 room.roomId를 key로 렌더링한다 */
export function MessagePanel({ room, currentUserId, target }: MessagePanelProps) {
  const { roomId } = room
  const messages = useMessageStore((state) => state.rooms[roomId]?.messages ?? noMessages)
  const {
    isLoading,
    isSending,
    error,
    loadMessages,
    loadMessagesBefore,
    loadMessagesAround,
    sendTextMessage,
    editTextMessage,
    deleteTextMessage,
    toggleReaction,
  } = useMessageStore()
  const markReadUpTo = useRoomStore((state) => state.markReadUpTo)
  /* 최근 메시지를 받지 못했으면 놓친 메시지까지 읽은 것이 되므로 읽음 처리하지 않는다 */
  const lastReceivedId = useMessageStore((state) =>
    state.rooms[roomId]?.isLatestLoaded ? messages.findLast(({ sequence }) => sequence > 0)?.messageId : undefined,
  )
  const openSearch = useSearchStore((state) => state.openSearch)
  const [draft, setDraft] = useState(emptyDraft)
  const [editingMessage, setEditingMessage] = useState<MessageView | null>(null)
  const { keepTyping, stopTyping } = useTypingSender(roomId)
  const name = roomDisplayName(room)
  const title = room.type === 'CHANNEL' ? `#${name}` : name

  useEffect(() => {
    void loadMessages(roomId)
  }, [loadMessages, roomId])

  useEffect(() => {
    if (target) {
      void loadMessagesAround(roomId, target.sequence)
    }
  }, [loadMessagesAround, roomId, target])

  const loadMembers = useCallback(() => listRoomMembers(roomId), [roomId])

  const handleLoadBefore = useCallback(
    (sequence: number) => loadMessagesBefore(roomId, sequence),
    [loadMessagesBefore, roomId],
  )

  const handleReact = useCallback(
    (message: MessageView, emoji: string) => {
      if (currentUserId) {
        void toggleReaction(roomId, message.messageId, currentUserId, emoji)
      }
    },
    [currentUserId, roomId, toggleReaction],
  )

  const handleDelete = useCallback(
    (message: MessageView) => void deleteTextMessage(roomId, message.messageId),
    [deleteTextMessage, roomId],
  )

  const startEdit = useCallback((message: MessageView) => {
    setEditingMessage(message)
    setDraft(
      draftFromContent(
        message.content,
        (userId) => useUserStore.getState().users[userId]?.name ?? unknownUserName,
      ),
    )
  }, [])

  const changeDraft = (next: MessageDraft) => {
    setDraft(next)

    /* 이미 보낸 메시지를 고치는 것은 새 메시지를 쓰는 것이 아니므로 알리지 않는다 */
    if (!editingMessage && contentFromDraft(next)) {
      keepTyping()
    } else {
      stopTyping()
    }
  }

  const resetComposer = () => {
    stopTyping()
    setEditingMessage(null)
    setDraft(emptyDraft)
  }

  const handleSubmit = async () => {
    const content = contentFromDraft(draft)

    if (!currentUserId || !content) {
      return
    }

    /* 응답을 기다리는 동안 입력한 다음 메시지를 지우지 않도록 요청 전에 비운다 */
    resetComposer()

    if (editingMessage) {
      await editTextMessage(roomId, editingMessage.messageId, content)
    } else {
      await sendTextMessage(roomId, currentUserId, content)
    }
  }

  const handleMarkRead = async () => {
    if (lastReceivedId && (await markReadUpTo(roomId, lastReceivedId))) {
      notify({ kind: 'success', title: '읽음 처리했습니다' })
    }
  }

  return (
    <>
      <PageHeader
        title={name}
        icon={<RoomTypeIcon type={room.type} />}
        actions={
          <>
            <IconButton label="메시지 검색" onClick={() => openSearch(roomId)}>
              <SearchIcon />
            </IconButton>
            <IconButton label="읽음 처리" disabled={!lastReceivedId} onClick={() => void handleMarkRead()}>
              <CheckCheckIcon />
            </IconButton>
            <IconButton label="알림 설정 (준비 중)" disabled>
              <BellIcon />
            </IconButton>
            <IconButton label="더보기 (준비 중)" disabled>
              <EllipsisIcon />
            </IconButton>
          </>
        }
      />
      {error && (
        <Alert variant="destructive" className="mx-4 mt-4 w-auto">
          <AlertDescription>{error.message}</AlertDescription>
        </Alert>
      )}
      <div className="min-h-0 flex-1">
        <MessageList
          title={title}
          messages={messages}
          currentUserId={currentUserId}
          isLoading={isLoading}
          target={target}
          onLoadBefore={handleLoadBefore}
          onReact={handleReact}
          onEdit={startEdit}
          onDelete={handleDelete}
        />
      </div>
      <TypingIndicator />
      <MessageComposer
        loadMembers={loadMembers}
        currentUserId={currentUserId}
        draft={draft}
        placeholder={`${title} 에 메시지 보내기`}
        isEditing={editingMessage !== null}
        isSending={isSending}
        onChange={changeDraft}
        onSubmit={() => void handleSubmit()}
        onCancelEdit={resetComposer}
      />
    </>
  )
}
