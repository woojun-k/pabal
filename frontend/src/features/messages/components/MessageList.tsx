import { memo, useDeferredValue, useEffect, useEffectEvent, useLayoutEffect, useRef } from 'react'
import { cn } from 'cn'
import type { UUID } from '@/shared/types/api'
import { Marker, MarkerContent } from '@/shared/ui/marker'
import {
  MessageScroller,
  MessageScrollerButton,
  MessageScrollerContent,
  MessageScrollerItem,
  MessageScrollerProvider,
  MessageScrollerViewport,
  useMessageScroller,
  useMessageScrollerScrollable,
} from '@/shared/ui/message-scroller'
import { hasImage } from '@/shared/utils/mentions'
import { isOptimisticMessage } from '@/shared/utils/messageReconciliation'
import type { MessageView } from '../messageStore'
import { MessageGap } from './MessageGap'
import { MessageItem } from './MessageItem'

export type MessageTarget = {
  sequence: number
  /* 이동할 때마다 바뀐다. 같은 메시지로 다시 이동하는 것을 구분한다 */
  key: string
}

type MessageListProps = {
  title: string
  messages: MessageView[]
  currentUserId: UUID | null
  isLoading: boolean
  target: MessageTarget | null
  onLoadBefore: (sequence: number) => Promise<void>
  onReact: (message: MessageView, emoji: string) => void
  onReply: (message: MessageView) => void
  onOpenOriginal: (original: MessageView) => void
  onEdit: (message: MessageView) => void
  onDelete: (message: MessageView) => void
}

/* sequence는 방마다 1부터 빠짐없이 늘어나므로 번호가 건너뛰면 아직 읽지 않은 메시지가 있다 */
const hasGapBefore = (messages: MessageView[], index: number) =>
  !isOptimisticMessage(messages[index]) &&
  messages[index].sequence > (messages[index - 1]?.sequence ?? 0) + 1

const maxImmediateMessages = 5

/* 지난 대화를 읽던 중에는 새 메시지를 따라 내려가지 않지만, 직접 보낸 메시지는 바로 보여야 한다 */
function ScrollToSending({ messages }: { messages: MessageView[] }) {
  const { scrollToEnd } = useMessageScroller()
  const lastMessage = messages.at(-1)
  const sendingId = lastMessage?.deliveryStatus === 'sending' ? lastMessage.clientMessageId : null

  useEffect(() => {
    if (sendingId) {
      scrollToEnd()
    }
  }, [scrollToEnd, sendingId])

  return null
}

/* 반응이나 수정으로 메시지의 높이가 바뀌면 scroller는 한 프레임 늦게 맨 아래로 따라간다.
   그동안 아래의 메시지가 밀렸다가 돌아오며 떨리므로 화면에 그리기 전에 맞춘다 */
function KeepAtEnd({ messages }: { messages: MessageView[] }) {
  const { scrollToEnd } = useMessageScroller()
  const { end: canScrollDown } = useMessageScrollerScrollable()
  const keepAtEnd = useEffectEvent(() => {
    if (!canScrollDown) {
      scrollToEnd()
    }
  })

  useLayoutEffect(() => {
    keepAtEnd()
  }, [messages])

  return null
}

/* 검색 결과처럼 고른 메시지를 가운데에 보여 주고 잠시 배경색으로 표시한다.
   목록을 다 그리기 전에 옮기면 뒤이어 그린 메시지 때문에 자리가 밀리므로 isSettled까지 기다린다 */
function ScrollToTarget({
  messages,
  target,
  isSettled,
}: {
  messages: MessageView[]
  target: MessageTarget | null
  isSettled: boolean
}) {
  const { scrollToMessage } = useMessageScroller()
  const handledKey = useRef<string | null>(null)
  const messageId = target && messages.find(({ sequence }) => sequence === target.sequence)?.clientMessageId

  useEffect(() => {
    if (!target || !messageId || !isSettled || handledKey.current === target.key) {
      return
    }

    handledKey.current = target.key
    scrollToMessage(messageId, { align: 'center' })
    document
      .querySelector(`[data-message-id="${messageId}"]`)
      ?.animate(
        [
          { backgroundColor: 'color-mix(in oklab, var(--primary) 20%, transparent)' },
          { backgroundColor: 'transparent' },
        ],
        { duration: 2_500, easing: 'ease-in' },
      )
  }, [isSettled, messageId, scrollToMessage, target])

  return null
}

/* 글자를 입력할 때마다 목록까지 다시 그리지 않는다 */
export const MessageList = memo(function MessageList({
  title,
  messages: latestMessages,
  currentUserId,
  isLoading,
  target,
  onLoadBefore,
  onReact,
  onReply,
  onOpenOriginal,
  onEdit,
  onDelete,
}: MessageListProps) {
  /* 이전 메시지를 한꺼번에 그리느라 스크롤이 멈추지 않도록, 나눠서 그린 뒤 화면에 반영한다.
     주고받은 메시지 몇 개는 금방 그리므로 미루지 않고 바로 보여준다 */
  const deferredMessages = useDeferredValue(latestMessages)
  const messages =
    latestMessages.length - deferredMessages.length > maxImmediateMessages ? deferredMessages : latestMessages

  return (
    <MessageScrollerProvider autoScroll defaultScrollPosition="end">
      <ScrollToSending messages={latestMessages} />
      <KeepAtEnd messages={messages} />
      <ScrollToTarget
        messages={messages}
        target={target}
        isSettled={!isLoading && messages === latestMessages}
      />
      <MessageScroller>
        <MessageScrollerViewport aria-label="메시지 목록" aria-busy={isLoading}>
          <MessageScrollerContent className="mx-auto w-full max-w-4xl gap-3 px-4 pt-6 pb-10">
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
                  className={cn(
                    /* content-visibility는 항목 밖을 그리지 않는다. 메시지 아래의 버튼이 다음 메시지 위에 보이게 한다 */
                    'relative focus-within:z-10 focus-within:[content-visibility:visible] hover:z-20 hover:[content-visibility:visible] has-data-popup-open:z-20 has-data-popup-open:[content-visibility:visible]',
                    /* 그리기 전의 높이를 한 줄짜리 메시지로 잡아야 스크롤할 때 전체 높이가 덜 바뀐다 */
                    '[contain-intrinsic-size:auto_2.5625rem]',
                    /* 이미지는 한 줄보다 훨씬 높아서, 그리기 전의 높이를 어림하면 스크롤이 크게 튄다 */
                    (hasGap || hasImage(message.content)) && '[content-visibility:visible]',
                  )}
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
                    onReply={onReply}
                    onOpenOriginal={onOpenOriginal}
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
})
