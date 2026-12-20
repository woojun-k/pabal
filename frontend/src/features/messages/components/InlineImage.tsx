import { useEffect, useRef, useState } from 'react'
import type { RefObject } from 'react'
import { ImageOffIcon } from 'lucide-react'
import type { UUID } from '@/shared/types/api'
import { Button } from '@/shared/ui/button'
import { Dialog, DialogContent, DialogTitle, DialogTrigger } from '@/shared/ui/dialog'
import type { ContentImage } from '@/shared/utils/mentions'
import { displaySize } from '../imageSize'
import { getLocalImage } from '../localImages'
import { readMessageImage } from '../messagesApi'

/* 스크롤하다 빈 자리가 보이지 않게 화면에 들어오기 전에 읽는다 */
const preloadMargin = '600px 0px'

/* img는 Authorization을 보낼 수 없어서 직접 읽는다. 같은 이미지는 브라우저 cache에서 다시 나온다 */
function useImageUrl(chatRoomId: UUID, imageId: UUID, ref: RefObject<HTMLElement | null>) {
  const localUrl = getLocalImage(imageId)?.url ?? null
  const [remoteUrl, setRemoteUrl] = useState<string | null>(null)
  const [hasFailed, setHasFailed] = useState(false)

  useEffect(() => {
    const element = ref.current

    if (localUrl || !element) {
      return
    }

    const request = new AbortController()
    let objectUrl: string | null = null

    const load = async () => {
      try {
        objectUrl = URL.createObjectURL(await readMessageImage(chatRoomId, imageId, request.signal))
        setRemoteUrl(objectUrl)
      } catch {
        if (!request.signal.aborted) {
          setHasFailed(true)
        }
      }
    }

    const observer = new IntersectionObserver(
      ([entry]) => {
        if (entry.isIntersecting) {
          observer.disconnect()
          void load()
        }
      },
      { root: element.closest('[data-slot="message-scroller-viewport"]'), rootMargin: preloadMargin },
    )
    observer.observe(element)

    return () => {
      observer.disconnect()
      request.abort()
      if (objectUrl) {
        URL.revokeObjectURL(objectUrl)
      }
    }
  }, [chatRoomId, imageId, localUrl, ref])

  return { url: localUrl ?? remoteUrl, hasFailed }
}

type InlineImageProps = {
  chatRoomId: UUID
  image: ContentImage
}

/* 본문의 글 사이에 놓는 이미지. 입력창의 ImageNodeView와 같은 모양이어야 쓴 대로 보인다 */
export function InlineImage({ chatRoomId, image }: InlineImageProps) {
  const ref = useRef<HTMLButtonElement>(null)
  const { url, hasFailed } = useImageUrl(chatRoomId, image.imageId, ref)

  return (
    <Dialog>
      <DialogTrigger
        render={
          <Button
            ref={ref}
            variant="ghost"
            aria-label="사진 크게 보기"
            disabled={!url}
            className="inline-block h-auto max-w-full overflow-hidden rounded-lg border-0 bg-foreground/10 p-0 align-bottom disabled:opacity-100"
            /* 이미지를 받기 전에도 자리를 잡아 두어야 대화가 위아래로 흔들리지 않는다 */
            style={displaySize(image)}
          />
        }
      >
        {url && <img src={url} alt="본문 사진" className="size-full object-cover" />}
        {hasFailed && (
          <>
            <ImageOffIcon aria-hidden="true" />
            <span className="sr-only">사진을 불러오지 못했습니다</span>
          </>
        )}
      </DialogTrigger>
      <DialogContent className="w-fit max-w-[calc(100vw-2rem)] p-2 pt-12 sm:max-w-[calc(100vw-4rem)]">
        <DialogTitle className="sr-only">본문 사진</DialogTitle>
        {url && (
          <img src={url} alt="본문 사진" className="max-h-[calc(100dvh-7rem)] max-w-full rounded-lg object-contain" />
        )}
      </DialogContent>
    </Dialog>
  )
}
