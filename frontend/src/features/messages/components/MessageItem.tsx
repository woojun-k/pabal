import { memo } from 'react'
import { cn } from 'cn'
import { PencilIcon, ReplyIcon, SmilePlusIcon, Trash2Icon } from 'lucide-react'
import { UserAvatar } from '@/features/users/components/UserAvatar'
import { useUser } from '@/features/users/userStore'
import { IconButton } from '@/shared/components/IconButton'
import type { UUID } from '@/shared/types/api'
import { Bubble, BubbleContent } from '@/shared/ui/bubble'
import { Message, MessageAvatar, MessageContent, MessageFooter, MessageHeader } from '@/shared/ui/message'
import { formatTime } from '@/shared/utils/dateTime'
import { isOptimisticMessage } from '@/shared/utils/messageReconciliation'
import type { MessageView } from '../messageStore'
import { EmojiPicker } from './EmojiPicker'
import { MessageBody } from './MessageBody'
import { MessageFiles } from './MessageFiles'
import { MessageReactions } from './MessageReactions'
import { ReplyQuote } from './ReplyQuote'

type MessageItemProps = {
  message: MessageView
  currentUserId: UUID | null
  /* 바로 앞 메시지와 보낸 사람이 같으면 아바타와 이름을 생략한다. 수정한 메시지는 시간 옆에 표시를 남긴다 */
  isGrouped: boolean
  onReact: (message: MessageView, emoji: string) => void
  onReply: (message: MessageView) => void
  onOpenOriginal: (original: MessageView) => void
  onEdit: (message: MessageView) => void
  onDelete: (message: MessageView) => void
}

const quickReactions = [
  { value: '👍', name: '좋아요' },
  { value: '❤️', name: '하트' },
  { value: '😂', name: '웃겨요' },
  { value: '🎉', name: '축하해요' },
]

/* 메시지가 많으면 새 메시지를 받거나 글자를 입력할 때마다 전부 다시 그리느라 화면이 멈춘다 */
export const MessageItem = memo(function MessageItem({
  message,
  currentUserId,
  isGrouped,
  onReact,
  onReply,
  onOpenOriginal,
  onEdit,
  onDelete,
}: MessageItemProps) {
  const isMine = message.senderId === currentUserId
  const sender = useUser(message.senderId)
  const senderName = sender?.name ?? `사용자 ${message.senderId.slice(-4)}`
  const isDeleted = message.status === 'DELETED'
  const isSending = message.deliveryStatus === 'sending'
  const isEdited = message.status === 'EDITED'
  const variant = isDeleted ? 'outline' : isMine ? 'default' : 'muted'

  return (
    <Message role="article" align={isMine ? 'end' : 'start'}>
      {isGrouped ? (
        <div className="w-8 shrink-0" />
      ) : (
        <MessageAvatar className="self-start">
          <UserAvatar name={senderName} imageUrl={sender?.profileImageUrl ?? null} />
        </MessageAvatar>
      )}
      <MessageContent className="gap-1">
        {(!isGrouped || isEdited) && (
          <MessageHeader className="gap-2">
            {!isGrouped && <span className="text-foreground">{isMine ? '나' : senderName}</span>}
            <time dateTime={message.createdAt}>{formatTime(message.createdAt)}</time>
            {isEdited && <span>수정됨</span>}
          </MessageHeader>
        )}
        {!isDeleted && message.replyToMessageId && (
          <ReplyQuote
            chatRoomId={message.chatRoomId}
            messageId={message.replyToMessageId}
            currentUserId={currentUserId}
            onOpen={onOpenOriginal}
          />
        )}
        {/* 좁은 화면에서도 말풍선 옆에 버튼 자리를 남긴다 */}
        <Bubble
          variant={variant}
          className={cn(
            isMine ? 'max-w-[min(80%,calc(100%-7.5rem))]' : 'max-w-[min(80%,calc(100%-4rem))]',
            /* 대부분 바로 보내지므로 늦어질 때만 흐리게 한다. 글자를 넣었다 빼면 대화 전체가 위아래로 흔들린다 */
            isSending && 'opacity-60 transition-opacity delay-500 starting:opacity-100',
          )}
        >
          {(isDeleted || message.content) && (
            <BubbleContent className="whitespace-pre-wrap">
              {isDeleted ? '삭제된 메시지입니다' : <MessageBody chatRoomId={message.chatRoomId} content={message.content} />}
            </BubbleContent>
          )}
          {!isDeleted && message.files.length > 0 && (
            <MessageFiles chatRoomId={message.chatRoomId} files={message.files} />
          )}
          {isSending && <span className="sr-only">보내는 중</span>}
          {!isDeleted && (
            /* 목록 항목은 content-visibility 때문에 영역 밖을 그리지 않으므로 위아래로 벗어나지 않게 둔다 */
            <div
              data-align={isMine ? 'end' : 'start'}
              className="absolute top-1 flex rounded-lg border bg-popover opacity-0 shadow-sm transition-opacity group-focus-within/message:opacity-100 group-hover/message:opacity-100 has-data-popup-open:opacity-100 data-[align=end]:right-full data-[align=end]:mr-1 data-[align=start]:left-full data-[align=start]:ml-1 [@media(hover:none)]:opacity-100"
            >
              <EmojiPicker
                currentUserId={currentUserId}
                label="반응"
                icon={<SmilePlusIcon />}
                quickEmojis={quickReactions}
                /* 마우스로 골랐을 때 버튼에 focus가 남으면 버튼 줄이 사라지지 않는다 */
                finalFocus={(closeType) => closeType === 'keyboard'}
                onPick={(emoji) => onReact(message, emoji)}
              />
              <IconButton
                label="답글"
                size="icon-sm"
                /* 아직 저장되지 않은 메시지에는 답글을 달 수 없다 */
                disabled={isOptimisticMessage(message)}
                onClick={() => onReply(message)}
              >
                <ReplyIcon />
              </IconButton>
              {isMine && (
                <>
                  <IconButton label="수정" size="icon-sm" onClick={() => onEdit(message)}>
                    <PencilIcon />
                  </IconButton>
                  <IconButton label="삭제" size="icon-sm" onClick={() => onDelete(message)}>
                    <Trash2Icon />
                  </IconButton>
                </>
              )}
            </div>
          )}
        </Bubble>
        {!isDeleted && message.reactions.length > 0 && (
          <MessageReactions
            reactions={message.reactions}
            currentUserId={currentUserId}
            onToggle={(emoji) => onReact(message, emoji)}
          />
        )}
        {message.deliveryStatus === 'failed' && <MessageFooter>{message.deliveryStatus}</MessageFooter>}
      </MessageContent>
    </Message>
  )
})
