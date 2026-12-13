import { useAuthStore } from '@/features/auth/authStore'
import type { UUID } from '@/shared/types/api'
import { parseContent, unknownUserName } from '@/shared/utils/mentions'
import { cn } from 'cn'
import { useUser } from '../userStore'

type MentionTextProps = {
  content: string
  /* 목록 미리보기처럼 강조가 필요 없는 곳에서는 끈다 */
  highlight?: boolean
}

export function MentionText({ content, highlight = true }: MentionTextProps) {
  return parseContent(content).map((part, index) =>
    part.type === 'text' ? (
      part.text
    ) : (
      <Mention key={index} userId={part.userId} highlight={highlight} />
    ),
  )
}

function Mention({ userId, highlight }: { userId: UUID; highlight: boolean }) {
  const user = useUser(userId)
  const isMe = useAuthStore((state) => state.userId === userId)

  return (
    <span
      data-mention={isMe ? 'me' : 'other'}
      className={cn(
        highlight && 'rounded-sm px-1 font-medium',
        highlight && (isMe ? 'bg-primary text-primary-foreground' : 'bg-current/10'),
      )}
    >
      @{user?.name ?? unknownUserName}
    </span>
  )
}
