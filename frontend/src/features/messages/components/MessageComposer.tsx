import { useEffect, useId, useRef, useState } from 'react'
import type { FormEvent, KeyboardEvent } from 'react'
import { flushSync } from 'react-dom'
import { AtSignIcon, PlusIcon, ReplyIcon, SmileIcon, XIcon } from 'lucide-react'
import { IconButton } from '@/shared/components/IconButton'
import { apiContract } from '@/shared/constants/apiContract'
import type { RoomMemberResponse, UUID } from '@/shared/types/api'
import {
  InputGroup,
  InputGroupAddon,
  InputGroupButton,
  InputGroupTextarea,
} from '@/shared/ui/input-group'
import { addedEmojis, recordEmojiUsage } from '../emojiUsage'
import { contentFromDraft, editDraft, insertMention, type MessageDraft } from '../messageDraft'
import type { MessageView } from '../messageStore'
import { mentionOptionId, useMentionPicker } from '../useMentionPicker'
import { DraftHighlight } from './DraftHighlight'
import { EmojiPicker } from './EmojiPicker'
import { MentionList } from './MentionList'
import { ReplySummary } from './ReplyQuote'

type MessageComposerProps = {
  /* 멘션할 수 있는 멤버를 불러온다 */
  loadMembers: () => Promise<RoomMemberResponse[]>
  currentUserId: UUID | null
  draft: MessageDraft
  placeholder: string
  isEditing: boolean
  /* 답글을 쓰는 중이면 원문 */
  replyTo?: MessageView | null
  isSending: boolean
  /* 보내고 나면 입력창이 사라지는 화면에서, 보내는 동안 쓴 글을 잃지 않도록 입력을 막는다 */
  isReadOnly?: boolean
  onChange: (draft: MessageDraft) => void
  onSubmit: () => void
  onCancelEdit: () => void
  onCancelReply?: () => void
}

