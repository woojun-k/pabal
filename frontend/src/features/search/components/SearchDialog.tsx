import { useEffect, useEffectEvent, useId, useState, type ReactNode } from 'react'
import { SearchIcon } from 'lucide-react'
import { cn } from 'cn'
import { RoomTypeIcon } from '@/features/rooms/components/RoomTypeIcon'
import { roomDisplayName } from '@/features/rooms/roomName'
import { useRoomStore } from '@/features/rooms/roomStore'
import { useUser } from '@/features/users/userStore'
import { apiContract } from '@/shared/constants/apiContract'
import type { FoundMessageResponse, RoomResponse, UUID } from '@/shared/types/api'
import { Button } from '@/shared/ui/button'
import { Dialog, DialogContent, DialogTitle } from '@/shared/ui/dialog'
import { InputGroup, InputGroupAddon, InputGroupInput } from '@/shared/ui/input-group'
import { Spinner } from '@/shared/ui/spinner'
import { formatDateTime } from '@/shared/utils/dateTime'
import { searchByName } from '@/shared/utils/hangul'
import { unknownUserName } from '@/shared/utils/mentions'
import { useSearchStore } from '../searchStore'
import { useMessageSearch } from '../useMessageSearch'
import { HighlightedText } from './HighlightedText'

type SearchDialogProps = {
  enabled: boolean
  onOpenRoom: (roomId: UUID) => void
  onOpenMessage: (roomId: UUID, sequence: number) => void
}

export function SearchDialog({ enabled, onOpenRoom, onOpenMessage }: SearchDialogProps) {
  const { isOpen, roomId, openSearch, closeSearch } = useSearchStore()

  const handleShortcut = useEffectEvent((event: KeyboardEvent) => {
    /* 한글 입력 상태에서는 같은 자리의 글쇠가 ㅏ로 들어온다 */
    if (enabled && (event.metaKey || event.ctrlKey) && ['k', 'ㅏ'].includes(event.key.toLowerCase())) {
      event.preventDefault()
      openSearch()
    }
  })

  useEffect(() => {
    const listener = (event: KeyboardEvent) => handleShortcut(event)
    window.addEventListener('keydown', listener)
    return () => window.removeEventListener('keydown', listener)
  }, [])

  return (
    <Dialog open={enabled && isOpen} onOpenChange={(open) => !open && closeSearch()}>
      <DialogContent
        showCloseButton={false}
        className="top-[10vh] flex max-h-[80vh] translate-y-0 flex-col gap-3 sm:max-w-xl"
      >
        {/* 범위를 바꿔 열면 검색어를 비우고 새로 시작한다 */}
        <SearchPanel
          key={roomId}
          roomId={roomId}
          onOpenRoom={(selectedRoomId) => {
            closeSearch()
            onOpenRoom(selectedRoomId)
          }}
          onOpenMessage={(message) => {
            closeSearch()
            onOpenMessage(message.chatRoomId, message.sequence)
          }}
        />
      </DialogContent>
    </Dialog>
  )
}

type SearchPanelProps = {
  roomId: UUID | null
  onOpenRoom: (roomId: UUID) => void
  onOpenMessage: (message: FoundMessageResponse) => void
}

const optionId = (listId: string, index: number) => `${listId}-${index}`

