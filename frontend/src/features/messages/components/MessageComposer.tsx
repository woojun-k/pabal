import { useEffect, useId, useRef, useState } from 'react'
import type { DragEvent, FormEvent, ReactNode, RefObject } from 'react'
import { AtSignIcon, FileIcon, ImagePlusIcon, PaperclipIcon, ReplyIcon, SmileIcon, XIcon } from 'lucide-react'
import { IconButton } from '@/shared/components/IconButton'
import { apiContract } from '@/shared/constants/apiContract'
import type { RoomMemberResponse, UUID } from '@/shared/types/api'
import {
  InputGroup,
  InputGroupAddon,
  InputGroupButton,
} from '@/shared/ui/input-group'
import { Input } from '@/shared/ui/input'
import { addedEmojis, recordEmojiUsage } from '../emojiUsage'
import { formatFileSize } from '@/shared/utils/fileSize'
import { contentTextLength } from '@/shared/utils/mentions'
import type { MentionQuery } from '../editor/document'
import type { MessageView } from '../messageStore'
import type { DraftFile } from '../useDraftFiles'
import { imageAccept, isImageFile, useInlineImages } from '../useInlineImages'
import { mentionOptionId, useMentionPicker } from '../useMentionPicker'
import { EmojiPicker } from './EmojiPicker'
import { MentionList } from './MentionList'
import { MessageEditor, type MessageEditorHandle } from './MessageEditor'
import { ReplySummary } from './ReplyQuote'

type MessageComposerProps = {
  /* 아직 방이 없는 상대와의 대화면 null */
  chatRoomId: UUID | null
  /* 멘션할 수 있는 멤버를 불러온다 */
  loadMembers: () => Promise<RoomMemberResponse[]>
  currentUserId: UUID | null
  /* 입력창이 새로 시작할 내용 */
  source: { content: string }
  /* 지금까지 쓴 내용 */
  content: string
  files: DraftFile[]
  placeholder: string
  isEditing: boolean
  /* 답글을 쓰는 중이면 원문 */
  replyTo?: MessageView | null
  isSending: boolean
  /* 보내고 나면 입력창이 사라지는 화면에서, 보내는 동안 쓴 글을 잃지 않도록 입력을 막는다 */
  isReadOnly?: boolean
  onChange: (content: string) => void
  onAddFiles: (files: File[]) => void
  onRemoveFile: (id: string) => void
  onSubmit: () => void
  onCancelEdit: () => void
  onCancelReply?: () => void
}

