import { useAuthStore } from '@/features/auth/authStore'
import type { UUID } from '@/shared/types/api'
import { imageLabel, parseContent, unknownUserName } from '@/shared/utils/mentions'
import { cn } from 'cn'
import { useUser } from '../userStore'

/* 본문을 한 줄로 보여 준다. 이미지는 말로 바꾼다 */
type MentionTextProps = {
  content: string
  /* 목록 미리보기처럼 강조가 필요 없는 곳에서는 끈다 */
  highlight?: boolean
}

export function MentionText({ content, highlight = true }: MentionTextProps) {
  return parseContent(content).map((part, index) => {
    switch (part.type) {
      case 'text':
        return part.text
      case 'mention':
        return <Mention key={index} userId={part.userId} highlight={highlight} />
      case 'image':
        return imageLabel
    }
  })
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
