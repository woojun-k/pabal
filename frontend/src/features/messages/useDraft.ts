import { useCallback, useState } from 'react'

/* 쓰고 있는 글. 입력창이 원본을 갖고, content는 바뀔 때마다 받아 둔 사본이다 */
export function useDraft() {
  const [content, setContent] = useState('')
  const [source, setSource] = useState({ content: '' })

  /* 입력창의 내용을 통째로 바꾼다 */
  const replaceDraft = useCallback((next: string) => {
    setContent(next)
    setSource({ content: next })
  }, [])

  return { content: content.trim(), source, changeDraft: setContent, replaceDraft }
}
