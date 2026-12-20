import { useCallback, useEffect, useState } from 'react'
import { BellIcon, BellOffIcon, EllipsisIcon, SearchIcon } from 'lucide-react'
import { isRoomMuted, useNotificationSettingsStore } from '@/features/notifications/notificationSettingsStore'
import { RoomTypeIcon } from '@/features/rooms/components/RoomTypeIcon'
import { roomDisplayName } from '@/features/rooms/roomName'
import { listRoomMembers } from '@/features/rooms/roomsApi'
import { useSearchStore } from '@/features/search/searchStore'
import { TypingIndicator } from '@/features/typing/components/TypingIndicator'
import { useTypingSender } from '@/features/typing/useTypingSender'
import { IconButton } from '@/shared/components/IconButton'
import { PageHeader } from '@/shared/components/PageHeader'
import type { RoomResponse, UUID } from '@/shared/types/api'
import { Alert, AlertDescription } from '@/shared/ui/alert'
import { useMessageStore, type MessageView } from '../messageStore'
import { useDraft } from '../useDraft'
import { uploadedFiles, useDraftFiles } from '../useDraftFiles'
import { MessageComposer } from './MessageComposer'
import { MessageList, type MessageTarget } from './MessageList'

type MessagePanelProps = {
  room: RoomResponse
  currentUserId: UUID | null
  /* 방을 연 뒤 이동할 메시지 */
  target: MessageTarget | null
  onOpenMessage: (roomId: UUID, sequence: number) => void
}

const noMessages: MessageView[] = []

/* 작성 중인 내용과 스크롤 위치는 방마다 따로 가져야 하므로 room.roomId를 key로 렌더링한다 */
export function MessagePanel({ room, currentUserId, target, onOpenMessage }: MessagePanelProps) {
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
    replyTextMessage,
    editTextMessage,
    deleteTextMessage,
    toggleReaction,
  } = useMessageStore()
  const openSearch = useSearchStore((state) => state.openSearch)
  const isMuted = useNotificationSettingsStore((state) => isRoomMuted(state, currentUserId, roomId))
  const setRoomMuted = useNotificationSettingsStore((state) => state.setRoomMuted)
  const { content, source, changeDraft, replaceDraft } = useDraft()
  const { files, addFiles, removeFile, clearFiles } = useDraftFiles()
  const [editingMessage, setEditingMessage] = useState<MessageView | null>(null)
  const [replyingTo, setReplyingTo] = useState<MessageView | null>(null)
  /* 답글을 쓰는 동안 원문이 바뀌면 바뀐 내용을 보여 준다 */
  const replyTo =
    replyingTo && (messages.find(({ messageId }) => messageId === replyingTo.messageId) ?? replyingTo)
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

  const startReply = useCallback(
    (message: MessageView) => {
      if (editingMessage) {
        setEditingMessage(null)
        replaceDraft('')
      }
      setReplyingTo(message)
    },
    [editingMessage, replaceDraft],
  )

  const handleOpenOriginal = useCallback(
    (original: MessageView) => onOpenMessage(roomId, original.sequence),
    [onOpenMessage, roomId],
  )

  const startEdit = useCallback((message: MessageView) => {
    setReplyingTo(null)
    clearFiles()
    setEditingMessage(message)
    replaceDraft(message.content)
  }, [clearFiles, replaceDraft])

  const handleChange = (next: string) => {
    changeDraft(next)

    /* 이미 보낸 메시지를 고치는 것은 새 메시지를 쓰는 것이 아니므로 알리지 않는다 */
    if (!editingMessage && next.trim()) {
      keepTyping()
    } else {
      stopTyping()
    }
  }

  const resetComposer = () => {
    stopTyping()
    setEditingMessage(null)
    setReplyingTo(null)
    replaceDraft('')
    clearFiles()
  }

  const handleSubmit = async () => {
    if (!currentUserId || (!content && files.length === 0)) {
      return
    }

    /* 응답을 기다리는 동안 입력한 다음 메시지를 지우지 않도록 요청 전에 비운다 */
    resetComposer()

    if (editingMessage) {
      await editTextMessage(roomId, editingMessage.messageId, content)
    } else if (replyTo) {
      await replyTextMessage(roomId, currentUserId, replyTo.messageId, content, uploadedFiles(files))
    } else {
      await sendTextMessage(roomId, currentUserId, content, uploadedFiles(files))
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
            <IconButton
              label={isMuted ? '이 대화방 알림 켜기' : '이 대화방 알림 끄기'}
              variant={isMuted ? 'secondary' : 'ghost'}
              size={isMuted ? 'sm' : 'icon'}
              disabled={!currentUserId}
              onClick={() => currentUserId && setRoomMuted(currentUserId, roomId, !isMuted)}
            >
              {isMuted ? (
                <>
                  <BellOffIcon />
                  알림 꺼짐
                </>
              ) : (
                <BellIcon />
              )}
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
          onReply={startReply}
          onOpenOriginal={handleOpenOriginal}
          onEdit={startEdit}
          onDelete={handleDelete}
        />
      </div>
      <TypingIndicator />
      <MessageComposer
        chatRoomId={roomId}
        loadMembers={loadMembers}
        currentUserId={currentUserId}
        source={source}
        content={content}
        files={files}
        placeholder={`${title} 에 메시지 보내기`}
        isEditing={editingMessage !== null}
        replyTo={replyTo}
        isSending={isSending}
        onChange={handleChange}
        onAddFiles={addFiles}
        onRemoveFile={removeFile}
        onSubmit={() => void handleSubmit()}
        onCancelEdit={resetComposer}
        onCancelReply={() => setReplyingTo(null)}
      />
    </>
  )
}
