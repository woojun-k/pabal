import type { UUID } from '@/shared/types/api'

type Usage = { count: number; lastUsedAt: number }

export type EmojiUsage = Record<string, Usage>

/* 이 브라우저에만 남는 편의 기록이다. 한 브라우저를 여러 계정이 써도 섞이지 않게 사용자별로 나눈다 */
const storageKey = (userId: UUID) => `pabal.emoji-usage.${userId}`

const isUsage = (value: unknown): value is Usage =>
  typeof value === 'object' &&
  value !== null &&
  'count' in value &&
  typeof value.count === 'number' &&
  'lastUsedAt' in value &&
  typeof value.lastUsedAt === 'number'

/* 글자 뒤에 붙어 이모지 모양을 정하는 문자와 피부색을 뗀다. 입력 방법에 따라 달라도 같은 이모지로 센다 */
export const emojiKey = (emoji: string) => emoji.replace(/\uFE0F|[\u{1F3FB}-\u{1F3FF}]/gu, '')

const emojiPattern = /\p{Emoji_Presentation}|\uFE0F/u

const graphemes = new Intl.Segmenter('ko', { granularity: 'grapheme' })

const countEmojis = (text: string) => {
  const counts = new Map<string, number>()
  for (const { segment } of graphemes.segment(text)) {
    if (emojiPattern.test(segment)) {
      const key = emojiKey(segment)
      counts.set(key, (counts.get(key) ?? 0) + 1)
    }
  }
  return counts
}

/* 새로 늘어난 이모지. 조합 중에는 같은 글자가 여러 번 전달되므로 입력한 글자 대신 앞뒤 글을 비교한다 */
export const addedEmojis = (previous: string, next: string) => {
  if (!emojiPattern.test(next)) {
    return []
  }

  const before = countEmojis(previous)
  return [...countEmojis(next)].flatMap(([key, count]) =>
    Array<string>(Math.max(0, count - (before.get(key) ?? 0))).fill(key),
  )
}

/* 저장소를 쓸 수 없거나 값이 깨졌으면 기록이 없는 것으로 본다 */
export const loadEmojiUsage = (userId: UUID): EmojiUsage => {
  try {
    const parsed: unknown = JSON.parse(localStorage.getItem(storageKey(userId)) ?? '{}')
    return Object.fromEntries(
      Object.entries(parsed ?? {})
        .filter((entry): entry is [string, Usage] => isUsage(entry[1]))
        .map(([emoji, usage]) => [emojiKey(emoji), usage]),
    )
  } catch {
    return {}
  }
}

export const recordEmojiUsage = (userId: UUID, emojis: string[]) => {
  if (emojis.length === 0) {
    return
  }

  /* 다른 탭에서 쓴 기록을 덮어쓰지 않도록 저장 직전에 다시 읽는다 */
  const usage = loadEmojiUsage(userId)
  for (const key of emojis.map(emojiKey)) {
    usage[key] = { count: (usage[key]?.count ?? 0) + 1, lastUsedAt: Date.now() }
  }

  try {
    localStorage.setItem(storageKey(userId), JSON.stringify(usage))
  } catch {
    /* 기록하지 못해도 이모지 입력은 계속할 수 있다 */
  }
}

/* 많이 쓴 순서, 횟수가 같으면 최근에 쓴 순서 */
export const mostUsedEmojis = (usage: EmojiUsage) =>
  Object.entries(usage)
    .sort(([, a], [, b]) => b.count - a.count || b.lastUsedAt - a.lastUsedAt)
    .map(([emoji]) => emoji)
