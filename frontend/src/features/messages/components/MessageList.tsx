import type { UUID } from '@/shared/types/api'
import { Marker, MarkerContent } from '@/shared/ui/marker'
import {
  MessageScroller,
  MessageScrollerButton,
  MessageScrollerContent,
  MessageScrollerItem,
  MessageScrollerProvider,
  MessageScrollerViewport,
} from '@/shared/ui/message-scroller'
import type { MessageView } from '../messageStore'
import { MessageItem } from './MessageItem'

type MessageListProps = {
  title: string
  messages: MessageView[]
  currentUserId: UUID | null
  isLoading: boolean
  onReact: (message: MessageView, emoji: string) => void
  onEdit: (message: MessageView) => void
  onDelete: (message: MessageView) => void
}

export function MessageList({
  title,
  messages,
  currentUserId,
  isLoading,
  onReact,
  onEdit,
  onDelete,
}: MessageListProps) {
  return (
    <MessageScrollerProvider autoScroll defaultScrollPosition="end">
      <MessageScroller>
        <MessageScrollerViewport aria-label="메시지 목록" aria-busy={isLoading}>
          <MessageScrollerContent className="mx-auto w-full max-w-4xl gap-3 px-4 py-6">
            <MessageScrollerItem>
              <h2 className="font-heading text-2xl font-bold">{title}</h2>
              <p className="text-sm text-muted-foreground">{title} 대화의 시작입니다.</p>
            </MessageScrollerItem>
            <MessageScrollerItem>
              <Marker variant="separator">
                <MarkerContent>오늘</MarkerContent>
              </Marker>
            </MessageScrollerItem>
            {messages.length === 0 && (
              <MessageScrollerItem>
                <p className="text-sm text-muted-foreground">
                  {isLoading ? '메시지를 불러오는 중...' : '아직 메시지가 없습니다.'}
                </p>
              </MessageScrollerItem>
            )}
            {messages.map((message, index) => (
              <MessageScrollerItem key={message.clientMessageId} messageId={message.clientMessageId}>
                <MessageItem
                  message={message}
                  currentUserId={currentUserId}
                  isGrouped={messages[index - 1]?.senderId === message.senderId}
                  onReact={onReact}
                  onEdit={onEdit}
                  onDelete={onDelete}
                />
              </MessageScrollerItem>
            ))}
          </MessageScrollerContent>
        </MessageScrollerViewport>
        <MessageScrollerButton />
      </MessageScroller>
    </MessageScrollerProvider>
  )
}