export function MessageComposer({
  chatRoomId,
  loadMembers,
  currentUserId,
  source,
  content,
  files,
  placeholder,
  isEditing,
  replyTo = null,
  isSending,
  isReadOnly = false,
  onChange,
  onAddFiles,
  onRemoveFile,
  onSubmit,
  onCancelEdit,
  onCancelReply,
}: MessageComposerProps) {
  const label = isEditing ? '메시지 수정' : placeholder
  const listId = useId()
  const editorRef = useRef<MessageEditorHandle>(null)
  const imageInputRef = useRef<HTMLInputElement>(null)
  const fileInputRef = useRef<HTMLInputElement>(null)
  const [mentionQuery, setMentionQuery] = useState<MentionQuery | null>(null)
  const [hasPendingImage, setHasPendingImage] = useState(false)
  const { isReading, addImages } = useInlineImages(source, (images) => editorRef.current?.insertImages(images))
  const textLength = contentTextLength(content)
  const isTooLong = textLength > apiContract.message.contentMaxLength
  const canSubmit =
    !isSending &&
    !isReading &&
    !hasPendingImage &&
    files.every(({ uploaded }) => uploaded) &&
    (content !== '' || files.length > 0) &&
    !isTooLong
  /* 보낸 메시지를 수정할 때는 본문만 바꿀 수 있다 */
  const canAttachFiles = !isEditing && !isReadOnly

  /* 답글을 누른 뒤 바로 입력할 수 있게 한다 */
  const replyToId = replyTo?.messageId
  useEffect(() => {
    if (replyToId) {
      editorRef.current?.focus()
    }
  }, [replyToId])

  const mentionPicker = useMentionPicker({
    loadMembers,
    currentUserId,
    query: mentionQuery,
    onPick: (query, member) => editorRef.current?.insertMention(query, member),
  })
  const isMentionListOpen = mentionPicker.candidates.length > 0

  const startMention = () =>
    editorRef.current?.insertText((before) => (/[\w@]$/.test(before) ? ' @' : '@'))

  /* 휴대폰 키보드나 Win+.처럼 이모지 창을 거치지 않은 입력도 센다 */
  const recordTypedEmojis = (previous: string, next: string) => {
    if (currentUserId) {
      recordEmojiUsage(currentUserId, addedEmojis(previous, next))
    }
  }

  /* 사진은 글 사이에 넣고, 나머지는 첨부한다 */
  const addPastedOrDropped = (added: File[]) => {
    const others = added.filter((file) => !isImageFile(file))

    if (!isReadOnly) {
      void addImages(added.filter(isImageFile))
    }
    if (canAttachFiles && others.length > 0) {
      onAddFiles(others)
    }
  }

  /* 입력창 밖에 놓은 파일. 막지 않으면 브라우저가 이 화면 대신 그 파일을 연다 */
  const handleDrop = (event: DragEvent<HTMLFormElement>) => {
    const dropped = [...event.dataTransfer.files]

    if (dropped.length > 0 && !event.isDefaultPrevented()) {
      event.preventDefault()
      addPastedOrDropped(dropped)
    }
  }

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    onSubmit()
  }

  const handleKeyDown = (event: KeyboardEvent) => {
    /* 한글을 조합하는 중의 Enter는 글자를 확정하는 키이므로 전송하지 않는다 */
    if (event.isComposing) {
      return false
    }
    if (mentionPicker.handleKeyDown(event)) {
      return true
    }
    if (event.key === 'Escape' && replyTo) {
      onCancelReply?.()
      return true
    }
    if (event.key !== 'Enter' || event.shiftKey) {
      return false
    }

    if (canSubmit) {
      onSubmit()
    }
    return true
  }

  return (
    <form
      className="relative mx-auto w-full max-w-4xl shrink-0 px-4 pb-4"
      onSubmit={handleSubmit}
      onDragOver={(event) => {
        if (event.dataTransfer.types.includes('Files')) {
          event.preventDefault()
        }
      }}
      onDrop={handleDrop}
    >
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
        {files.length > 0 && (
          <InputGroupAddon
            align="block-start"
            aria-label="첨부할 파일"
            className="max-h-32 scrollbar-thin flex-wrap overflow-y-auto"
          >
            {files.map(({ id, name, size, progress, uploaded }) => (
              <div
                key={id}
                className="flex max-w-64 min-w-0 items-center gap-1.5 rounded-lg border py-0.5 pr-0.5 pl-2 text-xs font-normal"
              >
                <FileIcon aria-hidden="true" className="size-3.5 shrink-0" />
                <span className="truncate text-foreground">{name}</span>
                <span className="shrink-0">
                  {uploaded ? formatFileSize(size) : `${Math.round(progress * 100)}%`}
                </span>
                <IconButton
                  label={`${name} 빼기`}
                  size="icon-xs"
                  className="shrink-0"
                  disabled={isReadOnly}
                  onClick={() => onRemoveFile(id)}
                >
                  <XIcon />
                </IconButton>
              </div>
            ))}
          </InputGroupAddon>
        )}
        <MessageEditor
          ref={editorRef}
          chatRoomId={chatRoomId}
          source={source}
          label={label}
          isReadOnly={isReadOnly}
          listId={isMentionListOpen ? listId : null}
          activeOptionId={isMentionListOpen ? mentionOptionId(listId, mentionPicker.activeIndex) : null}
          onChange={(snapshot) => {
            setHasPendingImage(snapshot.hasPendingImage)
            onChange(snapshot.content)
          }}
          onMentionQueryChange={setMentionQuery}
          onTypeText={recordTypedEmojis}
          onKeyDown={handleKeyDown}
          onAddFiles={addPastedOrDropped}
        />
        {isTooLong && (
          <p role="alert" className="w-full px-2.5 text-xs text-destructive">
            {apiContract.message.contentMaxLength.toLocaleString()}자까지 보낼 수 있습니다. 지금은{' '}
            {textLength.toLocaleString()}자입니다.
          </p>
        )}
        <InputGroupAddon align="block-end">
          <FileButton
            inputRef={imageInputRef}
            label="사진 넣기"
            icon={<ImagePlusIcon />}
            accept={imageAccept}
            disabled={isReadOnly}
            onSelect={(selected) => void addImages(selected)}
          />
          <FileButton
            inputRef={fileInputRef}
            label="파일 첨부"
            icon={<PaperclipIcon />}
            disabled={!canAttachFiles}
            onSelect={onAddFiles}
          />
          <EmojiPicker
            currentUserId={currentUserId}
            label="이모지"
            icon={<SmileIcon />}
            align="start"
            /* 버튼 바로 위의 입력 중인 글을 가리지 않게 입력창 높이만큼 더 올린다 */
            sideOffset={() => (editorRef.current?.element()?.offsetHeight ?? 0) + 8}
            /* 닫힌 뒤 바로 이어서 입력할 수 있게 한다 */
            finalFocus={() => editorRef.current?.element() ?? true}
            onPick={(emoji) => editorRef.current?.insertText(() => emoji)}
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

type FileButtonProps = {
  inputRef: RefObject<HTMLInputElement | null>
  label: string
  icon: ReactNode
  accept?: string
  disabled: boolean
  onSelect: (files: File[]) => void
}

function FileButton({ inputRef, label, icon, accept, disabled, onSelect }: FileButtonProps) {
  return (
    <>
      <Input
        ref={inputRef}
        type="file"
        accept={accept}
        multiple
        hidden
        aria-label={`${label} 파일 선택`}
        onChange={(event) => {
          onSelect([...(event.target.files ?? [])])
          /* 같은 파일을 뺐다가 다시 골라도 change가 일어나게 한다 */
          event.target.value = ''
        }}
      />
      <IconButton label={label} size="icon-sm" disabled={disabled} onClick={() => inputRef.current?.click()}>
        {icon}
      </IconButton>
    </>
  )
}
