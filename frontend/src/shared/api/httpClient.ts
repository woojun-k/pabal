import axios from 'axios'
import { env } from '../config/env'
import { appPaths, pathnameOf } from '../config/paths'
import { createAuthHeaders } from '../security/session'

export const httpClient = axios.create({
  baseURL: env.apiBaseUrl,
  timeout: 15_000,
  headers: {
    Accept: 'application/json',
    'Content-Type': 'application/json',
  },
})

const isUnauthenticatedRequest = (url?: string) => {
  if (!url) {
    return false
  }

  return pathnameOf(url).startsWith(`${appPaths.devPrefix}/`)
}

httpClient.interceptors.request.use((config) => {
  /* 세션을 저장하기 전의 요청은 Authorization을 직접 넣는다 */
  if (!isUnauthenticatedRequest(config.url) && !config.headers.has('Authorization')) {
    Object.assign(config.headers, createAuthHeaders())
  }

  return config
})
