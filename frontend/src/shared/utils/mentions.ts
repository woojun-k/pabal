import type { UUID } from '../types/api'

/* 메시지 본문은 멘션을 <@userId>로 저장한다. 이름은 바뀌거나 겹칠 수 있어 보여줄 때 찾는다 */
export type ContentPart = { type: 'text'; text: string } | { type: 'mention'; userId: UUID }

export const unknownUserName = '알 수 없는 사용자'

const mentionPattern = /<@([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})>/

export const mentionToken = (userId: UUID) => `<@${userId}>`

export const parseContent = (content: string): ContentPart[] =>
  /* split은 캡처한 userId를 홀수 자리에 넣는다 */
  content
    .split(mentionPattern)
    .map((value, index): ContentPart =>
      index % 2 === 0 ? { type: 'text', text: value } : { type: 'mention', userId: value },
    )
    .filter((part) => part.type === 'mention' || part.text !== '')

export const mentionsUser = (content: string, userId: UUID | null) =>
  userId !== null && content.includes(mentionToken(userId))
