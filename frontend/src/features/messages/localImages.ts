type LocalImage = {
  url: string
  status: 'uploading' | 'uploaded' | 'failed'
  /* 다 올린 뒤에 서버가 준 ID */
  imageId: string | null
}

/* 직접 고른 이미지. 올리는 동안에도, 보낸 뒤에도 다시 내려받지 않고 보여 준다. 로그인 정보가 바뀌면 비운다 */
const images = new Map<string, LocalImage>()
const listeners = new Set<() => void>()

/* 로그인 정보가 바뀌면 남은 사진이 새 사용자의 이름으로 올라가지 않도록 올리기를 멈춘다 */
let uploads = new AbortController()

export const localImageUploadSignal = () => uploads.signal

const set = (localId: string, image: LocalImage) => {
  images.set(localId, image)
  listeners.forEach((listener) => listener())
}

export const addLocalImage = (localId: string, file: Blob) =>
  set(localId, { url: URL.createObjectURL(file), status: 'uploading', imageId: null })

export const finishLocalImage = (localId: string, imageId: string) => {
  const image = images.get(localId)
  if (image) {
    const uploaded: LocalImage = { ...image, status: 'uploaded', imageId }
    /* 보낸 메시지에는 서버의 ID만 있다 */
    images.set(imageId, uploaded)
    set(localId, uploaded)
  }
}

export const failLocalImage = (localId: string) => {
  const image = images.get(localId)
  if (image) {
    set(localId, { ...image, status: 'failed' })
  }
}

export const getLocalImage = (id: string) => images.get(id) ?? null

export const subscribeLocalImages = (listener: () => void) => {
  listeners.add(listener)
  return () => {
    listeners.delete(listener)
  }
}

export const clearLocalImages = () => {
  uploads.abort()
  uploads = new AbortController()
  new Set([...images.values()].map(({ url }) => url)).forEach((url) => URL.revokeObjectURL(url))
  images.clear()
}
