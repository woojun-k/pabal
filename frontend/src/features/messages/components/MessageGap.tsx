import { useEffect, useEffectEvent, useRef, useState } from 'react'
import { apiContract } from '@/shared/constants/apiContract'
import { Spinner } from '@/shared/ui/spinner'

type MessageGapProps = {
  /* 빈 구간의 바로 앞 메시지. 없으면 0이고 대화의 시작까지 비어 있다 */
  after: number
  /* 빈 구간의 바로 뒤 메시지 */
  before: number
  onLoadBefore: (sequence: number) => Promise<void>
}

/* 끝까지 스크롤하기 전에 미리 읽어 빈 구간이 보이지 않게 한다 */
const preloadMargin = '600px 0px'
const retryDelayMs = 3_000

/* 아직 읽지 않은 메시지가 있는 자리. 스크롤이 가까워지면 다가오는 쪽에 붙은 메시지부터 채운다 */
export function MessageGap({ after, before, onLoadBefore }: MessageGapProps) {
  const ref = useRef<HTMLDivElement>(null)
  const [hasFailed, setHasFailed] = useState(false)
  const loadBefore = useEffectEvent(onLoadBefore)

  useEffect(() => {
    const element = ref.current

    if (!element) {
      return
    }

    let position: 'above' | 'below' | null = null
    let isLoading = false
    let retryTimer: number | undefined

    /* 실패하면 가까이 있는 동안 계속 다시 시도한다 */
    const load = async () => {
      window.clearTimeout(retryTimer)

      if (isLoading || !position) {
        return
      }

      isLoading = true
      try {
        await loadBefore(
          position === 'below' && after > 0
            ? Math.min(before, after + apiContract.message.pageSizeDefault + 1)
            : before,
        )
        setHasFailed(false)
      } catch {
        setHasFailed(true)
        retryTimer = window.setTimeout(() => void load(), retryDelayMs)
      } finally {
        isLoading = false
      }
    }

    const observer = new IntersectionObserver(
      ([entry]) => {
        if (!entry.isIntersecting || !entry.rootBounds) {
          position = null
          return
        }

        const center = (entry.rootBounds.top + entry.rootBounds.bottom) / 2
        position = entry.boundingClientRect.top > center ? 'below' : 'above'
        void load()
      },
      {
        root: element.closest('[data-slot="message-scroller-viewport"]'),
        rootMargin: preloadMargin,
      },
    )
    observer.observe(element)

    return () => {
      observer.disconnect()
      position = null
      window.clearTimeout(retryTimer)
    }
  }, [after, before])

  return (
    <div ref={ref} className="flex items-center justify-center gap-2 py-2 text-sm text-muted-foreground">
      <Spinner aria-label="메시지를 불러오는 중" />
      {hasFailed && '메시지를 불러오지 못해 다시 시도합니다'}
    </div>
  )
}
