import { useState } from 'react'
import type { FormEvent } from 'react'
import { notify } from '@/features/notifications/notifications'
import type { UUID } from '@/shared/types/api'
import { Button } from '@/shared/ui/button'
import { Field, FieldGroup, FieldLabel } from '@/shared/ui/field'
import { Input } from '@/shared/ui/input'
import { isUuid } from '@/shared/utils/uuid'

type NewDirectFormProps = {
  onSubmit: (participantId: UUID) => void
}

export function NewDirectForm({ onSubmit }: NewDirectFormProps) {
  const [value, setValue] = useState('')

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    const participantId = value.trim().toLowerCase()

    if (!isUuid(participantId)) {
      notify({
        kind: 'warning',
        title: '잘못된 사용자 ID',
        message: '로컬 개발에서는 UUID 값을 입력하세요.',
      })
      return
    }

    onSubmit(participantId)
  }

  return (
    <form className="px-2 pb-2" onSubmit={handleSubmit}>
      <FieldGroup className="gap-2">
        <Field>
          <FieldLabel htmlFor="participant-id" className="sr-only">
            상대방 사용자 ID
          </FieldLabel>
          <Input
            id="participant-id"
            value={value}
            onChange={(event) => setValue(event.target.value)}
            placeholder="Participant UUID"
            spellCheck={false}
          />
        </Field>
        <Button type="submit" size="sm">
          대화 열기
        </Button>
      </FieldGroup>
    </form>
  )
}
