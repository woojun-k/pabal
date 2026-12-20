import type { ContentImage } from '@/shared/utils/mentions'

const maxSide = 320
const minWidth = 48

/* 입력창과 보낸 메시지에서 사진을 같은 크기로 보여 준다 */
export const displaySize = ({ width, height }: Pick<ContentImage, 'width' | 'height'>) => {
  const scale = Math.min(1, maxSide / width, maxSide / height)
  return { width: Math.max(minWidth, Math.round(width * scale)), aspectRatio: `${width} / ${height}` }
}
