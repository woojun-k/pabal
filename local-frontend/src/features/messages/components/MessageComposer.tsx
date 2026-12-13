import type { FormEvent } from 'react'
import { AtSignIcon, PlusIcon, SmileIcon } from 'lucide-react'
import { IconButton } from '@/shared/components/IconButton'
import { apiContract } from '@/shared/constants/apiContract'
import {
  InputGroup,
  InputGroupAddon,
  InputGroupButton,
  InputGroupTextarea,
} from '@/shared/ui/input-group'

type MessageComposerProps = {
  content: string
  placeholder: string
  isEditing: boolean
  isSending: boolean
  onChange: (content: string) => void
  onSubmit: () => void
  onCancelEdit: () => void
}

export function MessageComposer({
  content,
  placeholder,
  isEditing,
  isSending,
  onChange,
  onSubmit,
  onCancelEdit,
}: MessageComposerProps) {
  const label = isEditing ? '메시지 수정' : placeholder
  const canSubmit = !isSending && content.trim().length > 0

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    onSubmit()
  }

  return (
    <form className="mx-auto w-full max-w-4xl shrink-0 px-4 pb-4" onSubmit={handleSubmit}>
      {/* InputGroup은 안에 비활성 버튼이 하나라도 있으면 전체를 흐리게 한다. 입력은 항상 가능하므로 되돌린다 */}
      <InputGroup className="bg-background! opacity-100!">
        <InputGroupTextarea
          className="max-h-36 min-h-10"
          rows={1}
          value={content}
          onChange={(event) => onChange(event.target.value)}
          placeholder={label}
          aria-label={label}
          maxLength={apiContract.message.contentMaxLength}
        />
        <InputGroupAddon align="block-end">
          <IconButton label="첨부 (준비 중)" size="icon-sm" disabled>
            <PlusIcon />
          </IconButton>
          <IconButton label="이모지 (준비 중)" size="icon-sm" disabled>
            <SmileIcon />
          </IconButton>
          <IconButton label="멘션 (준비 중)" size="icon-sm" disabled>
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
