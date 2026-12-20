import { useState } from 'react'
import { EllipsisIcon, LogOutIcon } from 'lucide-react'
import { IconButton } from '@/shared/components/IconButton'
import type { RoomResponse } from '@/shared/types/api'
import { Alert, AlertDescription } from '@/shared/ui/alert'
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from '@/shared/ui/alert-dialog'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from '@/shared/ui/dropdown-menu'
import { Spinner } from '@/shared/ui/spinner'
import { roomDisplayName } from '../roomName'
import { useRoomStore } from '../roomStore'

const leaveNotice: Record<RoomResponse['type'], string> = {
  DIRECT:
    '목록에서 사라집니다. 둘 중 한 명이 새 메시지를 보내면 다시 나타나고 대화가 이어집니다.',
  GROUP: '목록에서 사라지고 새 메시지를 받지 못합니다. 나간 그룹에는 다시 들어올 수 없습니다.',
  CHANNEL: '목록에서 사라지고 새 메시지를 받지 못합니다. 비공개 채널에는 다시 들어올 수 없습니다.',
}

export function RoomActionsMenu({ room }: { room: RoomResponse }) {
  const isLeaving = useRoomStore((state) => state.leavingRoomId === room.roomId)
  const leaveRoom = useRoomStore((state) => state.leaveRoom)
  const [isConfirmOpen, setIsConfirmOpen] = useState(false)
  const [errorMessage, setErrorMessage] = useState<string | null>(null)

  const openConfirm = () => {
    setErrorMessage(null)
    setIsConfirmOpen(true)
  }

  /* 나가면 방이 목록에서 빠지고, 화면은 useRoomRouteSync가 옮긴다 */
  const handleLeave = async () => {
    setErrorMessage(null)
    const error = await leaveRoom(room.roomId)
    setErrorMessage(error?.message ?? null)
  }

  return (
    <>
      <DropdownMenu>
        <DropdownMenuTrigger
          render={
            <IconButton label="더보기">
              <EllipsisIcon />
            </IconButton>
          }
        />
        <DropdownMenuContent align="end" className="w-auto">
          <DropdownMenuItem variant="destructive" onClick={openConfirm}>
            <LogOutIcon />
            대화방 나가기
          </DropdownMenuItem>
        </DropdownMenuContent>
      </DropdownMenu>
      <AlertDialog open={isConfirmOpen} onOpenChange={(open) => !isLeaving && setIsConfirmOpen(open)}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>{roomDisplayName(room)} 대화방에서 나갈까요?</AlertDialogTitle>
            <AlertDialogDescription>{leaveNotice[room.type]}</AlertDialogDescription>
          </AlertDialogHeader>
          {errorMessage && (
            <Alert variant="destructive">
              <AlertDescription>{errorMessage}</AlertDescription>
            </Alert>
          )}
          <AlertDialogFooter>
            <AlertDialogCancel disabled={isLeaving}>취소</AlertDialogCancel>
            <AlertDialogAction variant="destructive" disabled={isLeaving} onClick={() => void handleLeave()}>
              {isLeaving && <Spinner />}
              나가기
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </>
  )
}