function SearchPanel({ roomId, onOpenRoom, onOpenMessage }: SearchPanelProps) {
  const listId = useId()
  const rooms = useRoomStore((state) => state.rooms)
  const [text, setText] = useState('')
  const [activeIndex, setActiveIndex] = useState(0)
  const keyword = text.trim()
  const { messages, matchedKeyword, hasMore, isSearching, isLoadingMore, error, loadMore } = useMessageSearch(
    keyword,
    roomId,
  )

  const room = rooms.find((candidate) => candidate.roomId === roomId)
  const label = roomId ? `${room ? roomDisplayName(room) : '대화방'}에서 메시지 검색` : '대화방이나 메시지 검색'
  const foundRooms = roomId
    ? []
    : searchByName(rooms, roomDisplayName, keyword)
  const optionCount = foundRooms.length + messages.length

  const open = (index: number) => {
    if (index < foundRooms.length) {
      onOpenRoom(foundRooms[index].roomId)
    } else if (index < optionCount) {
      onOpenMessage(messages[index - foundRooms.length])
    }
  }

  const move = (step: number) => {
    if (optionCount === 0) {
      return
    }

    const next = (activeIndex + step + optionCount) % optionCount
    setActiveIndex(next)
    document.getElementById(optionId(listId, next))?.scrollIntoView({ block: 'nearest' })
  }

  const optionProps = (index: number) => ({
    id: optionId(listId, index),
    isActive: index === activeIndex,
    onHover: () => setActiveIndex(index),
    onSelect: () => open(index),
  })

  return (
    <>
      <DialogTitle className="sr-only">{label}</DialogTitle>
      <InputGroup className="shrink-0">
        <InputGroupAddon>
          <SearchIcon />
        </InputGroupAddon>
        <InputGroupInput
          autoFocus
          role="combobox"
          aria-label={label}
          aria-expanded={optionCount > 0}
          aria-controls={listId}
          aria-activedescendant={optionCount > 0 ? optionId(listId, activeIndex) : undefined}
          placeholder={label}
          maxLength={apiContract.search.keywordMaxLength}
          value={text}
          onChange={(event) => {
            setText(event.target.value)
            setActiveIndex(0)
          }}
          onKeyDown={(event) => {
            /* 한글을 조합하는 중의 Enter는 글자를 확정하는 입력이다 */
            if (event.nativeEvent.isComposing) {
              return
            }
            if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
              event.preventDefault()
              move(event.key === 'ArrowDown' ? 1 : -1)
            } else if (event.key === 'Enter') {
              event.preventDefault()
              open(activeIndex)
            }
          }}
        />
      </InputGroup>

      <div className="min-h-0 scrollbar-thin overflow-y-auto">
        <div id={listId} role="listbox" aria-label="검색 결과" className="flex flex-col gap-3">
          {foundRooms.length > 0 && (
            <ResultGroup label="대화방">
              {foundRooms.map((candidate, index) => (
                <ResultOption key={candidate.roomId} {...optionProps(index)}>
                  <RoomResult room={candidate} keyword={keyword} />
                </ResultOption>
              ))}
            </ResultGroup>
          )}
          {messages.length > 0 && (
            <ResultGroup label="메시지">
              {messages.map((message, index) => (
                <ResultOption key={message.messageId} {...optionProps(foundRooms.length + index)}>
                  <MessageResult
                    message={message}
                    keyword={matchedKeyword}
                    roomName={
                      roomId ? null : roomNameOf(rooms.find((candidate) => candidate.roomId === message.chatRoomId))
                    }
                  />
                </ResultOption>
              ))}
            </ResultGroup>
          )}
        </div>
        {hasMore && (
          <Button variant="ghost" className="mt-2 w-full" disabled={isLoadingMore} onClick={() => void loadMore()}>
            {isLoadingMore && <Spinner />}
            이전 메시지 더 보기
          </Button>
        )}
        <div role="status" className="text-center text-muted-foreground">
          {error ? (
            <p className="py-3 text-destructive">{error.message}</p>
          ) : isSearching ? (
            <p className="flex items-center justify-center gap-2 py-3">
              <Spinner aria-hidden="true" /> 메시지를 찾는 중
            </p>
          ) : (
            optionCount === 0 && (
              <p className="py-3">{keyword ? '맞는 결과가 없습니다.' : '찾을 내용을 입력하세요.'}</p>
            )
          )}
        </div>
      </div>
    </>
  )
}

const roomNameOf = (room: RoomResponse | undefined) => (room ? roomDisplayName(room) : '대화방')

function ResultGroup({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div role="group" aria-label={label}>
      <p aria-hidden="true" className="px-2 pb-1 text-xs font-medium text-muted-foreground">
        {label}
      </p>
      {children}
    </div>
  )
}

type ResultOptionProps = {
  id: string
  isActive: boolean
  onHover: () => void
  onSelect: () => void
  children: ReactNode
}

function ResultOption({ id, isActive, onHover, onSelect, children }: ResultOptionProps) {
  return (
    <div
      id={id}
      role="option"
      aria-selected={isActive}
      className={cn('cursor-pointer rounded-md px-2 py-1.5', isActive && 'bg-accent text-accent-foreground')}
      onMouseMove={onHover}
      /* 입력창이 focus를 잃지 않게 한다 */
      onMouseDown={(event) => event.preventDefault()}
      onClick={onSelect}
    >
      {children}
    </div>
  )
}

function RoomResult({ room, keyword }: { room: RoomResponse; keyword: string }) {
  return (
    <span className="flex items-center gap-2 [&_svg]:size-4 [&_svg]:shrink-0">
      <RoomTypeIcon type={room.type} />
      <span className="truncate">
        <HighlightedText text={roomDisplayName(room)} keyword={keyword} />
      </span>
    </span>
  )
}

type MessageResultProps = {
  message: FoundMessageResponse
  keyword: string
  /* 한 방에서만 찾을 때는 null */
  roomName: string | null
}

function MessageResult({ message, keyword, roomName }: MessageResultProps) {
  const sender = useUser(message.senderId)

  return (
    <>
      <span className="flex gap-2 text-xs text-muted-foreground">
        <span className="truncate">
          {roomName && `${roomName} · `}
          {sender?.name ?? unknownUserName}
        </span>
        <time dateTime={message.createdAt} className="ml-auto shrink-0">
          {formatDateTime(message.createdAt)}
        </time>
      </span>
      <span className="line-clamp-2 wrap-anywhere">
        <HighlightedText text={message.preview} keyword={keyword} />
      </span>
    </>
  )
}
