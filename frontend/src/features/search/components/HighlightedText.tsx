type HighlightedTextProps = {
  text: string
  keyword: string
}

const escapeRegExp = (value: string) => value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')

export function HighlightedText({ text, keyword }: HighlightedTextProps) {
  if (!keyword) {
    return text
  }

  /* split은 캡처한 검색어를 홀수 자리에 넣는다 */
  return text.split(new RegExp(`(${escapeRegExp(keyword)})`, 'gi')).map((part, index) =>
    index % 2 === 1 ? (
      <mark key={index} className="rounded-xs bg-primary/20 text-inherit">
        {part}
      </mark>
    ) : (
      part
    ),
  )
}
