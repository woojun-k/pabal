import { UserAvatar } from '@/features/users/components/UserAvatar'
import { useUser } from '@/features/users/userStore'
import type { RoomMemberResponse } from '@/shared/types/api'
import { cn } from 'cn'
import { mentionOptionId } from '../useMentionPicker'

type MentionListProps = {
  id: string
  members: RoomMemberResponse[]
  activeIndex: number
  onHover: (index: number) => void
  onPick: (member: RoomMemberResponse) => void
}

export function MentionList({ id, members, activeIndex, onHover, onPick }: MentionListProps) {
  return (
    <div
      id={id}
      role="listbox"
      aria-label="멘션할 멤버"
      className="absolute bottom-full left-4 z-20 mb-1 w-64 max-w-[calc(100%-2rem)] rounded-lg border bg-popover p-1 text-popover-foreground shadow-md"
    >
      {members.map((member, index) => (
        <div
          key={member.userId}
          id={mentionOptionId(id, index)}
          role="option"
          aria-selected={index === activeIndex}
          className={cn(
            'flex cursor-pointer items-center gap-2 rounded-md px-2 py-1 text-sm',
            index === activeIndex && 'bg-accent text-accent-foreground',
          )}
          onMouseMove={() => onHover(index)}
          /* 입력창이 focus와 커서 위치를 잃지 않게 한다 */
          onMouseDown={(event) => event.preventDefault()}
          onClick={() => onPick(member)}
        >
          <MemberAvatar member={member} />
          <span className="truncate">{member.name}</span>
        </div>
      ))}
    </div>
  )
}

function MemberAvatar({ member }: { member: RoomMemberResponse }) {
  const user = useUser(member.userId)

  return <UserAvatar name={member.name} imageUrl={user?.profileImageUrl ?? null} />
}
