import { useEffect, useState } from 'react'
import { notify } from '@/features/notifications/notifications'
import type { RoomMemberResponse, UUID } from '@/shared/types/api'
import type { MentionQuery } from './editor/document'

const maxCandidates = 6

export const mentionOptionId = (listId: string, index: number) => `${listId}-${index}`

type MentionPickerParams = {
  loadMembers: () => Promise<RoomMemberResponse[]>
  currentUserId: UUID | null
  /* 커서 앞에 쓰고 있는 멘션 */
  query: MentionQuery | null
  onPick: (query: MentionQuery, member: RoomMemberResponse) => void
}

export function useMentionPicker({ loadMembers, currentUserId, query, onPick }: MentionPickerParams) {
  const [members, setMembers] = useState<RoomMemberResponse[]>([])
  const [active, setActive] = useState({ keyword: '', index: 0 })
  const [dismissedKeyword, setDismissedKeyword] = useState<string | null>(null)
  const isQuerying = query !== null

  /* 그사이 들어오거나 나간 멤버를 반영하도록 @를 입력할 때마다 다시 불러온다 */
  useEffect(() => {
    if (!isQuerying) {
      return
    }

    let isCurrent = true
    loadMembers()
      .then((loaded) => isCurrent && setMembers(loaded))
      .catch(
        () => isCurrent && notify({ kind: 'error', title: '멤버 목록을 불러오지 못했습니다', key: 'room-members' }),
      )

    return () => {
      isCurrent = false
      /* 다음 @ 입력은 처음부터 고른다 */
      setActive({ keyword: '', index: 0 })
      setDismissedKeyword(null)
    }
  }, [isQuerying, loadMembers])

  const candidates =
    query && dismissedKeyword !== query.keyword
      ? members
          .filter(
            (member) =>
              member.userId !== currentUserId && member.name.toLowerCase().includes(query.keyword),
          )
          .slice(0, maxCandidates)
      : []
  const activeIndex =
    active.keyword === query?.keyword ? Math.min(active.index, candidates.length - 1) : 0
  const setActiveIndex = (index: number) => setActive({ keyword: query?.keyword ?? '', index })

  const pick = (member: RoomMemberResponse) => {
    if (query) {
      onPick(query, member)
    }
  }

  /* 목록이 키를 처리했으면 true를 돌려준다 */
  const handleKeyDown = (event: KeyboardEvent) => {
    if (candidates.length === 0 || event.isComposing) {
      return false
    }

    switch (event.key) {
      case 'ArrowDown':
        setActiveIndex((activeIndex + 1) % candidates.length)
        break
      case 'ArrowUp':
        setActiveIndex((activeIndex - 1 + candidates.length) % candidates.length)
        break
      case 'Enter':
      case 'Tab':
        if (event.shiftKey) {
          return false
        }
        pick(candidates[activeIndex])
        break
      case 'Escape':
        setDismissedKeyword(query?.keyword ?? null)
        break
      default:
        return false
    }

    event.preventDefault()
    return true
  }

  return { candidates, activeIndex, setActiveIndex, pick, handleKeyDown }
}