export function MessageComposer({
  loadMembers,
  currentUserId,
  draft,
  placeholder,
  isEditing,
  replyTo = null,
  isSending,
  isReadOnly = false,
  onChange,
  onSubmit,
  onCancelEdit,
  onCancelReply,
}: MessageComposerProps) {
  const label = isEditing ? '메시지 수정' : placeholder
  const listId = useId()
  const textareaRef = useRef<HTMLTextAreaElement>(null)
  const highlightRef = useRef<HTMLDivElement>(null)
  const [caret, setCaret] = useState(0)
  /* 멘션은 저장할 때 이름보다 길어지므로 실제로 보낼 본문으로 길이를 확인한다 */
  const contentLength = contentFromDraft(draft).length
  const canSubmit =
    !isSending && contentLength > 0 && contentLength <= apiContract.message.contentMaxLength

  /* 답글을 누른 뒤 바로 입력할 수 있게 한다 */
  const replyToId = replyTo?.messageId
  useEffect(() => {
    if (replyToId) {
      textareaRef.current?.focus()
    }
  }, [replyToId])

  const applyDraft = (next: MessageDraft, nextCaret: number) => {
    if (isReadOnly) {
      return
    }

    /* 새 글자가 입력창에 들어간 뒤에 커서를 옮긴다 */
    flushSync(() => {
      onChange(next)
      setCaret(nextCaret)
    })
    textareaRef.current?.focus()
    textareaRef.current?.setSelectionRange(nextCaret, nextCaret)
  }

  const mentionPicker = useMentionPicker({
    loadMembers,
    currentUserId,
    draft,
    caret,
    onPick: (query, member) => {
      const inserted = insertMention(draft, query, member)
      applyDraft(inserted.draft, inserted.caret)
    },
  })
  const isMentionListOpen = mentionPicker.candidates.length > 0

  /* 커서 자리에 넣고, 선택한 글자가 있으면 바꾼다 */
  const insertText = (toInserted: (before: string) => string) => {
    const { selectionStart, selectionEnd } = textareaRef.current ?? { selectionStart: 0, selectionEnd: 0 }
    const before = draft.text.slice(0, selectionStart)
    const inserted = toInserted(before)
    const nextCaret = selectionStart + inserted.length
    applyDraft(
      editDraft(draft, before + inserted + draft.text.slice(selectionEnd), nextCaret),
      nextCaret,
    )
  }

  const startMention = () => insertText((before) => (/[\w@]$/.test(before) ? ' @' : '@'))

  /* 휴대폰 키보드나 Win+.처럼 이모지 창을 거치지 않은 입력도 센다. 붙여넣기와 실행 취소는 고른 것이 아니므로 뺀다 */
  const recordTypedEmojis = (text: string, inputType: string) => {
    if (currentUserId && (inputType === 'insertText' || inputType === 'insertCompositionText')) {
      recordEmojiUsage(currentUserId, addedEmojis(draft.text, text))
    }
  }

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    onSubmit()
  }

  const handleKeyDown = (event: KeyboardEvent<HTMLTextAreaElement>) => {
    if (mentionPicker.handleKeyDown(event)) {
      return
    }

    if (event.key === 'Escape' && replyTo && !event.nativeEvent.isComposing) {
      event.preventDefault()
      onCancelReply?.()
      return
    }

    /* 한글을 조합하는 중의 Enter는 글자를 확정하는 키이므로 전송하지 않는다 */
    if (event.key !== 'Enter' || event.shiftKey || event.nativeEvent.isComposing) {
      return
    }

    event.preventDefault()

    if (canSubmit) {
      onSubmit()
    }
  }

  return (
    <form className="relative mx-auto w-full max-w-4xl shrink-0 px-4 pb-4" onSubmit={handleSubmit}>
      {isMentionListOpen && (
        <MentionList
          id={listId}
          members={mentionPicker.candidates}
          activeIndex={mentionPicker.activeIndex}
          onHover={mentionPicker.setActiveIndex}
          onPick={mentionPicker.pick}
        />
      )}
      {/* InputGroup은 안에 비활성 버튼이 하나라도 있으면 전체를 흐리게 한다. 입력은 항상 가능하므로 되돌린다 */}
      <InputGroup className="bg-background! opacity-100!">
        {replyTo && (
          <InputGroupAddon align="block-start" aria-label="답글 원문" className="border-b pb-1 text-xs font-normal">
            <ReplyIcon aria-hidden="true" className="size-3.5 shrink-0" />
            <ReplySummary message={replyTo} currentUserId={currentUserId} />
            <IconButton label="답글 취소" size="icon-sm" className="ml-auto shrink-0" onClick={onCancelReply}>
              <XIcon />
            </IconButton>
          </InputGroupAddon>
        )}
        <div className="relative w-full">
          <DraftHighlight ref={highlightRef} draft={draft} />
          <InputGroupTextarea
            ref={textareaRef}
            className="relative block max-h-36 min-h-10 scrollbar-thin scrollbar-gutter-stable"
            rows={1}
            value={draft.text}
            readOnly={isReadOnly}
            onChange={(event) => {
              const { value, selectionEnd } = event.target
              setCaret(selectionEnd)
              recordTypedEmojis(value, (event.nativeEvent as InputEvent).inputType)
              onChange(editDraft(draft, value, selectionEnd))
            }}
            onSelect={(event) => setCaret(event.currentTarget.selectionEnd)}
            onScroll={(event) => {
              if (highlightRef.current) {
                highlightRef.current.scrollTop = event.currentTarget.scrollTop
              }
            }}
            onKeyDown={handleKeyDown}
            placeholder={label}
            aria-label={label}
            aria-autocomplete="list"
            aria-controls={isMentionListOpen ? listId : undefined}
            aria-activedescendant={
              isMentionListOpen ? mentionOptionId(listId, mentionPicker.activeIndex) : undefined
            }
            maxLength={apiContract.message.contentMaxLength}
          />
        </div>
        <InputGroupAddon align="block-end">
          <IconButton label="첨부 (준비 중)" size="icon-sm" disabled>
            <PlusIcon />
          </IconButton>
          <EmojiPicker
            currentUserId={currentUserId}
            label="이모지"
            icon={<SmileIcon />}
            align="start"
            /* 버튼 바로 위의 입력 중인 글을 가리지 않게 입력창 높이만큼 더 올린다 */
            sideOffset={() => (textareaRef.current?.offsetHeight ?? 0) + 8}
            /* 닫힌 뒤 바로 이어서 입력할 수 있게 한다 */
            finalFocus={textareaRef}
            onPick={(emoji) => insertText(() => emoji)}
          />
          <IconButton label="멘션" size="icon-sm" onClick={startMention}>
            <AtSignIcon />
          </IconButton>
          <div className="ml-auto flex items-center gap-2">
            {isEditing && (
              <InputGroupButton size="sm" onClick={onCancelEdit}>
                취소
              </InputGroupButton>
            )}
            <InputGroupButton
              type="submit"
              variant="default"
              size="sm"
              disabled={!canSubmit}
            >
              {isEditing ? '저장' : '보내기'}
            </InputGroupButton>
          </div>
        </InputGroupAddon>
      </InputGroup>
    </form>
  )
}
