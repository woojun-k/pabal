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
import { isOptimisticMessage } from '@/shared/utils/messageReconciliation'
import type { MessageView } from '../messageStore'
import { MessageGap } from './MessageGap'
import { MessageItem } from './MessageItem'

type MessageListProps = {
  title: string
  messages: MessageView[]
  currentUserId: UUID | null
  isLoading: boolean
  onLoadBefore: (sequence: number) => Promise<void>
  onReact: (message: MessageView, emoji: string) => void
  onEdit: (message: MessageView) => void
  onDelete: (message: MessageView) => void
}

/* sequence는 방마다 1부터 빠짐없이 늘어나므로 번호가 건너뛰면 아직 읽지 않은 메시지가 있다 */
const hasGapBefore = (messages: MessageView[], index: number) =>
  !isOptimisticMessage(messages[index]) &&
  messages[index].sequence > (messages[index - 1]?.sequence ?? 0) + 1

export function MessageList({
  title,
  messages,
  currentUserId,
  isLoading,
  onLoadBefore,
  onReact,
  onEdit,
  onDelete,
}: MessageListProps) {
  return (
    <MessageScrollerProvider autoScroll defaultScrollPosition="end">
      <MessageScroller>
        <MessageScrollerViewport aria-label="메시지 목록" aria-busy={isLoading}>
          <MessageScrollerContent className="mx-auto w-full max-w-4xl gap-3 px-4 py-6">
            {(messages.length === 0 || !hasGapBefore(messages, 0)) && (
              <>
                <MessageScrollerItem>
                  <h2 className="font-heading text-2xl font-bold">{title}</h2>
                  <p className="text-sm text-muted-foreground">{title} 대화의 시작입니다.</p>
                </MessageScrollerItem>
                <MessageScrollerItem>
                  <Marker variant="separator">
                    <MarkerContent>오늘</MarkerContent>
                  </Marker>
                </MessageScrollerItem>
              </>
            )}
            {messages.length === 0 && (
              <MessageScrollerItem>
                <p className="text-sm text-muted-foreground">
                  {isLoading ? '메시지를 불러오는 중...' : '아직 메시지가 없습니다.'}
                </p>
              </MessageScrollerItem>
            )}
            {messages.map((message, index) => {
              const hasGap = hasGapBefore(messages, index)

              return (
                <MessageScrollerItem
                  key={message.clientMessageId}
                  messageId={message.clientMessageId}
                  /* 화면 밖이라 그리지 않은 항목의 안쪽은 관찰할 수 없다 */
                  className={hasGap ? '[content-visibility:visible]' : undefined}
                >
                  {/* 따로 항목으로 두면 앞에 메시지가 붙을 때 scroller가 위치를 지키지 못한다 */}
                  {hasGap && (
                    <MessageGap
                      after={messages[index - 1]?.sequence ?? 0}
                      before={message.sequence}
                      onLoadBefore={onLoadBefore}
                    />
                  )}
                  <MessageItem
                    message={message}
                    currentUserId={currentUserId}
                    isGrouped={!hasGap && messages[index - 1]?.senderId === message.senderId}
                    onReact={onReact}
                    onEdit={onEdit}
                    onDelete={onDelete}
                  />
                </MessageScrollerItem>
              )
            })}
          </MessageScrollerContent>
        </MessageScrollerViewport>
        <MessageScrollerButton />
      </MessageScroller>
    </MessageScrollerProvider>
  )
}
