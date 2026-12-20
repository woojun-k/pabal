import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { useAuthStore } from '@/features/auth/authStore'
import { useUserStore } from '@/features/users/userStore'
import type { UUID } from '@/shared/types/api'
import { Button } from '@/shared/ui/button'
import { Field, FieldError, FieldGroup, FieldLabel } from '@/shared/ui/field'
import { Input } from '@/shared/ui/input'
import { isUuid } from '@/shared/utils/uuid'

type NewDirectFormProps = {
  onSubmit: (participantId: UUID) => void
}

const lookUpErrors = {
  missing: '사용자를 찾을 수 없습니다. ID를 확인하세요.',
  failed: '사용자를 확인하지 못했습니다. 잠시 뒤 다시 시도하세요.',
}

export function NewDirectForm({ onSubmit }: NewDirectFormProps) {
  const [value, setValue] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [isChecking, setIsChecking] = useState(false)
  const isOpenRef = useRef(false)

  useEffect(() => {
    isOpenRef.current = true
    return () => {
      isOpenRef.current = false
    }
  }, [])

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    const participantId = value.trim().toLowerCase()

    if (!isUuid(participantId)) {
      setError('사용자 ID는 UUID 형식이어야 합니다.')
      return
    }
    if (participantId === useAuthStore.getState().userId) {
      setError('자신에게는 메시지를 보낼 수 없습니다.')
      return
    }

    setError(null)
    setIsChecking(true)
    const result = await useUserStore.getState().lookUpUser(participantId)

    /* 확인하는 동안 입력란을 닫았으면 대화를 열지 않는다 */
    if (!isOpenRef.current) {
      return
    }
    setIsChecking(false)

    if (result === 'found') {
      onSubmit(participantId)
    } else {
      setError(lookUpErrors[result])
    }
  }

  return (
    <form className="px-2 pb-2" onSubmit={(event) => void handleSubmit(event)}>
      <FieldGroup className="gap-2">
        <Field data-invalid={error !== null}>
          <FieldLabel htmlFor="participant-id" className="sr-only">
            상대방 사용자 ID
          </FieldLabel>
          <Input
            id="participant-id"
            value={value}
            onChange={(event) => {
              setValue(event.target.value)
              setError(null)
            }}
            placeholder="Participant UUID"
            spellCheck={false}
            readOnly={isChecking}
            aria-invalid={error !== null}
            aria-describedby={error ? 'participant-id-error' : undefined}
          />
          {error && <FieldError id="participant-id-error">{error}</FieldError>}
        </Field>
        <Button type="submit" size="sm" disabled={isChecking}>
          {isChecking ? '확인 중' : '대화 열기'}
        </Button>
      </FieldGroup>
    </form>
  )
}
