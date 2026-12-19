import { convertQwertyToHangul, disassemble, getChoseong } from 'es-hangul'

const withoutSpaces = (value: string) => value.replace(/\s/g, '')

/* 글자를 자모로 풀어 비교한다. 입력하는 중인 '회으'나 '각'이 '회의'와 '가곡'에 들어맞는다 */
export const includesJamo = (text: string, keyword: string) =>
  disassemble(text.toLowerCase()).includes(disassemble(keyword.toLowerCase()))

const matchesChoseong = (text: string, keyword: string) => {
  /* 초성을 이어서 치면 입력기가 ㄱㅅ을 ㄳ처럼 한 글자로 묶는다 */
  const consonants = disassemble(withoutSpaces(keyword))
  return /^[ㄱ-ㅎ]+$/.test(consonants) && withoutSpaces(getChoseong(text)).includes(consonants)
}

/* 이름에서 찾는다. 글자가 그대로 들어 있는 것을 먼저 보여 주고, 맞는 것이 없으면 영문 자판으로 친 한글로 본다 */
export const searchByName = <TItem>(items: TItem[], nameOf: (item: TItem) => string, keyword: string): TItem[] => {
  const isExact = (item: TItem) => nameOf(item).toLowerCase().includes(keyword.toLowerCase())
  const find = (value: string) =>
    items.filter((item) => includesJamo(nameOf(item), value) || matchesChoseong(nameOf(item), value))

  const found = find(keyword)
  if (found.length > 0) {
    return [...found.filter(isExact), ...found.filter((item) => !isExact(item))]
  }

  return /[a-z]/i.test(keyword) ? find(convertQwertyToHangul(keyword)) : []
}

/* 한글로 끝나면 마지막 글자를 뺀다. 남는 글자가 없거나 한글로 끝나지 않으면 null */
export const withoutLastHangul = (keyword: string) =>
  /[ㄱ-ㅣ가-힣]$/.test(keyword) ? keyword.slice(0, -1).trim() || null : null
