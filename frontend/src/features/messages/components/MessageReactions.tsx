import { useUser } from '@/features/users/userStore'
import type { MessageReaction, UUID } from '@/shared/types/api'
import { Button } from '@/shared/ui/button'
import { Tooltip, TooltipContent, TooltipTrigger } from '@/shared/ui/tooltip'
import { unknownUserName } from '@/shared/utils/mentions'

type MessageReactionsProps = {
  reactions: MessageReaction[]
  currentUserId: UUID | null
  onToggle: (emoji: string) => void
}

const maxNames = 10

export function MessageReactions({ reactions, currentUserId, onToggle }: MessageReactionsProps) {
  return (
    <div
      data-slot="message-reactions"
      role="group"
      aria-label="반응"
      className="flex max-w-[80%] flex-wrap gap-1 group-data-[align=end]/message:justify-end"
    >
      {reactions.map(({ emoji, userIds }) => {
        const isMine = currentUserId !== null && userIds.includes(currentUserId)

        return (
          <Tooltip key={emoji}>
            <TooltipTrigger
              render={
                <Button
                  variant="outline"
                  size="xs"
                  className="rounded-full aria-pressed:border-primary aria-pressed:bg-primary/10"
                  aria-pressed={isMine}
                  aria-label={`${emoji} 반응 ${userIds.length}명`}
                  onClick={() => onToggle(emoji)}
                >
                  <span className="text-sm">{emoji}</span>
                  {userIds.length}
                </Button>
              }
            />
            {/* 위에 있는 메시지 버튼을 가리지 않게 한다 */}
            <TooltipContent side="bottom">
              <span>
                {userIds.slice(0, maxNames).map((userId, index) => (
                  <span key={userId}>
                    {index > 0 && ', '}
                    <ReactorName userId={userId} isMe={userId === currentUserId} />
                  </span>
                ))}
                {userIds.length > maxNames && ` 외 ${userIds.length - maxNames}명`}
              </span>
            </TooltipContent>
          </Tooltip>
        )
      })}
    </div>
  )
}

function ReactorName({ userId, isMe }: { userId: UUID; isMe: boolean }) {
  const user = useUser(userId)

  return isMe ? '나' : (user?.name ?? unknownUserName)
}
