const ACCESS_TOKEN_KEY = 'pabal.local.accessToken'
const USER_ID_KEY = 'pabal.local.userId'
const TENANT_ID_KEY = 'pabal.local.tenantId'
const ROLES_KEY = 'pabal.local.roles'

export type StoredAuthSession = {
  accessToken: string
  userId: string
  tenantId: string
  roles: string[]
}

/* localStorage는 탭끼리 공유된다. 한 탭에서 다른 사용자로 바꾸면 나머지 탭의 HTTP 요청만 그 사용자로
   나가고 STOMP 연결과 화면은 이전 사용자로 남으므로, 탭마다 나뉘는 sessionStorage를 쓴다 */
const canUseStorage = () => typeof window !== 'undefined' && !!window.sessionStorage

const parseStoredRoles = (roles: string | null) => {
  if (!roles) {
    return []
  }

  try {
    const parsed = JSON.parse(roles) as unknown
    return Array.isArray(parsed)
      ? parsed.filter((role): role is string => typeof role === 'string')
      : []
  } catch {
    return []
  }
}

export const tokenStorage = {
  load(): StoredAuthSession | null {
    if (!canUseStorage()) {
      return null
    }

    const accessToken = window.sessionStorage.getItem(ACCESS_TOKEN_KEY)
    const userId = window.sessionStorage.getItem(USER_ID_KEY)
    const tenantId = window.sessionStorage.getItem(TENANT_ID_KEY)
    const roles = window.sessionStorage.getItem(ROLES_KEY)

    if (!accessToken || !userId || !tenantId) {
      return null
    }

    return {
      accessToken,
      userId,
      tenantId,
      roles: parseStoredRoles(roles),
    }
  },

  save(session: StoredAuthSession) {
    if (!canUseStorage()) {
      return
    }

    window.sessionStorage.setItem(ACCESS_TOKEN_KEY, session.accessToken)
    window.sessionStorage.setItem(USER_ID_KEY, session.userId)
    window.sessionStorage.setItem(TENANT_ID_KEY, session.tenantId)
    window.sessionStorage.setItem(ROLES_KEY, JSON.stringify(session.roles))
  },

  clear() {
    if (!canUseStorage()) {
      return
    }

    window.sessionStorage.removeItem(ACCESS_TOKEN_KEY)
    window.sessionStorage.removeItem(USER_ID_KEY)
    window.sessionStorage.removeItem(TENANT_ID_KEY)
    window.sessionStorage.removeItem(ROLES_KEY)
  },
}
