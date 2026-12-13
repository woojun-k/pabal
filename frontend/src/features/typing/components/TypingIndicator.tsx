import { Fragment } from 'react'
import { useUser } from '@/features/users/userStore'
import type { UUID } from '@/shared/types/api'
import { unknownUserName } from '@/shared/utils/mentions'
import { useTypingStore } from '../typingStore'

const maxNames = 2

/* 나타나고 사라질 때 대화가 움직이지 않도록 항상 같은 높이를 차지한다 */
export function TypingIndicator() {
  const userIds = useTypingStore((state) => state.userIds)

  return (
    <div
      role="status"
      className="mx-auto flex h-7 w-full max-w-4xl shrink-0 items-center gap-2 px-6 text-xs text-muted-foreground"
    >
      {userIds.length > 0 && (
        <>
          <TypingDots />
          <p className="min-w-0 truncate">
            {userIds.length > maxNames
              ? `${userIds.length}명이`
              : userIds.map((userId, index) => (
                  <Fragment key={userId}>
                    {index > 0 && ', '}
                    <UserName userId={userId} />
                    {index === userIds.length - 1 && '님이'}
                  </Fragment>
                ))}{' '}
            입력 중입니다
          </p>
        </>
      )}
    </div>
  )
}

function TypingDots() {
  return (
    <span aria-hidden="true" className="flex gap-1">
      {['-0.3s', '-0.15s', '0s'].map((animationDelay) => (
        <span
          key={animationDelay}
          className="size-1.5 animate-bounce rounded-full bg-primary motion-reduce:animate-none"
          style={{ animationDelay }}
        />
      ))}
    </span>
  )
}

function UserName({ userId }: { userId: UUID }) {
  return useUser(userId)?.name ?? unknownUserName
}
