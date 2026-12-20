import { useEffect } from 'react'
import { cn } from 'cn'
import { MentionText } from '@/features/users/components/MentionText'
import { useUser } from '@/features/users/userStore'
import type { UUID } from '@/shared/types/api'
import { Button } from '@/shared/ui/button'
import { unknownUserName } from '@/shared/utils/mentions'
import { contentOrFileLabel } from '@/shared/utils/messageText'
import { useMessageStore, type MessageView } from '../messageStore'

type ReplySummaryProps = {
  message: MessageView
  currentUserId: UUID | null
}

/* 답글의 원문을 한 줄로 보여 준다 */
export function ReplySummary({ message, currentUserId }: ReplySummaryProps) {
  const sender = useUser(message.senderId)

  return (
    <>
      <span className="max-w-1/2 shrink-0 truncate font-medium text-foreground">
        {message.senderId === currentUserId ? '나' : (sender?.name ?? unknownUserName)}
      </span>
      <span className="min-w-0 truncate">
        {message.status === 'DELETED' ? (
          '삭제된 메시지입니다'
        ) : (
          <MentionText content={contentOrFileLabel(message.content)} highlight={false} />
        )}
      </span>
    </>
  )
}

type ReplyQuoteProps = {
  chatRoomId: UUID
  /* 원문의 ID */
  messageId: UUID
  currentUserId: UUID | null
  onOpen: (original: MessageView) => void
}

const quoteClassName =
  'flex h-6 w-fit max-w-[80%] min-w-0 items-center justify-start gap-1.5 rounded-none border-0 border-l-2 border-border px-2 text-xs font-normal text-muted-foreground'

/* 원문이 아직 읽지 않은 구간에 있으면 따로 읽는다 */
export function ReplyQuote({ chatRoomId, messageId, currentUserId, onOpen }: ReplyQuoteProps) {
  const original = useMessageStore((state) => {
    const room = state.rooms[chatRoomId]
    return room?.messages.find((message) => message.messageId === messageId) ?? room?.originals[messageId]
  })
  const loadOriginal = useMessageStore((state) => state.loadOriginal)
  const isMissing = original === undefined

  useEffect(() => {
    if (isMissing) {
      void loadOriginal(chatRoomId, messageId)
    }
  }, [chatRoomId, isMissing, loadOriginal, messageId])

  if (!original) {
    return (
      <p data-slot="reply-quote" className={quoteClassName}>
        {isMissing ? '원문을 불러오는 중...' : '원문을 불러오지 못했습니다'}
      </p>
    )
  }

  return (
    <Button
      variant="ghost"
      size="xs"
      data-slot="reply-quote"
      className={cn(quoteClassName, 'rounded-r-sm')}
      onClick={() => onOpen(original)}
    >
      <span className="sr-only">답글 원문</span>
      <ReplySummary message={original} currentUserId={currentUserId} />
    </Button>
  )
}
