import { sleep } from '@/shared/utils/sleep'

const notes = [
  { frequency: 880, startsAt: 0 },
  { frequency: 1174.7, startsAt: 0.12 },
]
const noteSeconds = 0.3
const totalSeconds = 0.42
const volume = 0.15
const sampleRate = 22_050
const headerBytes = 44
const playTimeoutMs = 1_000

const sampleAt = (time: number) =>
  notes.reduce((sum, { frequency, startsAt }) => {
    const elapsed = time - startsAt
    if (elapsed < 0 || elapsed > noteSeconds) {
      return sum
    }
    /* 시작과 끝에서 소리가 튀지 않게 한다 */
    const envelope = Math.min(1, elapsed / 0.01) * (1 - elapsed / noteSeconds) ** 2
    return sum + Math.sin(2 * Math.PI * frequency * elapsed) * envelope * volume
  }, 0)

/* 16bit mono WAV */
const createWav = () => {
  const sampleCount = Math.floor(sampleRate * totalSeconds)
  const dataBytes = sampleCount * 2
  const view = new DataView(new ArrayBuffer(headerBytes + dataBytes))
  const writeText = (offset: number, text: string) =>
    [...text].forEach((char, index) => view.setUint8(offset + index, char.charCodeAt(0)))

  writeText(0, 'RIFF')
  view.setUint32(4, headerBytes - 8 + dataBytes, true)
  writeText(8, 'WAVEfmt ')
  view.setUint32(16, 16, true)
  view.setUint16(20, 1, true)
  view.setUint16(22, 1, true)
  view.setUint32(24, sampleRate, true)
  view.setUint32(28, sampleRate * 2, true)
  view.setUint16(32, 2, true)
  view.setUint16(34, 16, true)
  writeText(36, 'data')
  view.setUint32(40, dataBytes, true)
  for (let index = 0; index < sampleCount; index += 1) {
    view.setInt16(headerBytes + index * 2, sampleAt(index / sampleRate) * 0x7fff, true)
  }
  return new Blob([view], { type: 'audio/wav' })
}

/* AudioContext는 만드는 동안 화면을 멈추고 오디오 장치를 기다린다. 장치가 응답하지 않으면 10초까지 걸려 쓰지 않는다 */
let audio: HTMLAudioElement | null = null

/* 소리를 냈는지 돌려준다. 브라우저는 사용자가 페이지를 한 번 누르기 전에는 소리를 막는다 */
export const playSound = async (): Promise<boolean> => {
  audio ??= new Audio(URL.createObjectURL(createWav()))
  audio.currentTime = 0

  const played = audio.play().then(
    () => true,
    () => false,
  )
  return Promise.race([played, sleep(playTimeoutMs).then(() => false)])
}
