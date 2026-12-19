import { create } from 'zustand'
import type { UUID } from '@/shared/types/api'

type SearchState = {
  isOpen: boolean
  /* 이 방의 메시지만 찾는다. null이면 대화방 이름과 모든 방의 메시지를 찾는다 */
  roomId: UUID | null
  openSearch: (roomId?: UUID) => void
  closeSearch: () => void
}

/* 검색 창은 하나만 두고, 여는 곳에서 찾을 범위를 정한다 */
export const useSearchStore = create<SearchState>((set) => ({
  isOpen: false,
  roomId: null,
  openSearch: (roomId) => set({ isOpen: true, roomId: roomId ?? null }),
  closeSearch: () => set({ isOpen: false }),
}))
