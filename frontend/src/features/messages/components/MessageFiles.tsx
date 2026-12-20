import { useState } from 'react'
import { DownloadIcon, FileIcon } from 'lucide-react'
import { notify } from '@/features/notifications/notifications'
import { toApiError } from '@/shared/api/apiError'
import type { MessageFile, UUID } from '@/shared/types/api'
import { Button } from '@/shared/ui/button'
import { Spinner } from '@/shared/ui/spinner'
import { formatFileSize } from '@/shared/utils/fileSize'
import { downloadMessageFile } from '../messagesApi'

type MessageFilesProps = {
  chatRoomId: UUID
  files: MessageFile[]
}

const save = (blob: Blob, name: string) => {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = name
  link.click()
  /* 바로 지우면 내려받기를 시작하지 못하는 브라우저가 있다 */
  window.setTimeout(() => URL.revokeObjectURL(url), 60_000)
}

/* 메시지 아래에 첨부파일을 하나씩 보여 준다 */
export function MessageFiles({ chatRoomId, files }: MessageFilesProps) {
  return (
    <ul data-slot="message-files" aria-label="첨부파일" className="flex w-72 max-w-full flex-col gap-1 group-data-[align=end]/bubble:self-end">
      {files.map((file) => (
        <li key={file.fileId}>
          <FileCard chatRoomId={chatRoomId} file={file} />
        </li>
      ))}
    </ul>
  )
}

function FileCard({ chatRoomId, file: { fileId, name, size } }: { chatRoomId: UUID; file: MessageFile }) {
  const [isDownloading, setIsDownloading] = useState(false)

  const download = async () => {
    setIsDownloading(true)
    try {
      save(await downloadMessageFile(chatRoomId, fileId), name)
    } catch (error) {
      notify({ kind: 'error', title: '파일을 내려받지 못했습니다', message: toApiError(error).message })
    }
    setIsDownloading(false)
  }

  return (
    <Button
      variant="outline"
      className="h-auto w-full justify-start gap-3 px-3 py-2 text-left font-normal"
      aria-label={`${name} 내려받기`}
      disabled={isDownloading}
      onClick={() => void download()}
    >
      <FileIcon aria-hidden="true" className="size-5 shrink-0 text-muted-foreground" />
      <span className="grid min-w-0 flex-1">
        <span className="truncate font-medium">{name}</span>
        <span className="text-xs text-muted-foreground">{formatFileSize(size)}</span>
      </span>
      {isDownloading ? <Spinner /> : <DownloadIcon aria-hidden="true" className="shrink-0 text-muted-foreground" />}
    </Button>
  )
}
