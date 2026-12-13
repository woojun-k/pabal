import { toApiError } from '../../shared/api/apiError'
import { httpClient } from '../../shared/api/httpClient'
import { apiPaths } from '../../shared/api/apiPaths'
import { createBearerAuthorization } from '../../shared/security/session'
import type { LocalTokenResponse, UUID } from '../../shared/types/api'

export type IssueLocalTokenParams = {
  userId: UUID
  tenantId: UUID
  scopes?: string[]
  roles?: string[]
}

export const issueLocalToken = async (params: IssueLocalTokenParams) => {
  const searchParams = new URLSearchParams()
  searchParams.set('userId', params.userId)
  searchParams.set('tenantId', params.tenantId)
  params.scopes?.forEach((scope) => searchParams.append('scope', scope))
  params.roles?.forEach((role) => searchParams.append('role', role))

  const response = await httpClient.get<LocalTokenResponse>(
    `${apiPaths.devToken()}?${searchParams.toString()}`,
  )

  return response.data
}

export const createLocalTenant = async (name: string) => {
  const response = await httpClient.post<{ tenantId: UUID }>(apiPaths.devTenants(), { name })
  return response.data.tenantId
}

export type LocalUserProfile = {
  name: string
  profileImageUrl: string | null
}

/* 토큰 발급은 user를 만들지 않는다. user가 없으면 채팅 API가 403을 반환하므로 처음 쓰는 ID면 만든다 */
export const ensureLocalUser = async (accessToken: string, profile: LocalUserProfile) => {
  const config = { headers: { Authorization: createBearerAuthorization(accessToken) } }

  try {
    await httpClient.get(apiPaths.me(), config)
  } catch (error) {
    if (toApiError(error).status !== 404) {
      throw error
    }

    await httpClient.post(apiPaths.me(), profile, config)
  }
}
