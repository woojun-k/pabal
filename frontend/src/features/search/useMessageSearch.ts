import { useEffect, useState } from 'react'
import { toApiError, type ApiError } from '@/shared/api/apiError'
import { apiContract } from '@/shared/constants/apiContract'
import type { FoundMessageResponse, UUID } from '@/shared/types/api'
import { includesJamo, withoutLastHangul } from '@/shared/utils/hangul'
import { searchMessages } from './searchApi'

type SearchResult = {
  keyword: string
  roomId: UUID | null
  /* 실제로 찾은 글자. 입력 중인 마지막 글자는 빠질 수 있다 */
  matchedKeyword: string
  messages: FoundMessageResponse[]
  nextCursor: UUID | null
  isLoadingMore: boolean
  error: ApiError | null
}

const typingDelayMs = 250
const noMessages: FoundMessageResponse[] = []

const searchFirstPage = async (keyword: string, chatRoomId: UUID | null, signal: AbortSignal) => {
  const page = await searchMessages({ keyword, chatRoomId, signal })
  const shortened = withoutLastHangul(keyword)

  if (page.messages.length > 0 || !shortened) {
    return { messages: page.messages, nextCursor: page.nextCursor, matchedKeyword: keyword }
  }

  /* '회의'를 치다 만 '회으'일 수 있다. 앞 글자로 찾은 최근 메시지에서 자모가 맞는 것만 남긴다 */
  const candidates = await searchMessages({
    keyword: shortened,
    chatRoomId,
    size: apiContract.search.pageSizeMax,
    signal,
  })
  return {
    messages: candidates.messages.filter(({ preview }) => includesJamo(preview, keyword)),
    nextCursor: null,
    matchedKeyword: shortened,
  }
}

/* 입력을 잠시 멈추면 찾는다. 검색어나 범위가 바뀌면 이전 결과는 보여 주지 않는다 */
export function useMessageSearch(keyword: string, roomId: UUID | null) {
  const [latest, setLatest] = useState<SearchResult | null>(null)
  const result = latest?.keyword === keyword && latest.roomId === roomId ? latest : null

  useEffect(() => {
    if (!keyword) {
      return
    }

    const controller = new AbortController()
    const found = { keyword, roomId, isLoadingMore: false }

    const search = async () => {
      try {
        const page = await searchFirstPage(keyword, roomId, controller.signal)
        if (!controller.signal.aborted) {
          setLatest({ ...found, ...page, error: null })
        }
      } catch (error) {
        if (!controller.signal.aborted) {
          setLatest({ ...found, matchedKeyword: keyword, messages: [], nextCursor: null, error: toApiError(error) })
        }
      }
    }
    const timer = window.setTimeout(() => void search(), typingDelayMs)

    return () => {
      window.clearTimeout(timer)
      controller.abort()
    }
  }, [keyword, roomId])

  const loadMore = async () => {
    if (!result?.nextCursor || result.isLoadingMore) {
      return
    }

    const loading = { ...result, isLoadingMore: true, error: null }
    /* 기다리는 동안 다른 검색을 시작했으면 응답을 버린다 */
    const replace = (next: SearchResult) =>
      setLatest((current) => (current === loading ? next : current))
    setLatest(loading)

    try {
      const page = await searchMessages({ keyword, chatRoomId: roomId, cursor: result.nextCursor })
      replace({
        ...result,
        messages: [...result.messages, ...page.messages],
        nextCursor: page.nextCursor,
        error: null,
      })
    } catch (error) {
      replace({ ...result, error: toApiError(error) })
    }
  }

  return {
    messages: result?.messages ?? noMessages,
    matchedKeyword: result?.matchedKeyword ?? keyword,
    hasMore: Boolean(result?.nextCursor),
    isSearching: keyword !== '' && !result,
    isLoadingMore: result?.isLoadingMore ?? false,
    error: result?.error ?? null,
    loadMore,
  }
}
