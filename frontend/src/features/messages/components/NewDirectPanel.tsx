import { useCallback, useEffect, useRef } from 'react'
import { UserXIcon } from 'lucide-react'
import { notify } from '@/features/notifications/notifications'
import { RoomPlaceholder } from '@/features/rooms/components/RoomPlaceholder'
import { RoomTypeIcon } from '@/features/rooms/components/RoomTypeIcon'
import { useRoomStore } from '@/features/rooms/roomStore'
import { useUser, useUserStore } from '@/features/users/userStore'
import { PageHeader } from '@/shared/components/PageHeader'
import type { RoomMemberResponse, UUID } from '@/shared/types/api'
import { createUuid } from '@/shared/utils/uuid'
import type { MessageView } from '../messageStore'
import { useDraft } from '../useDraft'
import { uploadedFiles, useDraftFiles } from '../useDraftFiles'
import { MessageComposer } from './MessageComposer'
import { MessageList } from './MessageList'

type NewDirectPanelProps = {
  participantId: UUID
  currentUserId: UUID | null
  onOpenRoom: (roomId: UUID) => void
}

const noMessages: MessageView[] = []
const doNothing = () => {}
const loadNothing = async () => {}

/* 아직 대화방이 없는 상대와의 대화. 열어 보기만 해도 상대에게 빈 방이 생기지 않도록 첫 메시지와 함께 방을 만든다.
   participantId를 key로 렌더링한다 */
export function NewDirectPanel({ participantId, currentUserId, onOpenRoom }: NewDirectPanelProps) {
  const participant = useUser(participantId)
  const isUnknown = useUserStore((state) => state.users[participantId] === null)
  const existingRoomId = useRoomStore(
    (state) => state.rooms.find((room) => room.directPartnerId === participantId)?.roomId,
  )
  const isSending = useRoomStore((state) => state.isMutating)
  const sendFirstMessage = useRoomStore((state) => state.sendFirstMessage)
  const { content, source, changeDraft } = useDraft()
  const { files, addFiles, removeFile } = useDraftFiles()
  const isOpenRef = useRef(false)
  const attemptRef = useRef({ key: '', clientMessageId: '' })
  const isEmpty = !content && files.length === 0
  const name = participant?.name ?? '새 대화'

  useEffect(() => {
    isOpenRef.current = true
    return () => {
      isOpenRef.current = false
    }
  }, [])

  /* 쓰던 글이 있으면 그사이 상대가 먼저 방을 만들었어도 지우지 않고, 보낼 때 그 방으로 간다 */
  useEffect(() => {
    if (existingRoomId && isEmpty) {
      onOpenRoom(existingRoomId)
    }
  }, [existingRoomId, isEmpty, onOpenRoom])

  const loadMembers = useCallback(
    async (): Promise<RoomMemberResponse[]> =>
      participant ? [{ userId: participantId, name: participant.name }] : [],
    [participant, participantId],
  )

  const handleSubmit = async () => {
    if (!currentUserId || isEmpty) {
      return
    }

    /* 응답을 받지 못했을 뿐 저장됐을 수 있으므로, 같은 글을 다시 보낼 때는 같은 ID를 써서 두 번 저장되지 않게 한다 */
    const fileIds = uploadedFiles(files).map(({ fileId }) => fileId)
    const key = JSON.stringify([content, ...fileIds])
    if (attemptRef.current.key !== key) {
      attemptRef.current = { key, clientMessageId: createUuid() }
    }

    const roomId = await sendFirstMessage({
      participantId,
      clientMessageId: attemptRef.current.clientMessageId,
      content,
      fileIds,
    })

    if (!roomId) {
      notify({
        kind: 'error',
        title: '메시지를 보내지 못했습니다',
        message: useRoomStore.getState().error?.message,
      })
      return
    }

    /* 보내는 동안 다른 화면으로 옮겼으면 되돌리지 않는다 */
    if (isOpenRef.current) {
      onOpenRoom(roomId)
    }
  }

  if (isUnknown || participantId === currentUserId) {
    return (
      <RoomPlaceholder
        icon={<UserXIcon />}
        title={isUnknown ? '사용자를 찾을 수 없습니다' : '자신에게는 메시지를 보낼 수 없습니다'}
        description="사이드바에서 다른 대화를 선택하거나 새 대화를 시작하세요."
      />
    )
  }

  return (
    <>
      <PageHeader title={name} icon={<RoomTypeIcon type="DIRECT" />} />
      <div className="min-h-0 flex-1">
        <MessageList
          title={name}
          messages={noMessages}
          currentUserId={currentUserId}
          isLoading={false}
          target={null}
          onLoadBefore={loadNothing}
          onReact={doNothing}
          onReply={doNothing}
          onOpenOriginal={doNothing}
          onEdit={doNothing}
          onDelete={doNothing}
        />
      </div>
      <MessageComposer
        chatRoomId={null}
        loadMembers={loadMembers}
        currentUserId={currentUserId}
        source={source}
        content={content}
        files={files}
        placeholder={`${name} 에 메시지 보내기`}
        isEditing={false}
        isSending={isSending}
        isReadOnly={isSending}
        onChange={changeDraft}
        onAddFiles={addFiles}
        onRemoveFile={removeFile}
        onSubmit={() => void handleSubmit()}
        onCancelEdit={doNothing}
      />
    </>
  )
}
