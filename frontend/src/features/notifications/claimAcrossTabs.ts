import { sleep } from '@/shared/utils/sleep'

const heldHere = new Set<string>()

/* 같은 브라우저의 탭 가운데 먼저 부른 하나만 true를 받고, holdMs 동안 나머지는 false를 받는다.
   Web Locks는 탭이 닫히면 저절로 풀린다. HTTPS나 localhost가 아니면 쓸 수 없어 이 탭 안에서만 거른다 */
export const claimAcrossTabs = (name: string, holdMs: number): Promise<boolean> => {
  if (!('locks' in navigator)) {
    if (heldHere.has(name)) {
      return Promise.resolve(false)
    }
    heldHere.add(name)
    void sleep(holdMs).then(() => heldHere.delete(name))
    return Promise.resolve(true)
  }

  return new Promise((resolve, reject) => {
    navigator.locks
      .request(name, { ifAvailable: true }, async (lock) => {
        resolve(lock !== null)
        if (lock) {
          await sleep(holdMs)
        }
      })
      .catch(reject)
  })
}
