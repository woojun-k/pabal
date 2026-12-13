import { useState } from 'react'
import type { FormEvent } from 'react'
import { DetailList } from '@/shared/components/DetailList'
import { env } from '@/shared/config/env'
import { getJwtExpiration, isJwtExpired } from '@/shared/security/jwt'
import { displayRole, roleOptions } from '@/shared/security/roles'
import { Alert, AlertDescription } from '@/shared/ui/alert'
import { Badge } from '@/shared/ui/badge'
import { Button } from '@/shared/ui/button'
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from '@/shared/ui/card'
import { Field, FieldDescription, FieldGroup, FieldLabel } from '@/shared/ui/field'
import { Input } from '@/shared/ui/input'
import { InputGroup, InputGroupAddon, InputGroupButton, InputGroupInput } from '@/shared/ui/input-group'
import { Select, SelectContent, SelectGroup, SelectItem, SelectTrigger, SelectValue } from '@/shared/ui/select'
import { Spinner } from '@/shared/ui/spinner'
import { formatDateTime } from '@/shared/utils/dateTime'
import { createUuid, isUuid } from '@/shared/utils/uuid'
import { useAuthStore } from '../authStore'

const describeExpiration = (accessToken: string | null) => {
  const expiration = accessToken ? getJwtExpiration(accessToken) : null

  if (!accessToken || !expiration) {
    return '-'
  }

  return `${formatDateTime(expiration.toISOString())}${isJwtExpired(accessToken) ? ' (expired)' : ''}`
}

export function DevAuthPanel() {
  const {
    accessToken,
    userId: activeUserId,
    tenantId: activeTenantId,
    roles,
    isIssuingToken,
    error,
    createDevTenant,
    issueDevToken,
    clearSession,
  } = useAuthStore()
  const [userId, setUserId] = useState(() => activeUserId ?? createUuid())
  const [tenantId, setTenantId] = useState(
    () => activeTenantId ?? (env.backendMode === 'mock' ? createUuid() : ''),
  )
  const [name, setName] = useState('')
  const [profileImageUrl, setProfileImageUrl] = useState('')
  const [role, setRole] = useState(roles[0] ?? '')
  const isUserIdValid = isUuid(userId)
  const isTenantIdValid = isUuid(tenantId)
  const canSubmit = isUserIdValid && isTenantIdValid && !isIssuingToken

  const handleCreateTenant = async () => {
    const createdTenantId = await createDevTenant()

    if (createdTenantId) {
      setTenantId(createdTenantId)
    }
  }

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()

    if (canSubmit) {
      await issueDevToken(userId, tenantId, role ? [role] : [], {
        name: name.trim() || `Local ${userId.slice(-4)}`,
        profileImageUrl: profileImageUrl.trim() || null,
      })
    }
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle>
          <h2>로컬 인증</h2>
        </CardTitle>
        <CardDescription>개발용 토큰을 발급해 메시지 기능을 사용합니다.</CardDescription>
        <CardAction>
          <Badge variant={accessToken ? 'default' : 'secondary'}>
            {accessToken ? 'Token ready' : 'No token'}
          </Badge>
        </CardAction>
      </CardHeader>
      <CardContent className="flex flex-col gap-6">
        <form onSubmit={handleSubmit}>
          <FieldGroup>
            <Field data-invalid={!isUserIdValid}>
              <FieldLabel htmlFor="user-id">User ID</FieldLabel>
              <Input
                id="user-id"
                value={userId}
                onChange={(event) => setUserId(event.target.value)}
                aria-invalid={!isUserIdValid}
                spellCheck={false}
              />
            </Field>
            <Field data-invalid={tenantId !== '' && !isTenantIdValid}>
              <FieldLabel htmlFor="tenant-id">Tenant ID</FieldLabel>
              <InputGroup>
                <InputGroupInput
                  id="tenant-id"
                  value={tenantId}
                  onChange={(event) => setTenantId(event.target.value)}
                  aria-invalid={tenantId !== '' && !isTenantIdValid}
                  spellCheck={false}
                />
                <InputGroupAddon align="inline-end">
                  <InputGroupButton onClick={() => void handleCreateTenant()}>새 tenant</InputGroupButton>
                </InputGroupAddon>
              </InputGroup>
              <FieldDescription>백엔드에 있는 tenant여야 합니다. 없으면 새로 만드세요.</FieldDescription>
            </Field>
            <Field>
              <FieldLabel htmlFor="user-name">이름</FieldLabel>
              <Input
                id="user-name"
                value={name}
                onChange={(event) => setName(event.target.value)}
                placeholder={`Local ${userId.slice(-4)}`}
                maxLength={100}
              />
            </Field>
            <Field>
              <FieldLabel htmlFor="profile-image-url">프로필 이미지 URL (선택)</FieldLabel>
              <Input
                id="profile-image-url"
                type="url"
                value={profileImageUrl}
                onChange={(event) => setProfileImageUrl(event.target.value)}
                placeholder="https://"
                maxLength={2048}
              />
              <FieldDescription>이름과 이미지는 처음 쓰는 User ID일 때만 저장됩니다.</FieldDescription>
            </Field>
            <Field>
              <FieldLabel htmlFor="role">Local test role</FieldLabel>
              <Select items={roleOptions} value={role} onValueChange={(value) => setRole(value ?? '')}>
                <SelectTrigger id="role">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectGroup>
                    {roleOptions.map((option) => (
                      <SelectItem key={option.value} value={option.value}>
                        {option.label}
                      </SelectItem>
                    ))}
                  </SelectGroup>
                </SelectContent>
              </Select>
            </Field>
            <Field orientation="horizontal">
              <Button type="submit" disabled={!canSubmit}>
                {isIssuingToken && <Spinner data-icon="inline-start" />}
                Issue local token
              </Button>
              <Button variant="outline" onClick={clearSession}>
                Clear
              </Button>
            </Field>
          </FieldGroup>
        </form>

        {error && (
          <Alert variant="destructive">
            <AlertDescription>{error.message}</AlertDescription>
          </Alert>
        )}

        <DetailList
          items={[
            { label: 'Backend', value: env.backendMode },
            { label: 'API', value: env.apiBaseUrl || 'same-origin' },
            { label: 'WS', value: env.wsUrl },
            { label: 'Auth header', value: accessToken ? 'Authorization: Bearer <token>' : '-' },
            { label: 'Local role', value: displayRole(roles) },
            { label: 'Token expires', value: describeExpiration(accessToken) },
          ]}
        />
      </CardContent>
    </Card>
  )
}
