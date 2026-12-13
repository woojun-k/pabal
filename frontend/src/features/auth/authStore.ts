import { create } from 'zustand'
import { toApiError, type ApiError } from '../../shared/api/apiError'
import { tokenStorage } from '../../shared/security/tokenStorage'
import type { UUID } from '../../shared/types/api'
import { createLocalTenant, ensureLocalUser, issueLocalToken, type LocalUserProfile } from './authApi'

type AuthState = {
  accessToken: string | null
  userId: UUID | null
  tenantId: UUID | null
  roles: string[]
  isIssuingToken: boolean
  error: ApiError | null
  hydrate: () => void
  createDevTenant: () => Promise<UUID | null>
  issueDevToken: (
    userId: UUID,
    tenantId: UUID,
    roles: string[],
    profile: LocalUserProfile,
  ) => Promise<void>
  clearSession: () => void
}

const storedSession = tokenStorage.load()

export const useAuthStore = create<AuthState>((set) => ({
  accessToken: storedSession?.accessToken ?? null,
  userId: storedSession?.userId ?? null,
  tenantId: storedSession?.tenantId ?? null,
  roles: storedSession?.roles ?? [],
  isIssuingToken: false,
  error: null,

  hydrate: () => {
    const session = tokenStorage.load()
    set({
      accessToken: session?.accessToken ?? null,
      userId: session?.userId ?? null,
      tenantId: session?.tenantId ?? null,
      roles: session?.roles ?? [],
    })
  },

  createDevTenant: async () => {
    set({ error: null })

    try {
      return await createLocalTenant('Local tenant')
    } catch (error) {
      set({ error: toApiError(error) })
      return null
    }
  },

  issueDevToken: async (userId, tenantId, roles, profile) => {
    set({ isIssuingToken: true, error: null })

    try {
      const response = await issueLocalToken({ userId, tenantId, roles })
      await ensureLocalUser(response.accessToken, profile)
      const session = {
        accessToken: response.accessToken,
        userId,
        tenantId,
        roles,
      }

      tokenStorage.save(session)
      set({
        ...session,
        isIssuingToken: false,
        error: null,
      })
    } catch (error) {
      set({
        isIssuingToken: false,
        error: toApiError(error),
      })
    }
  },

  clearSession: () => {
    tokenStorage.clear()
    set({
      accessToken: null,
      userId: null,
      tenantId: null,
      roles: [],
      error: null,
    })
  },
}))
