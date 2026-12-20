import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './app/App.tsx'
import { env } from './shared/config/env.ts'

const enableMockBackend = async () => {
  // 빌드할 때 mock을 명시한 경우에만 MSW와 그 의존성을 배포한다.
  const mode = import.meta.env.DEV ? env.backendMode : import.meta.env.VITE_BACKEND_MODE
  if (mode !== 'mock') {
    return
  }

  const { worker } = await import('./mocks/browser.ts')
  await worker.start({
    onUnhandledFrame: 'bypass',
  })
}

const render = () => {
  createRoot(document.getElementById('root')!).render(
    <StrictMode>
      <App />
    </StrictMode>,
  )
}

/* 한글 글꼴은 글자 묶음마다 파일이 나뉘어 있어, 처음 쓰는 글자를 입력하면 다른 글꼴로 보였다가 바뀌며 흔들린다.
   입력과 본문에 쓰는 굵기를 미리 모두 받아 둔다. 한 번 받은 파일은 브라우저가 보관한다 */
const preloadKoreanFont = () => {
  const syllables = Array.from({ length: 0xd7a3 - 0xac00 + 1 }, (_, index) => String.fromCharCode(0xac00 + index))
  const jamo = Array.from({ length: 0x3163 - 0x3131 + 1 }, (_, index) => String.fromCharCode(0x3131 + index))

  /* 받지 못해도 대체 글꼴로 보이므로 넘어간다 */
  document.fonts.load("400 1em 'IBM Plex Sans KR'", [...syllables, ...jamo].join('')).catch(() => {})
}

void enableMockBackend().then(render)
preloadKoreanFont()
