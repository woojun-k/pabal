import { useEffect, useRef, useState } from 'react'
import { notify } from '@/features/notifications/notifications'
import { toApiError } from '@/shared/api/apiError'
import { apiContract } from '@/shared/constants/apiContract'
import type { ContentImage } from '@/shared/utils/mentions'
import { createUuid } from '@/shared/utils/uuid'
import { addLocalImage, failLocalImage, finishLocalImage, localImageUploadSignal } from './localImages'
import { uploadMessageImage } from './messagesApi'

const { imageMaxBytes, imageTypes } = apiContract.message

export const imageAccept = imageTypes.join(',')

export const isImageFile = (file: File) => file.type.startsWith('image/')

const readSize = async (file: File) => {
  const bitmap = await createImageBitmap(file)
  const { width, height } = bitmap
  bitmap.close()
  return { width, height }
}

const readBase64 = (file: File) =>
  new Promise<string>((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => {
      const url = reader.result as string
      resolve(url.slice(url.indexOf(',') + 1))
    }
    reader.onerror = () => reject(reader.error ?? new Error('FileReader failed'))
    reader.readAsDataURL(file)
  })

const warn = (title: string, message?: string) =>
  notify({ kind: 'warning', title, message, key: 'message-image' })

/* 개수 제한이 없으므로 한꺼번에 메모리에 올리지 않도록 한 장씩 올린다 */
let lastUpload: Promise<void> = Promise.resolve()

const upload = async (localId: string, file: File, signal: AbortSignal) => {
  if (signal.aborted) {
    return
  }

  try {
    const { imageId } = await uploadMessageImage(await readBase64(file), signal)
    finishLocalImage(localId, imageId)
  } catch (error) {
    if (signal.aborted) {
      return
    }
    failLocalImage(localId)
    notify({ kind: 'error', title: '사진을 올리지 못했습니다', message: toApiError(error).message, key: 'message-image' })
  }
}

/* 글 사이에 넣을 이미지를 올린다. 올리는 상태는 localImages에 남고, 첨부파일은 useDraftFiles가 맡는다.
   onInsert는 함께 고른 사진을 한꺼번에 글에 넣는다.
   source는 입력창이 새로 시작한 글이다. 사진을 읽는 동안 다른 글로 바뀌면 그 사진은 버린다 */
export function useInlineImages(source: object, onInsert: (images: ContentImage[]) => void) {
  const draftRef = useRef<AbortController | null>(null)
  /* 골랐지만 아직 글에 넣지 못한 묶음의 수 */
  const [readingCount, setReadingCount] = useState(0)

  useEffect(() => {
    const draft = new AbortController()
    draftRef.current = draft
    return () => draft.abort()
  }, [source])

  const addImages = async (files: File[]) => {
    const accepted = files.filter(
      (file) => (imageTypes as readonly string[]).includes(file.type) && file.size <= imageMaxBytes,
    )
    if (accepted.length < files.length) {
      warn('넣을 수 없는 사진을 뺐습니다', '본문에는 한 장에 5MB 이하인 PNG, JPEG, GIF, WebP만 넣을 수 있습니다. 다른 파일은 첨부하세요.')
    }

    const draft = draftRef.current?.signal
    if (accepted.length === 0 || !draft) {
      return
    }
    const uploadSignal = localImageUploadSignal()

    setReadingCount((count) => count + 1)
    const added: { file: File; image: ContentImage }[] = []
    for (const file of accepted) {
      const size = await readSize(file).catch(() => null)
      if (draft.aborted) {
        break
      }
      if (size) {
        added.push({ file, image: { imageId: createUuid(), ...size } })
      } else {
        warn('사진을 읽지 못했습니다', '파일이 손상되지 않았는지 확인하세요.')
      }
    }

    setReadingCount((count) => count - 1)
    if (draft.aborted) {
      return
    }

    added.forEach(({ file, image }) => addLocalImage(image.imageId, file))
    onInsert(added.map(({ image }) => image))
    added.forEach(({ file, image }) => {
      lastUpload = lastUpload.then(() => upload(image.imageId, file, uploadSignal))
    })
  }

  return { isReading: readingCount > 0, addImages }
}
