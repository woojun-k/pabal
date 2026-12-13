import { useEffect } from 'react'
import { create } from 'zustand'
import { apiPaths } from '@/shared/api/apiPaths'
import { toApiError } from '@/shared/api/apiError'
import { httpClient } from '@/shared/api/httpClient'
import type { UserResponse, UUID } from '@/shared/types/api'

type UserState = {
  /* 조회할 수 없는 사용자는 null로 남겨 다시 요청하지 않는다 */
  users: Record<UUID, UserResponse | null>
  loadUser: (userId: UUID) => Promise<void>
  resetUsers: () => void
}

/* 세션마다 새 Set으로 바꾼다. 이전 세션에서 보낸 요청의 응답은 반영하지 않는다 */
let requestedIds = new Set<UUID>()

export const useUserStore = create<UserState>((set) => ({
  users: {},

  loadUser: async (userId) => {
    const session = requestedIds

    if (session.has(userId)) {
      return
    }

    session.add(userId)

    const store = (user: UserResponse | null) => {
      if (session === requestedIds) {
        set((state) => ({ users: { ...state.users, [userId]: user } }))
      }
    }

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
  },

  resetUsers: () => {
    requestedIds = new Set()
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
