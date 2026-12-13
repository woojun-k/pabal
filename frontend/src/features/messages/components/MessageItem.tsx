import { PencilIcon, ReplyIcon, SmilePlusIcon, Trash2Icon } from 'lucide-react'
import { IconButton } from '@/shared/components/IconButton'
import { Avatar, AvatarFallback } from '@/shared/ui/avatar'
import { Bubble, BubbleContent } from '@/shared/ui/bubble'
import { Message, MessageAvatar, MessageContent, MessageFooter, MessageHeader } from '@/shared/ui/message'
import { formatTime } from '@/shared/utils/dateTime'
import type { MessageView } from '../messageStore'
import { senderInitials, senderLabel } from '../sender'

type MessageItemProps = {
  message: MessageView
  isMine: boolean
  /* 바로 앞 메시지와 보낸 사람이 같으면 아바타와 이름을 생략한다 */
  isGrouped: boolean
  onEdit: (message: MessageView) => void
  onDelete: (message: MessageView) => void
}

export function MessageItem({ message, isMine, isGrouped, onEdit, onDelete }: MessageItemProps) {
  const isDeleted = message.status === 'DELETED'
  const variant = isDeleted ? 'outline' : isMine ? 'default' : 'muted'

  return (
    <Message role="article" align={isMine ? 'end' : 'start'}>
      {isGrouped ? (
        <div className="w-8 shrink-0" />
      ) : (
        <MessageAvatar className="self-start">
          <Avatar>
            <AvatarFallback>{senderInitials(message.senderId, isMine)}</AvatarFallback>
          </Avatar>
        </MessageAvatar>
      )}
      <MessageContent className="gap-1">
        {!isGrouped && (
          <MessageHeader className="gap-2">
            <span className="text-foreground">{senderLabel(message.senderId, isMine)}</span>
            <time dateTime={message.createdAt}>{formatTime(message.createdAt)}</time>
          </MessageHeader>
        )}
        <Bubble variant={variant}>
          <BubbleContent className="whitespace-pre-wrap">
            {isDeleted ? '삭제된 메시지입니다' : message.content}
            {message.status === 'EDITED' && <span className="ml-1 text-xs">(수정됨)</span>}
          </BubbleContent>
        </Bubble>
        {message.deliveryStatus && message.deliveryStatus !== 'sent' && (
          <MessageFooter>{message.deliveryStatus}</MessageFooter>
        )}
      </MessageContent>
      {!isDeleted && (
        <div
          data-align={isMine ? 'end' : 'start'}
          className="absolute -top-2 flex rounded-lg border bg-popover opacity-0 shadow-sm transition-opacity group-focus-within/message:opacity-100 group-hover/message:opacity-100 data-[align=end]:left-0 data-[align=start]:right-0 [@media(hover:none)]:opacity-100"
        >
          <IconButton label="반응 (준비 중)" size="icon-sm" disabled>
            <SmilePlusIcon />
          </IconButton>
          <IconButton label="답글 (준비 중)" size="icon-sm" disabled>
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
    </Message>
  )
}
