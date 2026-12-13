import type { UUID } from '@/shared/types/api'
import { mentionToken, parseContent } from '@/shared/utils/mentions'

type DraftMention = { userId: UUID; start: number; end: number }

/* 입력창에는 이름을 보여주고, 멘션이 차지하는 구간을 따로 기억해 동명이인도 구분한다 */
export type MessageDraft = {
  text: string
  mentions: DraftMention[]
}

export type MentionQuery = { start: number; end: number; keyword: string }

export const emptyDraft: MessageDraft = { text: '', mentions: [] }

export const draftFromContent = (content: string, nameOf: (userId: UUID) => string): MessageDraft =>
  parseContent(content).reduce<MessageDraft>((draft, part) => {
    if (part.type === 'text') {
      return { ...draft, text: draft.text + part.text }
    }

    const start = draft.text.length
    const text = `${draft.text}@${nameOf(part.userId)}`
    return { text, mentions: [...draft.mentions, { userId: part.userId, start, end: text.length }] }
  }, emptyDraft)

export const contentFromDraft = ({ text, mentions }: MessageDraft) => {
  let content = ''
  let position = 0

  for (const { userId, start, end } of mentions) {
    content += text.slice(position, start) + mentionToken(userId)
    position = end
  }

  return (content + text.slice(position)).trim()
}

/* 바뀐 구간 뒤의 멘션은 옮기고, 이름을 고친 멘션은 일반 글자로 되돌린다.
   같은 글자가 이어지면 바뀐 자리를 글자만으로 알 수 없으므로 커서 위치를 함께 쓴다 */
export const editDraft = (draft: MessageDraft, text: string, caret: number): MessageDraft => {
  const previous = draft.text
  const maxSuffix = Math.min(text.length - caret, previous.length)
  let suffix = 0
  while (
    suffix < maxSuffix &&
    previous[previous.length - 1 - suffix] === text[text.length - 1 - suffix]
  ) {
    suffix += 1
  }

  const maxPrefix = Math.min(previous.length, text.length) - suffix
  let prefix = 0
  while (prefix < maxPrefix && previous[prefix] === text[prefix]) {
    prefix += 1
  }

  const changedEnd = previous.length - suffix
  const offset = text.length - previous.length

  return {
    text,
    mentions: draft.mentions.flatMap((mention) => {
      if (mention.end <= prefix) {
        return [mention]
      }
      if (mention.start >= changedEnd) {
        return [{ ...mention, start: mention.start + offset, end: mention.end + offset }]
      }
      return []
    }),
  }
}

export const findMentionQuery = (draft: MessageDraft, caret: number): MentionQuery | null => {
  /* 이메일 주소처럼 영문이나 숫자 뒤에 붙은 @는 멘션으로 보지 않는다 */
  const match = /(?<![\w@])@([^\s@][^@\n]*)?$/.exec(draft.text.slice(0, caret))

  if (!match || draft.mentions.some(({ start }) => start === match.index)) {
    return null
  }

  return { start: match.index, end: caret, keyword: (match[1] ?? '').toLowerCase() }
}

export const insertMention = (
  draft: MessageDraft,
  query: MentionQuery,
  member: { userId: UUID; name: string },
): { draft: MessageDraft; caret: number } => {
  const label = `@${member.name}`
  const after = draft.text.slice(query.end)
  const inserted = after.startsWith(' ') ? label : `${label} `
  const text = draft.text.slice(0, query.start) + inserted + after
  const edited = editDraft(draft, text, query.start + inserted.length)
  const mention = { userId: member.userId, start: query.start, end: query.start + label.length }

  return {
    draft: {
      text,
      mentions: [...edited.mentions, mention].sort((a, b) => a.start - b.start),
    },
    caret: query.start + label.length + 1,
  }
}
