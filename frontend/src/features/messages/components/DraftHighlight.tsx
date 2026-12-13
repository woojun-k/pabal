import type { Ref } from 'react'
import type { MessageDraft } from '../messageDraft'

type DraftHighlightProps = {
  ref: Ref<HTMLDivElement>
  draft: MessageDraft
}

/* textarea는 일부 글자만 꾸밀 수 없으므로, 같은 글자를 투명하게 뒤에 깔고 멘션 구간에만 배경을 칠한다.
   글자 위치가 textarea와 어긋나지 않도록 여백이나 굵기는 바꾸지 않는다 */
export function DraftHighlight({ ref, draft }: DraftHighlightProps) {
  return (
    <div
      ref={ref}
      aria-hidden="true"
      className="pointer-events-none absolute inset-0 scrollbar-thin scrollbar-gutter-stable overflow-hidden px-2.5 py-2 text-base wrap-break-word whitespace-pre-wrap text-transparent md:text-sm"
    >
      {draft.mentions.map(({ userId, start, end }, index) => (
        <span key={`${userId}:${start}`}>
          {draft.text.slice(draft.mentions[index - 1]?.end ?? 0, start)}
          <mark className="rounded-sm bg-primary/20 text-transparent">{draft.text.slice(start, end)}</mark>
        </span>
      ))}
      {draft.text.slice(draft.mentions.at(-1)?.end ?? 0)}
      {/* 마지막 줄바꿈도 한 줄을 차지하게 한다 */}
      {'\u200b'}
    </div>
  )
}
