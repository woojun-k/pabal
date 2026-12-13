import { emojiKey } from './emojiUsage'

export type Emoji = { value: string; name: string; keywords: string[] }
export type EmojiGroup = { label: string; emojis: Emoji[] }

/* emojibase의 분류 번호와 화면 이름. 피부색 같은 구성 요소(2)는 혼자 쓰지 않으므로 뺀다 */
const categories = [
  { group: 0, label: '표정' },
  { group: 1, label: '사람' },
  { group: 3, label: '동물과 자연' },
  { group: 4, label: '음식' },
  { group: 5, label: '여행과 장소' },
  { group: 6, label: '활동' },
  { group: 7, label: '사물' },
  { group: 8, label: '기호' },
  { group: 9, label: '깃발' },
]

/* 더 새로운 이모지는 아직 글꼴이 없는 기기가 많아 네모로 보인다 */
const maxEmojiVersion = 15

const maxSearchResults = 80

const maxFrequentEmojis = 24

const load = async (): Promise<EmojiGroup[]> => {
  const { default: data } = await import('emojibase-data/ko/data.json')
  const usable = data.filter(({ version }) => version <= maxEmojiVersion)
  const toEmoji = ({ emoji, label, tags }: (typeof data)[number]): Emoji => ({
    value: emoji,
    name: label,
    keywords: [label, ...(tags ?? [])].map((keyword) => keyword.toLowerCase()),
  })

  return categories.map(({ group, label }) => ({
    label,
    emojis: usable.filter((item) => item.group === group).map(toEmoji),
  }))
}

/* 아직 쓴 이모지가 없으면 null */
export const frequentEmojiGroup = (categories: EmojiGroup[], mostUsed: string[]): EmojiGroup | null => {
  const byValue = new Map(
    categories.flatMap(({ emojis }) => emojis).map((emoji) => [emojiKey(emoji.value), emoji]),
  )
  const emojis = mostUsed.flatMap((value) => byValue.get(value) ?? []).slice(0, maxFrequentEmojis)

  return emojis.length > 0 ? { label: '자주 쓰는 이모지', emojis } : null
}

let loaded: Promise<EmojiGroup[]> | null = null

/* 데이터가 커서 이모지 창을 처음 열 때 한 번만 불러온다 */
export const loadEmojiGroups = () => {
  loaded ??= load().catch((error: unknown) => {
    loaded = null
    throw error
  })
  return loaded
}

/* 검색어와 똑같은 이름, 검색어로 시작하는 이름, 검색어가 들어간 이름 순서로 보여준다.
   같은 순위에서는 groups의 앞에 있는 이모지가 먼저 나온다 */
const matchRank = (emoji: Emoji, query: string) => {
  if (emoji.keywords.includes(query)) {
    return 0
  }
  if (emoji.keywords.some((keyword) => keyword.startsWith(query))) {
    return 1
  }
  return emoji.keywords.some((keyword) => keyword.includes(query)) ? 2 : null
}

export const searchEmojis = (groups: EmojiGroup[], text: string): Emoji[] => {
  const query = text.trim().toLowerCase()
  /* 자주 쓰는 이모지는 분류에도 있으므로 하나만 남긴다. 먼저 나온 순서가 유지된다 */
  const unique = new Map(groups.flatMap(({ emojis }) => emojis).map((emoji) => [emoji.value, emoji]))

  return [...unique.values()]
    .flatMap((emoji) => {
      const rank = matchRank(emoji, query)
      return rank === null ? [] : [{ emoji, rank }]
    })
    .sort((a, b) => a.rank - b.rank)
    .slice(0, maxSearchResults)
    .map(({ emoji }) => emoji)
}
