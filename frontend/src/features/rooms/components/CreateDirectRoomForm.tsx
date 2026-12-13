import { useState } from 'react'
import type { FormEvent } from 'react'
import { notify } from '@/features/notifications/notifications'
import type { UUID } from '@/shared/types/api'
import { Button } from '@/shared/ui/button'
import { Field, FieldGroup, FieldLabel } from '@/shared/ui/field'
import { Input } from '@/shared/ui/input'
import { isUuid } from '@/shared/utils/uuid'
import { useRoomStore } from '../roomStore'

type CreateDirectRoomFormProps = {
  onCreated: (roomId: UUID) => void
}

export function CreateDirectRoomForm({ onCreated }: CreateDirectRoomFormProps) {
  const isMutating = useRoomStore((state) => state.isMutating)
  const createDirectRoom = useRoomStore((state) => state.createDirectRoom)
  const [participantId, setParticipantId] = useState('')

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()

    if (!isUuid(participantId)) {
      notify({
        kind: 'warning',
        title: '잘못된 사용자 ID',
        message: '로컬 개발에서는 UUID 값을 입력하세요.',
      })
      return
    }

    const roomId = await createDirectRoom({ participantId })

    if (roomId) {
      onCreated(roomId)
      notify({ kind: 'success', title: '대화방이 준비되었습니다', message: roomId })
    }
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
            value={participantId}
            onChange={(event) => setParticipantId(event.target.value)}
            placeholder="Participant UUID"
            spellCheck={false}
          />
        </Field>
        <Button type="submit" size="sm" disabled={isMutating}>
          만들기
        </Button>
      </FieldGroup>
    </form>
  )
}
