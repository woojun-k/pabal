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

  const hasReactions = !isDeleted && message.reactions.length > 0
  /* 말풍선과 파일이 함께 있으면 버튼은 파일 아래가 아니라 말풍선 바로 아래에 둔다 */
  const isAboveFiles = message.content !== '' && message.files.length > 0

  const actions = !isDeleted && (
    /* 크기가 없는 자리에서 띄우므로 대화의 높이는 바뀌지 않는다. 마우스가 없으면 계속 보이므로 자리를 차지한다 */
    <div className="relative size-0 shrink-0 [@media(hover:none)]:size-auto">
      <div
        data-slot="message-actions"
        className={cn(
          'pointer-events-none absolute top-0 z-10 w-max opacity-0 group-data-[align=end]/message:right-0 group-data-[align=start]/message:left-0',
          /* 말풍선에서 버튼으로 마우스를 옮기는 동안 빈틈이 없도록 margin 대신 padding을 쓴다 */
          (isAboveFiles || !hasReactions) && 'pt-1',
          /* 반응과 파일은 눌러야 하므로 그 위에서는 버튼을 띄우지 않는다 */
          'group-[:hover:not(:has([data-hides-actions]:hover))]/message:pointer-events-auto group-[:hover:not(:has([data-hides-actions]:hover))]/message:opacity-100',
          /* 반응을 지나 그 옆의 버튼으로 가는 동안에는 잠깐 남겨 둔다 */
          'group-[:has([data-hides-actions]:hover)]/message:[transition:opacity_0s_200ms,pointer-events_0s_200ms_allow-discrete]',
          'has-focus-visible:pointer-events-auto has-focus-visible:opacity-100 has-data-popup-open:pointer-events-auto has-data-popup-open:opacity-100',
          '[@media(hover:none)]:pointer-events-auto [@media(hover:none)]:static [@media(hover:none)]:opacity-100',
        )}
      >
        <div className="flex rounded-lg border bg-popover shadow-sm">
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
      </div>
    </div>
  )

  return (
    <Message role="article" align={isMine ? 'end' : 'start'}>
      {isGrouped ? (
        <div className="w-8 shrink-0" />
      ) : (
        <MessageAvatar className="self-start">
          <UserAvatar name={senderName} imageUrl={sender?.profileImageUrl ?? null} />
        </MessageAvatar>
      )}
      <MessageContent className="relative gap-1">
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
        <Bubble
          variant={variant}
          align={isMine ? 'end' : 'start'}
          className={cn(
            /* 대부분 바로 보내지므로 늦어질 때만 흐리게 한다. 글자를 넣었다 빼면 대화 전체가 위아래로 흔들린다 */
            isSending && 'opacity-60 transition-opacity delay-500 starting:opacity-100',
          )}
        >
          {(isDeleted || message.content) && (
            <BubbleContent className="whitespace-pre-wrap">
              {isDeleted ? '삭제된 메시지입니다' : <MessageBody chatRoomId={message.chatRoomId} content={message.content} />}
            </BubbleContent>
          )}
          {isAboveFiles && actions && <div className="-mt-1 flex flex-col group-data-[align=end]/message:items-end [@media(hover:none)]:mt-0">{actions}</div>}
          {!isDeleted && message.files.length > 0 && (
            <div className="contents" data-hides-actions={isAboveFiles ? '' : undefined}>
              <MessageFiles chatRoomId={message.chatRoomId} files={message.files} />
            </div>
          )}
          {isSending && <span className="sr-only">보내는 중</span>}
        </Bubble>
        {(hasReactions || (actions && !isAboveFiles)) && (
          <div
            className={cn(
              'flex w-full items-start gap-1 group-data-[align=end]/message:flex-row-reverse',
              !hasReactions && 'absolute top-full [@media(hover:none)]:static',
            )}
          >
            {hasReactions && (
              <MessageReactions
                reactions={message.reactions}
                currentUserId={currentUserId}
                onToggle={(emoji) => onReact(message, emoji)}
              />
            )}
            {!isAboveFiles && actions}
          </div>
        )}
        {message.deliveryStatus === 'failed' && <MessageFooter>{message.deliveryStatus}</MessageFooter>}
      </MessageContent>
    </Message>
  )
})
