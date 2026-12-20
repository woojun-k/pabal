import { httpClient } from '../../shared/api/httpClient'
import { apiPaths } from '../../shared/api/apiPaths'
import { cursorParam, normalizePageSize } from '../../shared/utils/pagination'
import type {
  DeleteMessageResponse,
  EditMessageRequest,
  EditMessageResponse,
  MessageFile,
  MessagePageResponse,
  MessageResponse,
  SendMessageRequest,
  SendMessageResponse,
  UnreadCountResponse,
  UploadMessageImageResponse,
  UUID,
} from '../../shared/types/api'

export const listMessages = async (chatRoomId: UUID, cursor?: number | null, size?: number) => {
  const response = await httpClient.get<MessagePageResponse>(
    apiPaths.messages(chatRoomId),
    {
      params: {
        cursor: cursorParam(cursor),
        size: normalizePageSize(size),
      },
    },
  )
  return response.data
}

export const readMessage = async (chatRoomId: UUID, messageId: UUID) => {
  const response = await httpClient.get<MessageResponse>(apiPaths.message(chatRoomId, messageId))
  return response.data
}

export const readMessageImage = async (chatRoomId: UUID, imageId: UUID, signal: AbortSignal) => {
  const response = await httpClient.get<Blob>(apiPaths.messageImage(chatRoomId, imageId), {
    /* 실패하면 서버가 이유를 JSON으로 알려 준다 */
    headers: { Accept: 'image/*, application/json' },
    responseType: 'blob',
    signal,
  })
  return response.data
}

/* 큰 파일은 느린 연결에서 기본 제한 시간을 넘길 수 있다 */
const imageUploadTimeoutMs = 120_000

export const uploadMessageImage = async (data: string, signal: AbortSignal) => {
  const response = await httpClient.post<UploadMessageImageResponse>(
    apiPaths.messageImages(),
    { data },
    { timeout: imageUploadTimeoutMs, signal },
  )
  return response.data
}

/* 파일은 얼마나 걸릴지 알 수 없어 시간을 제한하지 않고, 사용자가 취소할 수 있게 한다 */
export const uploadMessageFile = async (
  file: File,
  signal: AbortSignal,
  onProgress: (ratio: number) => void,
) => {
  const response = await httpClient.postForm<MessageFile>(
    apiPaths.messageFiles(),
    { file },
    { timeout: 0, signal, onUploadProgress: ({ progress }) => onProgress(progress ?? 0) },
  )
  return response.data
}

export const downloadMessageFile = async (chatRoomId: UUID, fileId: UUID) => {
  const response = await httpClient.get<Blob>(apiPaths.messageFile(chatRoomId, fileId), {
    headers: { Accept: '*/*' },
    responseType: 'blob',
    timeout: 0,
  })
  return response.data
}

export const sendMessage = async (chatRoomId: UUID, request: SendMessageRequest) => {
  const response = await httpClient.post<SendMessageResponse>(
    apiPaths.messages(chatRoomId),
    request,
  )
  return response.data
}

export const sendReply = async (
  chatRoomId: UUID,
  replyToMessageId: UUID,
  request: SendMessageRequest,
) => {
  const response = await httpClient.post<SendMessageResponse>(
    apiPaths.replies(chatRoomId, replyToMessageId),
    request,
  )
  return response.data
}

export const editMessage = async (
  chatRoomId: UUID,
  messageId: UUID,
  request: EditMessageRequest,
) => {
  const response = await httpClient.patch<EditMessageResponse>(
    apiPaths.message(chatRoomId, messageId),
    request,
  )
  return response.data
}

export const deleteMessage = async (chatRoomId: UUID, messageId: UUID) => {
  const response = await httpClient.delete<DeleteMessageResponse>(
    apiPaths.message(chatRoomId, messageId),
  )
  return response.data
}

export const setReaction = async (
  chatRoomId: UUID,
  messageId: UUID,
  emoji: string,
  reacted: boolean,
) => {
  const path = apiPaths.reaction(chatRoomId, messageId, encodeURIComponent(emoji))
  await (reacted ? httpClient.put(path) : httpClient.delete(path))
}

export const getUnreadCount = async (chatRoomId: UUID) => {
  const response = await httpClient.get<UnreadCountResponse>(apiPaths.unreadCount(chatRoomId))
  return response.data
}
