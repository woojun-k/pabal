import { httpClient } from '../../shared/api/httpClient'
import { apiPaths } from '../../shared/api/apiPaths'
import type {
  CreateChannelRoomRequest,
  CreateGroupRoomRequest,
  CreateRoomResponse,
  MarkReadRequest,
  RoomMemberResponse,
  RoomResponse,
  SendDirectMessageRequest,
  SendMessageResponse,
  UUID,
} from '../../shared/types/api'

/* 삭제를 예약했거나 삭제한 채널도 나가기 전까지 응답에 남는다. 이런 채널은 읽을 수 없고,
   구독하면 서버가 STOMP 연결을 끊어 다른 방의 event까지 받지 못하므로 여기서 제외한다 */
export const listRooms = async () => {
  const response = await httpClient.get<RoomResponse[]>(apiPaths.chatRooms())
  return response.data.filter((room) => room.status === 'ACTIVE')
}

/* 상대에게 메시지를 보낸다. 1:1 대화방이 없으면 서버가 메시지와 함께 만든다 */
export const sendDirectMessage = async (request: SendDirectMessageRequest) => {
  const response = await httpClient.post<SendMessageResponse>(apiPaths.directRooms(), request)
  return response.data
}

export const createGroupRoom = async (request: CreateGroupRoomRequest) => {
  const response = await httpClient.post<CreateRoomResponse>(apiPaths.groupRooms(), request)
  return response.data
}

export const createChannelRoom = async (request: CreateChannelRoomRequest) => {
  const response = await httpClient.post<CreateRoomResponse>(
    apiPaths.channelRooms(),
    request,
  )
  return response.data
}

export const listRoomMembers = async (chatRoomId: UUID) => {
  const response = await httpClient.get<RoomMemberResponse[]>(apiPaths.roomMembers(chatRoomId))
  return response.data
}

export const joinRoom = async (chatRoomId: UUID) => {
  await httpClient.put(apiPaths.myRoomMembership(chatRoomId))
}

export const leaveRoom = async (chatRoomId: UUID) => {
  await httpClient.delete(apiPaths.myRoomMembership(chatRoomId))
}

export const markRoomRead = async (chatRoomId: UUID, request: MarkReadRequest) => {
  await httpClient.put(apiPaths.readState(chatRoomId), request)
}

export const scheduleRoomDeletion = async (chatRoomId: UUID) => {
  await httpClient.put(apiPaths.roomDeletionSchedule(chatRoomId))
}

export const deleteRoomImmediately = async (chatRoomId: UUID) => {
  await httpClient.delete(apiPaths.chatRoom(chatRoomId))
}
