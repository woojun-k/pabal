import { useEffect } from 'react'
import { create } from 'zustand'
import { apiPaths } from '@/shared/api/apiPaths'
import { toApiError } from '@/shared/api/apiError'
import { httpClient } from '@/shared/api/httpClient'
import type { UserResponse, UUID } from '@/shared/types/api'

type UserState = {
  /* 조회할 수 없는 사용자는 null로 남겨 다시 요청하지 않는다 */
  users: Record<UUID, UserResponse | null>
  /* 이미 요청했으면 그 요청이 끝날 때까지 기다린다 */
  loadUser: (userId: UUID) => Promise<void>
  /* 사용자가 직접 찾을 때 쓴다. 전에 없던 사용자도 그사이 생겼을 수 있으므로 다시 요청한다 */
  lookUpUser: (userId: UUID) => Promise<'found' | 'missing' | 'failed'>
  resetUsers: () => void
}

/* 세션마다 새 Map으로 바꾼다. 이전 세션에서 보낸 요청의 응답은 반영하지 않는다 */
let requests = new Map<UUID, Promise<void>>()

export const useUserStore = create<UserState>((set, get) => ({
  users: {},

  loadUser: (userId) => {
    const session = requests
    const requested = session.get(userId)

    if (requested) {
      return requested
    }

    const store = (user: UserResponse | null) => {
      if (session === requests) {
        set((state) => ({ users: { ...state.users, [userId]: user } }))
      }
    }

    const load = async () => {
      try {
        const response = await httpClient.get<UserResponse>(apiPaths.user(userId))
        store(response.data)
      } catch (error) {
        if (toApiError(error).status === 404) {
          store(null)
        } else {
          session.delete(userId)
        }
      }
    }

    const request = load()
    session.set(userId, request)
    return request
  },

  lookUpUser: async (userId) => {
    if (get().users[userId] === null) {
      requests.delete(userId)
    }
    await get().loadUser(userId)

    const user = get().users[userId]
    if (user === undefined) {
      return 'failed'
    }
    return user ? 'found' : 'missing'
  },

  resetUsers: () => {
    requests = new Map()
    set({ users: {} })
  },
}))

export function useUser(userId: UUID) {
  const user = useUserStore((state) => state.users[userId])
  const loadUser = useUserStore((state) => state.loadUser)

  useEffect(() => {
    void loadUser(userId)
  }, [loadUser, userId])

  return user ?? null
}
