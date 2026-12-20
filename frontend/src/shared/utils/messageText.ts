/* 파일만 보낸 메시지는 본문이 비어 있으므로, 한 줄로 줄여 보여 주는 곳에서는 대신할 말이 필요하다 */
export const contentOrFileLabel = (content: string) => content || '[파일]'
