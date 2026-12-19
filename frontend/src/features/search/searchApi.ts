import { apiPaths } from '@/shared/api/apiPaths'
import { httpClient } from '@/shared/api/httpClient'
import type { MessageSearchPageResponse, UUID } from '@/shared/types/api'

type SearchMessagesParams = {
  keyword: string
  chatRoomId: UUID | null
  cursor?: UUID
  size?: number
  signal?: AbortSignal
}

export const searchMessages = async ({ keyword, chatRoomId, cursor, size, signal }: SearchMessagesParams) => {
  const response = await httpClient.get<MessageSearchPageResponse>(apiPaths.messageSearch(), {
    params: { keyword, chatRoomId: chatRoomId ?? undefined, cursor, size },
    signal,
  })
  return response.data
}
