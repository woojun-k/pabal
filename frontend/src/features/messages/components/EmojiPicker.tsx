import { useEffect, useState } from 'react'
import type { ComponentProps, ReactNode } from 'react'
import { PlusIcon, SearchIcon } from 'lucide-react'
import { IconButton } from '@/shared/components/IconButton'
import type { UUID } from '@/shared/types/api'
import { Button } from '@/shared/ui/button'
import { InputGroup, InputGroupAddon, InputGroupInput } from '@/shared/ui/input-group'
import { Popover, PopoverContent, PopoverTrigger } from '@/shared/ui/popover'
import { Spinner } from '@/shared/ui/spinner'
import { frequentEmojiGroup, loadEmojiGroups, searchEmojis, type EmojiGroup } from '../emojis'
import { loadEmojiUsage, mostUsedEmojis, recordEmojiUsage } from '../emojiUsage'

type EmojiPickerProps = Pick<
  ComponentProps<typeof PopoverContent>,
  'align' | 'sideOffset' | 'finalFocus'
> & {
  currentUserId: UUID | null
  label: string
  icon: ReactNode
  /* 있으면 이것만 먼저 보여주고, 전체 목록은 더보기로 연다 */
  quickEmojis?: { value: string; name: string }[]
  onPick: (emoji: string) => void
}

export function EmojiPicker({
  currentUserId,
  label,
  icon,
  quickEmojis,
  onPick,
  ...contentProps
}: EmojiPickerProps) {
  const [isOpen, setIsOpen] = useState(false)
  const [isExpanded, setIsExpanded] = useState(false)

  const pick = (emoji: string) => {
    if (currentUserId) {
      recordEmojiUsage(currentUserId, [emoji])
    }
    setIsOpen(false)
    onPick(emoji)
  }

  return (
    <Popover
      open={isOpen}
      onOpenChange={(nextOpen) => {
        setIsOpen(nextOpen)
        if (nextOpen) {
          setIsExpanded(false)
        }
      }}
    >
      <PopoverTrigger
        render={
          <IconButton label={label} size="icon-sm">
            {icon}
          </IconButton>
        }
      />
      <PopoverContent
        side="top"
        aria-label="이모지 선택"
        className={quickEmojis && !isExpanded ? 'w-fit p-1' : 'w-80 max-w-[calc(100vw-2rem)]'}
        {...contentProps}
      >
        {quickEmojis && !isExpanded ? (
          <div className="flex gap-0.5">
            {quickEmojis.map(({ value, name }) => (
              <Button
                key={value}
                variant="ghost"
                size="icon"
                className="text-xl"
                aria-label={name}
                title={name}
                onClick={() => pick(value)}
              >
                {value}
              </Button>
            ))}
            <IconButton label="다른 이모지" onClick={() => setIsExpanded(true)}>
              <PlusIcon />
            </IconButton>
          </div>
        ) : (
          <EmojiBrowser currentUserId={currentUserId} onPick={pick} />
        )}
      </PopoverContent>
    </Popover>
  )
}

type EmojiBrowserProps = Pick<EmojiPickerProps, 'currentUserId' | 'onPick'>

function EmojiBrowser({ currentUserId, onPick }: EmojiBrowserProps) {
  const [categories, setCategories] = useState<EmojiGroup[]>([])
  const [mostUsed] = useState(() =>
    currentUserId ? mostUsedEmojis(loadEmojiUsage(currentUserId)) : [],
  )
  const [hasFailed, setHasFailed] = useState(false)
  const [groupIndex, setGroupIndex] = useState(0)
  const [query, setQuery] = useState('')
  const frequent = frequentEmojiGroup(categories, mostUsed)
  const groups = frequent ? [frequent, ...categories] : categories
  const isSearching = query.trim() !== ''
  const label = isSearching ? '검색 결과' : groups[groupIndex]?.label
  const emojis = isSearching ? searchEmojis(groups, query) : (groups[groupIndex]?.emojis ?? [])

  useEffect(() => {
    loadEmojiGroups().then(setCategories, () => setHasFailed(true))
  }, [])

  return (
    <>
      <InputGroup>
        <InputGroupAddon>
          <SearchIcon />
        </InputGroupAddon>
        <InputGroupInput
          autoFocus
          value={query}
          onChange={(event) => setQuery(event.target.value)}
          onKeyDown={(event) => {
            if (event.key === 'Enter' && !event.nativeEvent.isComposing && isSearching && emojis[0]) {
              event.preventDefault()
              onPick(emojis[0].value)
            }
          }}
          placeholder="이모지 검색"
          aria-label="이모지 검색"
        />
      </InputGroup>

      {categories.length === 0 ? (
        <p className="flex h-64 items-center justify-center text-muted-foreground">
          {hasFailed ? '이모지를 불러오지 못했습니다. 창을 닫고 다시 열어 주세요.' : <Spinner />}
        </p>
      ) : (
        <>
          {!isSearching && (
            <div role="group" aria-label="이모지 분류" className="flex justify-between">
              {groups.map((group, index) => (
                <Button
                  key={group.label}
                  variant={index === groupIndex ? 'secondary' : 'ghost'}
                  size="icon-sm"
                  className="text-base"
                  aria-label={group.label}
                  aria-pressed={index === groupIndex}
                  title={group.label}
                  onClick={() => setGroupIndex(index)}
                >
                  {group === frequent ? '🕘' : group.emojis[0].value}
                </Button>
              ))}
            </div>
          )}
          {/* 분류나 검색어가 바뀌면 처음부터 보여준다 */}
          <section
            key={isSearching ? query : groupIndex}
            aria-label={label}
            className="h-56 scrollbar-thin overflow-y-auto"
          >
            <h3 className="px-1 pb-1 text-xs font-medium text-muted-foreground">{label}</h3>
            {emojis.length === 0 && (
              <p className="px-1 py-6 text-center text-muted-foreground">맞는 이모지가 없습니다.</p>
            )}
            <div className="grid grid-cols-8">
              {emojis.map(({ value, name }, index) => (
                <Button
                  key={value}
                  /* 검색창에서 Enter를 누르면 들어갈 이모지를 표시한다 */
                  variant={isSearching && index === 0 ? 'secondary' : 'ghost'}
                  size="icon"
                  className="text-xl"
                  aria-label={name}
                  title={name}
                  onClick={() => onPick(value)}
                >
                  {value}
                </Button>
              ))}
            </div>
          </section>
        </>
      )}
    </>
  )
}
