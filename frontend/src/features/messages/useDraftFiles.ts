import { useCallback, useEffect, useRef, useState } from 'react'
import { notify } from '@/features/notifications/notifications'
import { toApiError } from '@/shared/api/apiError'
import { apiContract } from '@/shared/constants/apiContract'
import type { MessageFile } from '@/shared/types/api'
import { createUuid } from '@/shared/utils/uuid'
import { uploadMessageFile } from './messagesApi'

export type DraftFile = {
  id: string
  name: string
  size: number
  /* 0에서 1까지 */
  progress: number
  /* 다 올린 뒤에 생긴다 */
  uploaded: MessageFile | null
}

/* 아직 보내지 않은 첨부파일. 고르자마자 올려 두고, 보낼 때는 ID만 보낸다 */
export function useDraftFiles() {
  const [files, setFiles] = useState<DraftFile[]>([])
  const uploads = useRef(new Map<string, AbortController>())

  useEffect(() => {
    const current = uploads.current
    return () => current.forEach((upload) => upload.abort())
  }, [])

  const update = (id: string, changed: Partial<DraftFile>) =>
    setFiles((current) => current.map((file) => (file.id === id ? { ...file, ...changed } : file)))

  const removeFile = (id: string) => {
    uploads.current.get(id)?.abort()
    uploads.current.delete(id)
    setFiles((current) => current.filter((file) => file.id !== id))
  }

  const upload = async (id: string, file: File) => {
    const request = new AbortController()
    uploads.current.set(id, request)

    try {
      const uploaded = await uploadMessageFile(file, request.signal, (progress) => update(id, { progress }))
      update(id, { uploaded })
    } catch (error) {
      if (!request.signal.aborted) {
        removeFile(id)
        notify({ kind: 'error', title: `${file.name} 파일을 올리지 못했습니다`, message: toApiError(error).message })
      }
    } finally {
      uploads.current.delete(id)
    }
  }

  const addFiles = (selected: File[]) => {
    const accepted = selected.filter(({ size }) => size <= apiContract.message.fileMaxBytes)
    if (accepted.length < selected.length) {
      notify({
        kind: 'warning',
        title: '너무 큰 파일을 뺐습니다',
        message: '파일은 한 개에 25MB까지 첨부할 수 있습니다.',
        key: 'message-file',
      })
    }

    for (const file of accepted) {
      const id = createUuid()
      setFiles((current) => [...current, { id, name: file.name, size: file.size, progress: 0, uploaded: null }])
      void upload(id, file)
    }
  }

  const clearFiles = useCallback(() => {
    uploads.current.forEach((request) => request.abort())
    uploads.current.clear()
    setFiles([])
  }, [])

  return { files, addFiles, removeFile, clearFiles }
}

export const uploadedFiles = (files: DraftFile[]) => files.flatMap(({ uploaded }) => (uploaded ? [uploaded] : []))
