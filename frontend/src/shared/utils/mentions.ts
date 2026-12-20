import type { UUID } from '../types/api'

export type ContentImage = { imageId: UUID; width: number; height: number }

/* 메시지 본문은 멘션을 <@userId>로, 글 사이의 이미지를 <image:imageId:가로x세로>로 저장한다.
   이름은 바뀌거나 겹칠 수 있어 보여줄 때 찾고, 이미지의 크기는 받기 전에 자리를 잡는 데 쓴다 */
export type ContentPart =
  | { type: 'text'; text: string }
  | { type: 'mention'; userId: UUID }
  | ({ type: 'image' } & ContentImage)

export const unknownUserName = '알 수 없는 사용자'

/* 이미지를 그릴 수 없는 곳에서 이미지를 대신하는 말. 서버가 만드는 미리보기와 같다 */
export const imageLabel = '[사진]'

const uuid = '[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}'
const side = '[1-9][0-9]{0,4}'
const tokenPattern = new RegExp(`<@(${uuid})>|<image:(${uuid}):(${side})x(${side})>`, 'g')
const imagePattern = new RegExp(`<image:${uuid}:${side}x${side}>`, 'g')

export const mentionToken = (userId: UUID) => `<@${userId}>`

export const imageToken = ({ imageId, width, height }: ContentImage) => `<image:${imageId}:${width}x${height}>`

export const parseContent = (content: string): ContentPart[] => {
  const parts: ContentPart[] = []
  let position = 0

  for (const match of content.matchAll(tokenPattern)) {
    const [token, userId, imageId, width, height] = match
    if (match.index > position) {
      parts.push({ type: 'text', text: content.slice(position, match.index) })
    }
    parts.push(
      userId
        ? { type: 'mention', userId }
        : { type: 'image', imageId, width: Number(width), height: Number(height) },
    )
    position = match.index + token.length
  }

  if (position < content.length) {
    parts.push({ type: 'text', text: content.slice(position) })
  }
  return parts
}

/* 글자 수 제한에는 이미지를 넣지 않는다 */
export const contentTextLength = (content: string) => content.replace(imagePattern, '').length

export const hasImage = (content: string) => parseContent(content).some(({ type }) => type === 'image')

export const mentionsUser = (content: string, userId: UUID | null) =>
  userId !== null && content.includes(mentionToken(userId))
