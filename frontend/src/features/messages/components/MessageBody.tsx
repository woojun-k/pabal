import { MentionText } from '@/features/users/components/MentionText'
import type { UUID } from '@/shared/types/api'
import { mentionToken, parseContent } from '@/shared/utils/mentions'
import { InlineImage } from './InlineImage'

type MessageBodyProps = {
  chatRoomId: UUID
  content: string
}

/* 본문의 글과 멘션, 사진을 입력창에 쓴 그대로 보여 준다 */
export function MessageBody({ chatRoomId, content }: MessageBodyProps) {
  return parseContent(content).map((part, index) => {
    switch (part.type) {
      case 'text':
        return part.text
      case 'mention':
        return <MentionText key={index} content={mentionToken(part.userId)} />
      case 'image':
        return <InlineImage key={index} chatRoomId={chatRoomId} image={part} />
    }
  })
}
