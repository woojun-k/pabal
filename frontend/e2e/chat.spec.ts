import { crc32, deflateSync } from 'node:zlib'
import { expect, test, type BrowserContext, type Locator, type Page, type WebSocketRoute } from '@playwright/test'

type ChatUser = { page: Page; userId: string; tenantId: string }

const websocketUrl = /\/websocket$/

/* 로그인 정보는 탭마다 따로 저장되므로 한 context의 두 탭으로 두 사용자를 만든다 */
const signIn = async (
  context: BrowserContext,
  name: string,
  tenantId?: string,
  userId?: string,
): Promise<ChatUser> => {
  const page = await context.newPage()
  await page.goto('/settings')
  /* 이미 떠 있던 개발 서버가 mock 모드면 백엔드를 거치지 않고 통과하므로 먼저 확인한다 */
  await expect(page.getByRole('main').getByText('real', { exact: true })).toBeVisible()

  const tenantInput = page.getByLabel('Tenant ID')
  if (tenantId) {
    await tenantInput.fill(tenantId)
  } else {
    await page.getByRole('button', { name: '새 tenant' }).click()
    await expect(tenantInput).not.toHaveValue('')
  }

  if (userId) {
    await page.getByLabel('User ID').fill(userId)
  }
  await page.getByLabel('이름').fill(name)
  await page.getByRole('button', { name: 'Issue local token' }).click()
  await expect(page.getByText('Token ready')).toBeVisible()

  return {
    page,
    userId: await page.getByLabel('User ID').inputValue(),
    tenantId: await tenantInput.inputValue(),
  }
}

const firstMessage = '첫인사'

/* page의 로그인 정보로 API를 직접 부른다 */
const callApi = (page: Page, method: string, path: string, body: unknown) =>
  page.evaluate(
    async ({ method, path, body }) => {
      const response = await fetch(`/api/v1${path}`, {
        method,
        headers: {
          Authorization: `Bearer ${sessionStorage.getItem('pabal.local.accessToken')}`,
          'Content-Type': 'application/json',
        },
        body: JSON.stringify(body),
      })
      const text = await response.text()

      if (!response.ok) {
        throw new Error(`${method} ${path}: ${response.status} ${text}`)
      }

      return text ? JSON.parse(text) : null
    },
    { method, path, body },
  )

const startDirect = async (page: Page, participantId: string, participantName: string) => {
  await page.getByRole('button', { name: '메시지', exact: true }).click()
  await page.getByRole('button', { name: '새 대화' }).click()
  await page.getByLabel('상대방 사용자 ID').fill(participantId)
  await page.getByRole('button', { name: '대화 열기' }).click()
  await expect(page.getByRole('heading', { name: participantName }).first()).toBeVisible()
}

/* 방은 첫 메시지와 함께 만들어진다. 상대가 그 메시지를 읽은 상태에서 시작한다 */
const openDirectRoom = async (context: BrowserContext) => {
  const alice = await signIn(context, '가온')
  const bob = await signIn(context, '나래', alice.tenantId)
  const first = await callApi(alice.page, 'POST', '/chat-rooms/direct', {
    participantId: bob.userId,
    clientMessageId: crypto.randomUUID(),
    content: firstMessage,
  })
  const roomPath = `/rooms/${first.chatRoomId}`
  await callApi(bob.page, 'PUT', `/chat-rooms/${first.chatRoomId}/read-state`, { lastReadMessageId: first.messageId })
  await alice.page.goto(roomPath)
  await expect(message(alice.page, firstMessage)).toBeVisible()

  return { alice: alice.page, bob: bob.page, roomPath, tenantId: alice.tenantId }
}

const composer = (page: Page) => page.getByRole('textbox', { name: /에 메시지 보내기$/ })

const message = (page: Page, text: string) =>
  page.getByRole('article').filter({ hasText: text })

const send = async (page: Page, text: string) => {
  await composer(page).fill(text)
  await composer(page).press('Enter')
  await expect(message(page, text)).toBeVisible()
}

/* 말풍선은 저장되기 전에 먼저 보이므로 서버의 응답까지 기다린다 */
const sendAndStore = async (page: Page, text: string) => {
  const stored = page.waitForResponse(
    (response) =>
      response.request().method() === 'POST' && /\/(messages|direct)$/.test(response.url()) && response.ok(),
  )
  await send(page, text)
  await stored
}

/* 화면으로 하나씩 보내면 오래 걸리므로 page의 로그인 정보로 API를 직접 부른다 */
const sendMany = (page: Page, roomPath: string, from: number, to: number) =>
  page.evaluate(
    async ({ roomId, from, to }) => {
      const headers = {
        Authorization: `Bearer ${sessionStorage.getItem('pabal.local.accessToken')}`,
        'Content-Type': 'application/json',
      }

      for (let index = from; index <= to; index += 1) {
        const body = JSON.stringify({ clientMessageId: crypto.randomUUID(), content: `메시지 ${index}번` })
        const response = await fetch(`/api/v1/chat-rooms/${roomId}/messages`, { method: 'POST', headers, body })

        if (!response.ok) {
          throw new Error(`메시지 ${index}번을 보내지 못했습니다: ${response.status}`)
        }
      }
    },
    { roomId: roomPath.split('/').at(-1), from, to },
  )

/* 화면 밖의 메시지도 읽어야 하므로 보이는 글자가 아니라 textContent를 쓴다 */
const messageNumbers = async (page: Page) =>
  (await page.getByRole('article').allTextContents())
    .filter((text) => !text.includes(firstMessage))
    .map((text) => Number(text.match(/메시지 (\d+)번/)?.[1]))

const range = (from: number, to: number) =>
  Array.from({ length: to - from + 1 }, (_, index) => from + index)

const scrollMessages = async (page: Page, deltaY: number) => {
  await page.getByLabel('메시지 목록').hover()
  await page.mouse.wheel(0, deltaY)
}

/* 이 뒤에 연 실시간 연결을 끊고, 되돌릴 때까지 다시 연결하지 못하게 한다 */
const controlConnection = async (page: Page) => {
  const sockets: WebSocketRoute[] = []
  let isBlocked = false
  await page.routeWebSocket(websocketUrl, async (socket) => {
    if (isBlocked) {
      await socket.close()
      return
    }
    socket.connectToServer()
    sockets.push(socket)
  })

  return {
    drop: async () => {
      isBlocked = true
      await Promise.all(sockets.map((socket) => socket.close()))
    },
    restore: () => {
      isBlocked = false
    },
  }
}

const roomRow = (page: Page, name: string) =>
  page.getByRole('region', { name: '채팅방' }).getByRole('button', { name })

test('두 사용자가 주고받은 메시지와 변경이 새로고침 없이 보인다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.goto(roomPath)
  await expect(composer(bob)).toBeVisible()

  /* 이어서 보낸 메시지에는 이름이 나오지 않는다 */
  await expect(message(bob, firstMessage)).toContainText('가온')
  await send(alice, '안녕')
  await expect(message(bob, '안녕')).toBeVisible()
  await send(bob, '반가워')
  await expect(message(alice, '반가워')).toContainText('나래')

  await message(alice, '안녕').hover()
  await message(alice, '안녕').getByRole('button', { name: '수정' }).click()
  await alice.getByRole('textbox', { name: '메시지 수정' }).fill('안녕하세요')
  await alice.getByRole('button', { name: '저장' }).click()
  await expect(message(bob, '안녕하세요')).toContainText('수정됨')

  await message(bob, '반가워').hover()
  await message(bob, '반가워').getByRole('button', { name: '삭제' }).click()
  await expect(message(alice, '삭제된 메시지입니다')).toBeVisible()
  await expect(message(alice, '반가워')).toHaveCount(0)

  await alice.reload()
  await expect(message(alice, '안녕하세요')).toContainText('수정됨')
  await expect(message(alice, '삭제된 메시지입니다')).toBeVisible()
})

test('멘션과 반응이 상대에게 전달된다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.goto('/rooms')
  await expect(roomRow(bob, '가온')).toContainText(firstMessage)

  await composer(alice).pressSequentially('@나')
  await alice.getByRole('option', { name: '나래' }).click()
  await composer(alice).pressSequentially('확인 부탁해요')
  await composer(alice).press('Enter')

  await expect(roomRow(bob, '가온')).toContainText('@나래 확인 부탁해요')
  await expect(roomRow(bob, '가온')).toContainText('나를 멘션함')

  await roomRow(bob, '가온').click()
  await expect(bob).toHaveURL(roomPath)
  await expect(roomRow(bob, '가온')).not.toContainText('나를 멘션함')

  const received = message(bob, '확인 부탁해요')
  await received.hover()
  await received.getByRole('button', { name: '반응', exact: true }).click()
  await bob.getByRole('button', { name: '좋아요' }).click()

  const reaction = message(alice, '확인 부탁해요').getByRole('button', { name: '👍 반응 1명' })
  await expect(reaction).toHaveAttribute('aria-pressed', 'false')
  await reaction.click()
  await expect(received.getByRole('button', { name: '👍 반응 2명' })).toBeVisible()
})

test('방을 보다가 다른 화면으로 옮기면 그 방의 새 메시지를 알린다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.getByRole('button', { name: '메시지', exact: true }).click()
  await roomRow(bob, '가온').click()
  await expect(composer(bob)).toBeVisible()
  await send(alice, '안녕')
  await expect(message(bob, '안녕')).toBeVisible()

  await bob.getByRole('button', { name: '연락처', exact: true }).click()
  await expect(bob).toHaveURL('/contacts')
  await send(alice, '보고 있나요')

  const contact = bob.getByRole('region', { name: '연락처' }).getByRole('button', { name: '가온' })
  await expect(contact).toContainText('보고 있나요')
  await expect(contact).toContainText('1개 안 읽음')
  await expect(bob.locator('[data-slot="toast"]')).toHaveText('가온보고 있나요')

  const readStatuses: number[] = []
  bob.on('response', (response) => {
    if (response.url().endsWith('/read-state')) {
      readStatuses.push(response.status())
    }
  })
  /* 읽음 처리가 끝나기 전에 메시지 목록을 다시 받아도 한 번만 보내야 한다 */
  const reloaded = bob.waitForResponse((response) => /\/messages(\?|$)/.test(response.url()))
  await bob.route(/\/read-state$/, async (route) => {
    await reloaded
    await bob.waitForTimeout(300)
    await route.continue()
  })
  await bob.getByRole('button', { name: '메시지', exact: true }).first().click()
  await expect(bob).toHaveURL(roomPath)
  await expect(message(bob, '보고 있나요')).toBeVisible()
  await expect(roomRow(bob, '가온')).not.toContainText('안 읽음')
  await bob.waitForLoadState('networkidle')
  expect(readStatuses).toEqual([204])
})

test('같은 메시지 event가 다시 와도 한 번만 읽음 처리한다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.routeWebSocket(websocketUrl, (socket) => {
    const server = socket.connectToServer()
    server.onMessage((frame) => {
      socket.send(frame)
      if (frame.includes('MESSAGE_SENT')) {
        socket.send(frame)
      }
    })
  })
  await bob.goto(roomPath)
  await expect(composer(bob)).toBeVisible()

  let readRequests = 0
  bob.on('request', (request) => {
    if (request.url().endsWith('/read-state')) {
      readRequests += 1
    }
  })
  await send(alice, '안녕')
  await expect(message(bob, '안녕')).toBeVisible()
  await send(alice, '반가워')
  await expect(message(bob, '반가워')).toBeVisible()
  await bob.waitForLoadState('networkidle')
  expect(readRequests).toBe(2)
})

test('보고 있는 방의 새 메시지가 event보다 목록에 먼저 들어와도 읽음 처리한다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  const tenantId = await alice.evaluate(() => sessionStorage.getItem('pabal.local.tenantId') ?? '')
  const bobId = await bob.evaluate(() => sessionStorage.getItem('pabal.local.userId') ?? '')
  const heldFrames: (() => void)[] = []
  await bob.routeWebSocket(websocketUrl, (socket) => {
    const server = socket.connectToServer()
    server.onMessage((frame) => {
      if (frame.includes('MESSAGE_SENT')) {
        heldFrames.push(() => socket.send(frame))
      } else {
        socket.send(frame)
      }
    })
  })
  await bob.goto(roomPath)
  await expect(composer(bob)).toBeVisible()

  await sendAndStore(alice, '안녕')
  await expect.poll(() => heldFrames.length).toBe(1)
  /* 새 대화가 생기면 목록을 다시 읽는다 */
  const carol = await signIn(context, '다온', tenantId)
  await startDirect(carol.page, bobId, '나래')
  await send(carol.page, '안녕하세요')
  await expect(roomRow(bob, '가온')).toContainText('안 읽음')

  heldFrames.forEach((release) => release())
  await expect(roomRow(bob, '가온')).not.toContainText('안 읽음')
})

const connectionStatus = (page: Page, status: string) =>
  page.getByRole('heading', { name: status, exact: true })

test('이미 접속해 있던 상대에게 새 1:1 대화의 첫 메시지가 새로고침 없이 보인다', async ({ context }) => {
  const alice = await signIn(context, '가온')
  const bob = await signIn(context, '나래', alice.tenantId)
  await expect(connectionStatus(bob.page, 'connected')).toBeVisible()
  await bob.page.getByRole('button', { name: '메시지', exact: true }).click()
  await expect(bob.page.getByRole('region', { name: '채팅방' })).toBeVisible()

  await startDirect(alice.page, bob.userId, '나래')
  await send(alice.page, '처음 뵙겠습니다')

  await expect(roomRow(bob.page, '가온')).toContainText('처음 뵙겠습니다')
  await roomRow(bob.page, '가온').click()
  await expect(message(bob.page, '처음 뵙겠습니다')).toContainText('가온')

  await send(alice.page, '잘 부탁드려요')
  await expect(message(bob.page, '잘 부탁드려요')).toBeVisible()
})

test('새 1:1 대화가 만든 사람의 다른 탭에도 새로고침 없이 보인다', async ({ context }) => {
  const alice = await signIn(context, '가온')
  const bob = await signIn(context, '나래', alice.tenantId)
  const otherTab = await signIn(context, '가온', alice.tenantId, alice.userId)
  await expect(connectionStatus(otherTab.page, 'connected')).toBeVisible()
  await otherTab.page.getByRole('button', { name: '메시지', exact: true }).click()

  await startDirect(alice.page, bob.userId, '나래')
  await send(alice.page, '처음 뵙겠습니다')

  await expect(roomRow(otherTab.page, '나래')).toContainText('처음 뵙겠습니다')
})

test('연결이 끊긴 동안 만들어진 대화가 다시 연결되면 보인다', async ({ context }) => {
  const alice = await signIn(context, '가온')
  const bob = await signIn(context, '나래', alice.tenantId)
  await expect(connectionStatus(bob.page, 'connected')).toBeVisible()
  await bob.page.getByRole('button', { name: 'Disconnect' }).click()
  await expect(connectionStatus(bob.page, 'disconnected')).toBeVisible()

  await startDirect(alice.page, bob.userId, '나래')
  await sendAndStore(alice.page, '처음 뵙겠습니다')

  await bob.page.getByRole('button', { name: 'Connect', exact: true }).click()
  await expect(connectionStatus(bob.page, 'connected')).toBeVisible()
  await bob.page.getByRole('button', { name: '메시지', exact: true }).click()
  await expect(roomRow(bob.page, '가온')).toContainText('처음 뵙겠습니다')

  await send(alice.page, '잘 부탁드려요')
  await expect(roomRow(bob.page, '가온')).toContainText('잘 부탁드려요')
})

test('첫 메시지를 보내야 1:1 대화방이 생긴다', async ({ context }) => {
  const alice = await signIn(context, '가온')
  const bob = await signIn(context, '나래', alice.tenantId)
  await expect(connectionStatus(bob.page, 'connected')).toBeVisible()
  await bob.page.getByRole('button', { name: '메시지', exact: true }).click()
  let createRequests = 0
  alice.page.on('request', (request) => {
    if (request.url().endsWith('/chat-rooms/direct')) {
      createRequests += 1
    }
  })

  await startDirect(alice.page, bob.userId, '나래')
  await alice.page.reload()
  await composer(alice.page).fill('안녕')
  expect(createRequests).toBe(0)
  await bob.page.reload()
  await expect(bob.page.getByRole('region', { name: '채팅방' })).toContainText('채널 새로고침')
  await expect(roomRow(bob.page, '가온')).toHaveCount(0)

  /* 방을 만들지 못하면 쓰던 글을 남겨 다시 보낼 수 있게 한다 */
  await alice.page.route('**/chat-rooms/direct', (route) => route.fulfill({ status: 503, json: {} }))
  await composer(alice.page).press('Enter')
  await expect(alice.page.getByText('메시지를 보내지 못했습니다')).toBeVisible()
  await expect(composer(alice.page)).toHaveText('안녕')
  await alice.page.unroute('**/chat-rooms/direct')

  await composer(alice.page).press('Enter')
  await expect(message(alice.page, '안녕')).toHaveCount(1)
  await expect(alice.page).toHaveURL(/\/rooms\/[0-9a-f-]{36}$/)
  await expect(roomRow(bob.page, '가온')).toContainText('안녕')

  /* 이미 방이 있으면 그 방을 연다 */
  const roomUrl = alice.page.url()
  await alice.page.goto('/rooms')
  await startDirect(alice.page, bob.userId, '나래')
  await expect(alice.page).toHaveURL(roomUrl)
  await expect(message(alice.page, '안녕')).toBeVisible()
})

test('첫 메시지를 보내는 동안에는 사라질 글을 더 쓰지 못한다', async ({ context }) => {
  const alice = await signIn(context, '가온')
  const bob = await signIn(context, '나래', alice.tenantId)
  await startDirect(alice.page, bob.userId, '나래')
  let respond = () => {}
  const canRespond = new Promise<void>((resolve) => {
    respond = resolve
  })
  await alice.page.route('**/chat-rooms/direct', async (route) => {
    await canRespond
    await route.continue()
  })

  await composer(alice.page).fill('안녕')
  const sending = alice.page.waitForRequest('**/chat-rooms/direct')
  await composer(alice.page).press('Enter')
  await sending
  await composer(alice.page).pressSequentially('하세요')
  await expect(composer(alice.page)).toHaveText('안녕')
  await alice.page.getByRole('button', { name: '멘션' }).click()
  await expect(composer(alice.page)).toHaveText('안녕')

  respond()
  await expect(message(alice.page, '안녕')).toBeVisible()
  await composer(alice.page).fill('이어서 쓰는 글')
  await expect(composer(alice.page)).toHaveText('이어서 쓰는 글')
})

test('새 대화를 쓰는 동안 상대가 먼저 보내도 쓰던 글을 지우지 않는다', async ({ context }) => {
  const alice = await signIn(context, '가온')
  const bob = await signIn(context, '나래', alice.tenantId)
  await startDirect(alice.page, bob.userId, '나래')
  await composer(alice.page).fill('먼저 쓰던 글')

  await startDirect(bob.page, alice.userId, '가온')
  await send(bob.page, '제가 먼저 보냈어요')
  await expect(roomRow(alice.page, '나래')).toContainText('제가 먼저 보냈어요')
  await expect(composer(alice.page)).toHaveText('먼저 쓰던 글')

  await composer(alice.page).press('Enter')
  await expect(message(alice.page, '제가 먼저 보냈어요')).toBeVisible()
  await expect(message(alice.page, '먼저 쓰던 글')).toBeVisible()
  await expect(message(bob.page, '먼저 쓰던 글')).toBeVisible()
})

test('열어 둔 방에서 연결이 끊긴 동안의 메시지와 변경이 다시 연결되면 보인다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await send(alice, '안녕')
  const connection = await controlConnection(bob)
  await bob.goto(roomPath)
  await expect(message(bob, '안녕')).toBeVisible()
  await send(alice, '연결 확인')
  await expect(message(bob, '연결 확인')).toBeVisible()

  await connection.drop()
  await message(alice, '안녕').hover()
  await message(alice, '안녕').getByRole('button', { name: '수정' }).click()
  await alice.getByRole('textbox', { name: '메시지 수정' }).fill('안녕하세요')
  await alice.getByRole('button', { name: '저장' }).click()
  await expect(message(alice, '안녕하세요')).toContainText('수정됨')
  await sendAndStore(alice, '끊긴 동안 보낸 메시지')
  await expect(message(bob, '끊긴 동안 보낸 메시지')).toHaveCount(0)

  await connection.restore()
  await expect(message(bob, '끊긴 동안 보낸 메시지')).toBeVisible({ timeout: 15_000 })
  await expect(message(bob, '안녕하세요')).toContainText('수정됨')
  await expect(roomRow(bob, '가온')).toContainText('끊긴 동안 보낸 메시지')
  await expect(roomRow(bob, '가온')).not.toContainText('안 읽음')
})

test('위로 스크롤하면 이전 메시지가 대화의 시작까지 이어진다', async ({ context }) => {
  /* 한 페이지보다 많은 메시지를 만드느라 오래 걸린다 */
  test.slow()
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await sendMany(alice, roomPath, 1, 70)
  await bob.bringToFront()
  await bob.goto(roomPath)
  await expect(message(bob, '메시지 70번')).toBeInViewport()

  await expect(async () => {
    await scrollMessages(bob, -1500)
    await expect(bob.getByText('대화의 시작입니다')).toBeInViewport({ timeout: 100 })
  }).toPass({ timeout: 20_000 })
  expect(await messageNumbers(bob)).toEqual(range(1, 70))
})

test('메시지가 보내지는 동안과 보내진 뒤에 대화의 위치가 흔들리지 않는다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.close()
  await sendMany(alice, roomPath, 1, 30)
  await alice.bringToFront()
  await expect(message(alice, '메시지 30번')).toBeInViewport()

  let respond = () => {}
  const canRespond = new Promise<void>((resolve) => {
    respond = resolve
  })
  /* MESSAGE_SENT가 먼저 확정하지 못하도록 요청이 서버에 닿기 전에 붙잡는다 */
  await alice.route(/\/messages$/, async (route) => {
    await canRespond
    await route.continue()
  })

  await send(alice, '보내는 메시지')
  const sending = message(alice, '보내는 메시지').getByText('보내는 중')
  await expect(sending).toHaveCount(1)
  await expect(message(alice, '보내는 메시지')).toBeInViewport({ ratio: 1 })
  const positionWhileSending = await message(alice, '메시지 30번').boundingBox()

  respond()
  await expect(sending).toHaveCount(0)
  expect(await message(alice, '메시지 30번').boundingBox()).toEqual(positionWhileSending)
})

test('맨 아래를 보는 동안 반응이 달려도 마지막 메시지가 흔들리지 않는다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.close()
  await sendMany(alice, roomPath, 1, 30)
  await alice.bringToFront()
  await expect(message(alice, '메시지 30번')).toBeInViewport({ ratio: 1 })

  /* 잠깐 밀렸다가 돌아오는 것도 찾도록 프레임마다 위치를 기록한다 */
  const positions = await message(alice, '메시지 30번').evaluateHandle((element) => {
    const tops = new Set<number>()
    const record = () => {
      tops.add(Math.round(element.getBoundingClientRect().top))
      requestAnimationFrame(record)
    }
    record()
    return tops
  })
  const target = message(alice, '메시지 27번')
  await target.hover()
  await target.getByRole('button', { name: '반응', exact: true }).click()
  await alice.getByRole('button', { name: '좋아요' }).click()
  await expect(target.getByRole('button', { name: '👍 반응 1명' })).toBeVisible()
  await alice.waitForTimeout(500)
  expect(await positions.evaluate((tops) => [...tops])).toHaveLength(1)
})

test('상대가 입력하는 동안에만 입력 중이라고 보여 준다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.goto(roomPath)
  await expect(composer(bob)).toBeVisible()
  await sendAndStore(alice, '안녕')
  await expect(message(alice, '안녕')).toBeVisible()
  const position = await message(alice, '안녕').boundingBox()
  const typing = alice.getByText('나래님이 입력 중입니다')

  /* 구독하기 전에 시작한 입력은 받지 못하므로 보일 때까지 입력한다 */
  await expect(async () => {
    await composer(bob).pressSequentially('안')
    await expect(typing).toBeVisible({ timeout: 500 })
  }).toPass({ timeout: 10_000 })
  expect(await message(alice, '안녕').boundingBox()).toEqual(position)
  await expect(bob.getByText('입력 중입니다')).toHaveCount(0)

  /* 계속 입력하는 동안에는 사라지지 않는다 */
  for (let index = 0; index < 8; index += 1) {
    await bob.waitForTimeout(1_000)
    await composer(bob).pressSequentially('녕')
    await expect(typing).toBeVisible({ timeout: 1 })
  }

  /* 멈추면 사라지고, 다시 입력하면 나타난다 */
  await expect(typing).toHaveCount(0)
  await composer(bob).pressSequentially('하세요')
  await expect(typing).toBeVisible()

  await composer(bob).press('Enter')
  await expect(message(alice, '하세요')).toBeVisible()
  await expect(typing).toHaveCount(0, { timeout: 1_000 })
})

test('지난 대화를 읽던 중 받은 메시지는 자리를 지키고, 보낸 메시지는 맨 아래로 내려가 보여 준다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await sendMany(alice, roomPath, 1, 30)
  await bob.bringToFront()
  await bob.goto(roomPath)
  await expect(message(bob, '메시지 30번')).toBeInViewport()
  await scrollMessages(bob, -10_000)
  await expect(message(bob, '메시지 1번')).toBeInViewport()

  await sendMany(alice, roomPath, 31, 31)
  await expect(message(bob, '메시지 31번')).toHaveCount(1)
  await expect(message(bob, '메시지 1번')).toBeInViewport()

  await send(bob, '확인했어요')
  await expect(message(bob, '확인했어요')).toBeInViewport()

  await sendMany(alice, roomPath, 32, 32)
  await expect(message(bob, '메시지 32번')).toBeInViewport()
})

test('지난 대화를 읽던 중 많은 메시지를 놓쳐도 자리를 지키고 아래로 이어진다', async ({ context }) => {
  /* 한 페이지보다 많은 메시지를 만드느라 오래 걸린다 */
  test.slow()
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await sendMany(alice, roomPath, 1, 30)
  const connection = await controlConnection(bob)
  await bob.bringToFront()
  await bob.goto(roomPath)
  await expect(message(bob, '메시지 30번')).toBeInViewport()
  await scrollMessages(bob, -10_000)
  await expect(message(bob, '메시지 1번')).toBeInViewport()

  await connection.drop()
  await sendMany(alice, roomPath, 31, 90)
  await bob.bringToFront()
  await connection.restore()
  await expect(message(bob, '메시지 90번')).toHaveCount(1, { timeout: 15_000 })
  await expect(message(bob, '메시지 1번')).toBeInViewport()

  await expect(async () => {
    await scrollMessages(bob, 600)
    await expect(message(bob, '메시지 90번')).toBeInViewport({ timeout: 100 })
  }).toPass({ timeout: 30_000 })
  expect(await messageNumbers(bob)).toEqual(range(1, 90))
})

test('연결이 끊긴 동안 바뀐 오래된 메시지도 다시 연결되면 반영된다', async ({ context }) => {
  /* 한 페이지보다 많은 메시지를 만드느라 오래 걸린다 */
  test.slow()
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await sendAndStore(alice, '고칠 메시지')
  await sendAndStore(alice, '지울 메시지')
  await sendMany(alice, roomPath, 1, 130)
  const connection = await controlConnection(bob)
  await bob.bringToFront()
  await bob.goto(roomPath)
  await expect(message(bob, '메시지 130번')).toBeInViewport()
  await expect(async () => {
    await scrollMessages(bob, -1500)
    await expect(message(bob, '고칠 메시지')).toBeInViewport({ timeout: 100 })
  }).toPass({ timeout: 20_000 })

  await connection.drop()
  await message(alice, '고칠 메시지').hover()
  await message(alice, '고칠 메시지').getByRole('button', { name: '수정' }).click()
  await alice.getByRole('textbox', { name: '메시지 수정' }).fill('고친 메시지')
  await alice.getByRole('button', { name: '저장' }).click()
  await expect(message(alice, '고친 메시지')).toContainText('수정됨')
  await message(alice, '지울 메시지').hover()
  await message(alice, '지울 메시지').getByRole('button', { name: '삭제' }).click()
  await expect(message(alice, '삭제된 메시지입니다')).toBeVisible()

  await connection.restore()
  await expect(message(bob, '고친 메시지')).toContainText('수정됨', { timeout: 15_000 })
  await expect(message(bob, '지울 메시지')).toHaveCount(0)
  await expect(message(bob, '고친 메시지')).toBeInViewport()
})

test('이전 메시지를 읽지 못하면 스크롤하지 않아도 다시 읽는다', async ({ context }) => {
  /* 한 페이지보다 많은 메시지를 만드느라 오래 걸린다 */
  test.slow()
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await sendMany(alice, roomPath, 1, 70)
  const olderMessages = /\/messages\?.*cursor=/
  await bob.route(olderMessages, (route) => route.abort())
  await bob.bringToFront()
  await bob.goto(roomPath)
  await expect(message(bob, '메시지 70번')).toBeInViewport()
  await scrollMessages(bob, -10_000)
  await expect(bob.getByText('메시지를 불러오지 못해 다시 시도합니다')).toBeInViewport()

  await bob.unroute(olderMessages)
  await expect(message(bob, '메시지 20번')).toHaveCount(1, { timeout: 10_000 })
  await expect(bob.getByText('메시지를 불러오지 못해 다시 시도합니다')).toHaveCount(0)
})

const expiredNotice = (page: Page) => page.getByText('로그인이 만료되었습니다')

test('서버가 받지 않는 token이면 설정 화면으로 보낸다', async ({ context }) => {
  const { page } = await signIn(context, '가온')
  await page.evaluate(() => {
    const key = 'pabal.local.accessToken'
    sessionStorage.setItem(key, `${sessionStorage.getItem(key)}x`)
  })

  await page.goto('/rooms')

  await expect(page).toHaveURL('/settings')
  await expect(expiredNotice(page)).toBeVisible()
})

test('연결이 끊긴 사이 token이 만료되면 다시 연결하기를 멈추고 설정 화면으로 보낸다', async ({ context }) => {
  const { alice, roomPath } = await openDirectRoom(context)
  let isExpired = false
  let rejectedConnections = 0
  const sockets: WebSocketRoute[] = []
  await alice.routeWebSocket(websocketUrl, (socket) => {
    const server = socket.connectToServer()
    sockets.push(socket)
    socket.onMessage((frame) => {
      if (isExpired && frame.includes('CONNECT')) {
        rejectedConnections += 1
        socket.send('ERROR\nmessage:token expired\n\n\0')
      } else {
        server.send(frame)
      }
    })
  })
  await alice.goto(roomPath)
  await expect(composer(alice)).toBeVisible()
  await sendAndStore(alice, '안녕')

  isExpired = true
  await alice.route(/\/api\/v1\//, (route) => route.fulfill({ status: 401, json: {} }))
  await Promise.all(sockets.map((socket) => socket.close()))

  await expect(alice).toHaveURL('/settings', { timeout: 15_000 })
  await expect(expiredNotice(alice)).toBeVisible()
  /* 다시 연결하는 간격인 5초보다 오래 기다린다 */
  await alice.waitForTimeout(6_000)
  expect(rejectedConnections).toBe(1)
})

test('다시 연결하는 중에 로그인 정보를 지우면 연결하지 않는다', async ({ context }) => {
  const { page } = await signIn(context, '가온')
  const release: (() => void)[] = []
  await page.routeWebSocket(websocketUrl, (socket) => {
    const server = socket.connectToServer()
    server.onMessage((frame) => {
      if (frame.includes('RECEIPT')) {
        release.push(() => socket.send(frame))
      } else {
        socket.send(frame)
      }
    })
  })
  await page.reload()
  await expect(connectionStatus(page, 'connected')).toBeVisible()
  /* 발급 시각이 초 단위라 바로 발급하면 같은 token이 나올 수 있다 */
  await page.waitForTimeout(1_100)

  await page.getByRole('button', { name: 'Issue local token' }).click()
  await expect.poll(() => release.length).toBe(1)
  await page.getByRole('button', { name: 'Clear' }).click()
  await expect(page.getByText('No token')).toBeVisible()
  release.forEach((send) => send())

  await page.waitForTimeout(2_000)
  await expect(connectionStatus(page, 'disconnected')).toBeVisible()
})

test('수정 응답이 삭제보다 늦게 와도 삭제된 메시지가 되살아나지 않는다', async ({ context }) => {
  const { alice } = await openDirectRoom(context)
  await sendAndStore(alice, '지울 메시지')
  let respond = () => {}
  const canRespond = new Promise<void>((resolve) => {
    respond = resolve
  })
  let editedPath = ''
  await alice.route(/\/messages\/[^/]+$/, async (route) => {
    if (route.request().method() !== 'PATCH') {
      return route.continue()
    }
    const response = await route.fetch()
    editedPath = new URL(route.request().url()).pathname
    await canRespond
    await route.fulfill({ response })
  })

  await message(alice, '지울 메시지').hover()
  await message(alice, '지울 메시지').getByRole('button', { name: '수정' }).click()
  await alice.getByRole('textbox', { name: '메시지 수정' }).fill('고친 메시지')
  await alice.getByRole('button', { name: '저장' }).click()
  await expect.poll(() => editedPath).not.toBe('')
  await alice.evaluate(async (path) => {
    await fetch(path, {
      method: 'DELETE',
      headers: { Authorization: `Bearer ${sessionStorage.getItem('pabal.local.accessToken')}` },
    })
  }, editedPath)
  await expect(message(alice, '삭제된 메시지입니다')).toBeVisible()

  const edited = alice.waitForResponse((response) => response.request().method() === 'PATCH')
  respond()
  await edited
  await alice.waitForTimeout(500)
  await expect(message(alice, '삭제된 메시지입니다')).toBeVisible()
})

/* 메시지 목록만 503으로 응답한다. 대화방 목록과 읽음 처리는 그대로 서버로 간다 */
const failMessageLists = async (page: Page) => {
  const messageLists = /\/messages(\?|$)/
  let failures = 0
  await page.route(messageLists, (route) => {
    if (route.request().method() !== 'GET') {
      return route.continue()
    }
    failures += 1
    return route.fulfill({ status: 503, json: {} })
  })

  return {
    failures: () => failures,
    restore: () => page.unroute(messageLists),
  }
}

const countReadRequests = (page: Page) => {
  let count = 0
  page.on('request', (request) => {
    if (request.url().endsWith('/read-state')) {
      count += 1
    }
  })

  return () => count
}

test('다시 연결했을 때 놓친 메시지를 받지 못하면 받을 때까지 읽음 처리하지 않는다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  const connection = await controlConnection(bob)
  await bob.goto(roomPath)
  await expect(composer(bob)).toBeVisible()
  await send(alice, '연결 확인')
  await expect(message(bob, '연결 확인')).toBeVisible()
  await bob.waitForLoadState('networkidle')
  const readRequests = countReadRequests(bob)

  await connection.drop()
  await sendAndStore(alice, '놓친 메시지')
  const messageLists = await failMessageLists(bob)
  await connection.restore()
  await expect.poll(messageLists.failures, { timeout: 15_000 }).toBeGreaterThan(0)
  await expect(roomRow(bob, '가온')).toContainText('1개 안 읽음')

  /* 뒤에 온 메시지를 읽음 처리하면 그 앞의 놓친 메시지도 읽은 것이 된다 */
  await sendAndStore(alice, '연결된 뒤의 메시지')
  await expect(message(bob, '연결된 뒤의 메시지')).toBeVisible()
  await expect(roomRow(bob, '가온')).toContainText('2개 안 읽음')
  expect(readRequests()).toBe(0)

  await connection.drop()
  await messageLists.restore()
  await connection.restore()
  await expect(message(bob, '놓친 메시지')).toBeVisible({ timeout: 15_000 })
  await expect(roomRow(bob, '가온')).not.toContainText('안 읽음')
})

test('방을 열 때 메시지를 받지 못하면 읽음 처리하지 않는다', async ({ context }) => {
  const { alice, bob } = await openDirectRoom(context)
  await bob.getByRole('button', { name: '메시지', exact: true }).click()
  await sendAndStore(alice, '안녕')
  await expect(roomRow(bob, '가온')).toContainText('1개 안 읽음')
  const readRequests = countReadRequests(bob)
  const messageLists = await failMessageLists(bob)

  await roomRow(bob, '가온').click()
  await expect.poll(messageLists.failures).toBeGreaterThan(0)
  await bob.waitForLoadState('networkidle')
  await expect(roomRow(bob, '가온')).toContainText('1개 안 읽음')
  expect(readRequests()).toBe(0)

  await messageLists.restore()
  await bob.getByRole('button', { name: '연락처', exact: true }).click()
  await bob.getByRole('button', { name: '메시지', exact: true }).first().click()
  await expect(message(bob, '안녕')).toBeVisible()
  await expect(roomRow(bob, '가온')).not.toContainText('안 읽음')
})

test('늦게 도착한 대화방 목록이 그동안 받은 메시지를 되돌리지 않는다', async ({ context }) => {
  const { alice, bob } = await openDirectRoom(context)
  await bob.getByRole('button', { name: '메시지', exact: true }).click()
  await sendAndStore(alice, '첫 메시지')
  await expect(roomRow(bob, '가온')).toContainText('1개 안 읽음')
  await bob.waitForLoadState('networkidle')

  let respond = () => {}
  const canRespond = new Promise<void>((resolve) => {
    respond = resolve
  })
  let isHeld = false
  await bob.route(/\/chat-rooms$/, async (route) => {
    const response = await route.fetch()
    isHeld = true
    await canRespond
    await route.fulfill({ response })
  })
  await bob.getByRole('button', { name: '채널 새로고침' }).click()
  await expect.poll(() => isHeld).toBe(true)

  await sendAndStore(alice, '둘째 메시지')
  await expect(roomRow(bob, '가온')).toContainText('둘째 메시지')
  await expect(roomRow(bob, '가온')).toContainText('2개 안 읽음')

  respond()
  await expect(bob.getByRole('button', { name: '채널 새로고침' })).toBeEnabled()
  await expect(roomRow(bob, '가온')).toContainText('둘째 메시지')
  await expect(roomRow(bob, '가온')).toContainText('2개 안 읽음')
})

test('메시지를 읽은 뒤 실시간 연결이 되기 전에 온 메시지도 보인다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await sendAndStore(alice, '안녕')
  let connect = () => {}
  const canConnect = new Promise<void>((resolve) => {
    connect = resolve
  })
  await bob.routeWebSocket(websocketUrl, async (socket) => {
    await canConnect
    socket.connectToServer()
  })
  await bob.goto(roomPath)
  await expect(message(bob, '안녕')).toBeVisible()

  await sendAndStore(alice, '연결 전에 온 메시지')
  connect()
  await expect(message(bob, '연결 전에 온 메시지')).toBeVisible()
  await expect(roomRow(bob, '가온')).not.toContainText('안 읽음')
})

const searchInput = (page: Page) => page.getByRole('dialog').getByRole('combobox')

const searchResult = (page: Page, text: string) => page.getByRole('option').filter({ hasText: text })

test('방 안에서 찾은 오래된 메시지를 누르면 그 자리로 이동하고 앞뒤 대화가 이어진다', async ({ context }) => {
  /* 한 페이지보다 많은 메시지를 만드느라 오래 걸린다 */
  test.slow()
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await sendMany(alice, roomPath, 1, 160)
  await bob.bringToFront()
  await bob.goto(roomPath)
  await expect(message(bob, '메시지 160번')).toBeInViewport()
  await expect(message(bob, '메시지 40번')).toHaveCount(0)

  await bob.getByRole('button', { name: '메시지 검색' }).click()
  await searchInput(bob).fill('시지 40번')
  await expect(bob.getByRole('option')).toHaveCount(1)
  await searchResult(bob, '메시지 40번').click()

  await expect(bob.getByRole('dialog')).toHaveCount(0)
  await expect(message(bob, '메시지 40번')).toBeInViewport()
  /* 가까운 빈 구간을 마저 읽은 뒤에도 자리를 지킨다 */
  await bob.waitForLoadState('networkidle')
  await expect(message(bob, '메시지 40번')).toBeInViewport()

  /* 다른 곳을 보다가 같은 메시지를 다시 골라도 이동한다 */
  await bob.getByRole('button', { name: 'Scroll to end' }).click()
  await expect(message(bob, '메시지 160번')).toBeInViewport()
  await bob.getByRole('button', { name: '메시지 검색' }).click()
  await searchInput(bob).fill('시지 40번')
  await expect(searchResult(bob, '메시지 40번')).toBeVisible()
  await searchInput(bob).press('Enter')
  await expect(message(bob, '메시지 40번')).toBeInViewport()

  await expect(async () => {
    await scrollMessages(bob, 600)
    await expect(message(bob, '메시지 160번')).toBeInViewport({ timeout: 100 })
  }).toPass({ timeout: 30_000 })
  const numbers = await messageNumbers(bob)
  expect(numbers).toEqual(range(numbers[0], 160))
})

test('단축키로 대화방 이름이나 모든 방의 메시지를 찾아 이동한다', async ({ context }) => {
  test.slow()
  const { alice, bob, roomPath } = await openDirectRoom(context)
  const tenantId = await alice.evaluate(() => sessionStorage.getItem('pabal.local.tenantId') ?? '')
  const bobId = await bob.evaluate(() => sessionStorage.getItem('pabal.local.userId') ?? '')
  const carol = await signIn(context, '다온', tenantId)
  await startDirect(carol.page, bobId, '나래')
  await sendAndStore(carol.page, '주간회의록을 올렸어요')
  await callApi(alice, 'POST', `/chat-rooms/${roomPath.split('/').at(-1)}/messages`, {
    clientMessageId: crypto.randomUUID(),
    content: `<@${bobId}> 회의를 미뤄요`,
  })
  await sendAndStore(alice, '회의 비밀번호')
  await message(alice, '회의 비밀번호').hover()
  await message(alice, '회의 비밀번호').getByRole('button', { name: '삭제' }).click()
  await expect(message(alice, '삭제된 메시지입니다')).toBeVisible()

  await bob.bringToFront()
  await bob.goto('/contacts')
  await expect(bob.getByRole('main').getByText('가온')).toBeVisible()
  await bob.keyboard.press('Control+K')
  await searchInput(bob).fill('회의')
  await expect(searchResult(bob, '회의')).toHaveCount(2)
  await expect(searchResult(bob, '@나래 회의를 미뤄요')).toContainText('가온')
  await searchResult(bob, '주간회의록을 올렸어요').click()
  await expect(message(bob, '주간회의록을 올렸어요')).toBeInViewport()

  await bob.keyboard.press('Control+K')
  await searchInput(bob).fill('가온')
  await expect(searchResult(bob, '가온')).toHaveCount(1)
  await searchInput(bob).press('Enter')
  await expect(bob).toHaveURL(roomPath)
  await expect(bob.getByRole('dialog')).toHaveCount(0)
})

test('검색 결과가 많으면 나눠서 불러온다', async ({ context }) => {
  const { alice, roomPath } = await openDirectRoom(context)
  await sendMany(alice, roomPath, 1, 45)

  await alice.getByRole('button', { name: '검색 또는 점프' }).click()
  await searchInput(alice).fill('메시지')
  const results = searchResult(alice, '메시지')
  const more = alice.getByRole('button', { name: '이전 메시지 더 보기' })
  await expect(results).toHaveCount(20)
  await more.click()
  await expect(results).toHaveCount(40)
  await more.click()
  await expect(results).toHaveCount(45)
  await expect(more).toHaveCount(0)
  expect((await results.allTextContents()).map((text) => Number(text.match(/메시지 (\d+)번/)?.[1]))).toEqual(
    range(1, 45).reverse(),
  )

  await searchInput(alice).fill('없는 내용')
  await expect(alice.getByText('맞는 결과가 없습니다.')).toBeVisible()
})

test('초성이나 입력 중인 글자로도 찾는다', async ({ context }) => {
  const { alice, bob } = await openDirectRoom(context)
  await sendAndStore(alice, '주간회의록을 올렸어요')
  await sendAndStore(alice, '회식은 다음에 해요')

  await bob.bringToFront()
  await bob.goto('/contacts')
  await expect(bob.getByRole('main').getByText('가온')).toBeVisible()
  await bob.keyboard.press('Control+K')
  const rooms = bob.getByRole('group', { name: '대화방', exact: true }).getByRole('option')
  /* 초성, 입력 중인 글자, 영문 자판으로 친 가온 */
  for (const keyword of ['ㄱㅇ', '가오', 'rkdhs']) {
    await searchInput(bob).fill(keyword)
    await expect(rooms).toHaveText(['가온'])
  }
  await searchInput(bob).fill('ㄴㄹ')
  await expect(rooms).toHaveCount(0)

  const messages = bob.getByRole('group', { name: '메시지', exact: true }).getByRole('option')
  await searchInput(bob).fill('회으')
  await expect(messages).toHaveCount(1)
  await expect(messages).toContainText('주간회의록을 올렸어요')
  await searchInput(bob).fill('회가')
  await expect(bob.getByText('맞는 결과가 없습니다.')).toBeVisible()
})

type AlertRecord = {
  isAway: boolean
  rings: number
  notifications: { title: string; body?: string; tag?: string; silent?: boolean | null; instance: Notification }[]
}

/* 브라우저 안에서는 배너와 소리를 확인할 수 없으므로 브라우저에 맡긴 것까지만 본다.
   Playwright의 탭은 모두 focus가 있는 것으로 보이므로 다른 곳을 보는 상태도 여기서 만든다 */
const recordAlerts = (page: Page) =>
  page.addInitScript(() => {
    const record: AlertRecord = { isAway: false, rings: 0, notifications: [] }
    Object.assign(window, { alertRecord: record })
    document.hasFocus = () => !record.isAway

    window.Notification = class extends Notification {
      constructor(title: string, options?: NotificationOptions) {
        super(title, options)
        const { body, tag, silent } = options ?? {}
        if (tag !== 'pabal.enabled') {
          record.notifications.push({ title, body, tag, silent, instance: this })
        }
      }
    }

    const { play } = HTMLMediaElement.prototype
    HTMLMediaElement.prototype.play = async function () {
      await play.call(this)
      record.rings += 1
    }
  })

const alertRecord = (page: Page) =>
  page.evaluate(() => {
    const { rings, notifications } = (window as unknown as { alertRecord: AlertRecord }).alertRecord
    return {
      rings,
      notifications: notifications.map(({ title, body, tag, silent }) => ({ title, body, tag, silent })),
    }
  })

const notificationBodies = async (page: Page) => (await alertRecord(page)).notifications.map(({ body }) => body)

const setAway = (page: Page, isAway: boolean) =>
  page.evaluate((isAway) => {
    ;(window as unknown as { alertRecord: AlertRecord }).alertRecord.isAway = isAway
  }, isAway)

const systemSwitch = (page: Page) => page.getByRole('switch', { name: '시스템 알림' })
const soundSwitch = (page: Page) => page.getByRole('switch', { name: '알림 소리' })

/* 소리는 페이지를 누른 뒤에만 나므로, 설정을 바꾼 뒤에는 새로 열지 않고 화면의 버튼으로 옮긴다 */
const openRoomFromSettings = async (page: Page, name: string) => {
  await page.getByRole('button', { name: '메시지', exact: true }).click()
  await roomRow(page, name).click()
  await expect(composer(page)).toBeVisible()
}

/* 알림을 켠 나래가 가온과의 대화방을 열어 둔다 */
const openRoomWithAlerts = async (context: BrowserContext) => {
  await context.grantPermissions(['notifications'])
  const room = await openDirectRoom(context)
  await recordAlerts(room.bob)
  await room.bob.goto('/settings')
  await expect(systemSwitch(room.bob)).not.toBeChecked()
  await systemSwitch(room.bob).click()
  await expect(systemSwitch(room.bob)).toBeChecked()
  await openRoomFromSettings(room.bob, '가온')

  return room
}

test('다른 곳을 보는 동안 온 메시지는 열어 둔 방이라도 소리와 시스템 알림으로 알린다', async ({ context }) => {
  const { alice, bob, roomPath } = await openRoomWithAlerts(context)

  await sendAndStore(alice, '보고 있을 때')
  await expect(message(bob, '보고 있을 때')).toBeVisible()
  await setAway(bob, true)
  await sendAndStore(alice, '안 보고 있을 때')

  await expect.poll(() => alertRecord(bob)).toEqual({
    rings: 1,
    notifications: [
      { title: '가온', body: '안 보고 있을 때', tag: `pabal.room.${roomPath.split('/').at(-1)}`, silent: true },
    ],
  })
  /* 열어 둔 방은 가려져 있어도 지금처럼 읽음 처리한다 */
  await expect(roomRow(bob, '가온')).not.toContainText('안 읽음')
})

test('시스템 알림은 멘션을 이름으로 보여 주고, 누르면 그 방을 연다', async ({ context }) => {
  const { alice, bob, roomPath } = await openRoomWithAlerts(context)
  await bob.getByRole('button', { name: '연락처', exact: true }).click()
  await expect(bob).toHaveURL('/contacts')
  await setAway(bob, true)

  await composer(alice).pressSequentially('@나')
  await alice.getByRole('option', { name: '나래' }).click()
  await composer(alice).pressSequentially('확인 부탁해요')
  await composer(alice).press('Enter')
  await expect.poll(() => notificationBodies(bob)).toEqual(['@나래 확인 부탁해요'])

  await bob.evaluate(() =>
    (window as unknown as { alertRecord: AlertRecord }).alertRecord.notifications[0].instance.dispatchEvent(
      new Event('click'),
    ),
  )
  await expect(bob).toHaveURL(roomPath)
  await expect(message(bob, '확인 부탁해요')).toBeVisible()
})

test('브라우저가 아직 소리를 막는 탭에서는 시스템 알림의 소리로 대신한다', async ({ context }) => {
  const { alice, bob } = await openRoomWithAlerts(context)
  /* page.evaluate는 사용자가 누른 것으로 처리되어 소리가 풀리므로 브라우저의 거부를 흉내 낸다 */
  await bob.evaluate(() => {
    HTMLMediaElement.prototype.play = () => Promise.reject(new DOMException('', 'NotAllowedError'))
  })
  await setAway(bob, true)

  await sendAndStore(alice, '안녕')

  await expect.poll(() => alertRecord(bob)).toMatchObject({ rings: 0, notifications: [{ body: '안녕', silent: false }] })
})

test('메시지가 몰려 와도 소리는 한 번만 낸다', async ({ context }) => {
  const { alice, bob, roomPath } = await openRoomWithAlerts(context)
  await setAway(bob, true)

  await sendMany(alice, roomPath, 1, 3)

  await expect.poll(() => notificationBodies(bob)).toEqual(['메시지 1번', '메시지 2번', '메시지 3번'])
  expect((await alertRecord(bob)).rings).toBe(1)
})

/* 대화방에 없어서 이름을 새로 조회해야 하는 사용자. finish를 부를 때까지 page에는 응답이 오지 않는다 */
const holdUnknownUser = async (context: BrowserContext, page: Page, tenantId: string) => {
  const { userId } = await signIn(context, '다온', tenantId)
  let finish = () => {}
  const canRespond = new Promise<void>((resolve) => {
    finish = resolve
  })
  await page.route(`**/users/${userId}`, async (route) => {
    await canRespond
    await route.continue()
  })
  return { mention: `<@${userId}>`, finish, requested: page.waitForRequest(`**/users/${userId}`) }
}

const sendByApi = (page: Page, roomPath: string, content: string) =>
  callApi(page, 'POST', `/chat-${roomPath.slice(1)}/messages`, { clientMessageId: crypto.randomUUID(), content })

test('이름을 늦게 받은 메시지가 나중에 온 메시지의 시스템 알림을 덮지 않는다', async ({ context }) => {
  const { alice, bob, roomPath, tenantId } = await openRoomWithAlerts(context)
  const held = await holdUnknownUser(context, bob, tenantId)
  /* 뒤에 있는 탭은 timer가 느려진다 */
  await bob.bringToFront()
  await setAway(bob, true)

  await sendByApi(alice, roomPath, `${held.mention} 먼저`)
  await held.requested
  await sendByApi(alice, roomPath, '나중')
  await expect(message(bob, '나중')).toBeVisible()
  /* 이름을 기다리지 않는 메시지라면 이미 알렸을 시간 */
  await bob.waitForTimeout(1_000)
  held.finish()

  await expect.poll(() => notificationBodies(bob)).toEqual(['@다온 먼저', '나중'])
})

test('알림을 준비하는 동안 그 대화방으로 돌아오면 알리지 않는다', async ({ context }) => {
  const { alice, bob, roomPath, tenantId } = await openRoomWithAlerts(context)
  const held = await holdUnknownUser(context, bob, tenantId)
  /* 뒤에 있는 탭은 timer가 느려진다 */
  await bob.bringToFront()
  await setAway(bob, true)

  await sendByApi(alice, roomPath, `${held.mention} 돌아와서 읽은 글`)
  await held.requested
  await setAway(bob, false)
  held.finish()
  await expect(message(bob, '@다온 돌아와서 읽은 글')).toBeVisible()
  /* 알렸다면 이미 소리와 알림이 나갔을 시간 */
  await bob.waitForTimeout(1_500)

  expect(await alertRecord(bob)).toEqual({ rings: 0, notifications: [] })
})

test('시스템 알림과 소리를 따로 끄고, 새로고침해도 설정이 남는다', async ({ context }) => {
  const { alice, bob } = await openRoomWithAlerts(context)
  await bob.getByRole('button', { name: '설정', exact: true }).click()
  await systemSwitch(bob).click()
  await bob.reload()
  await expect(systemSwitch(bob)).not.toBeChecked()
  await expect(soundSwitch(bob)).toBeChecked()

  await openRoomFromSettings(bob, '가온')
  await setAway(bob, true)
  await sendAndStore(alice, '소리만')
  /* 시스템 알림은 소리와 함께 나가므로 소리가 난 뒤에는 더 나오지 않는다 */
  await expect.poll(() => alertRecord(bob)).toEqual({ rings: 1, notifications: [] })

  await setAway(bob, false)
  await bob.getByRole('button', { name: '설정', exact: true }).click()
  await systemSwitch(bob).click()
  await soundSwitch(bob).click()
  await bob.reload()
  await expect(systemSwitch(bob)).toBeChecked()
  await expect(soundSwitch(bob)).not.toBeChecked()

  await openRoomFromSettings(bob, '가온')
  await setAway(bob, true)
  await sendAndStore(alice, '알림만')
  await expect.poll(() => alertRecord(bob)).toMatchObject({
    rings: 0,
    notifications: [{ body: '알림만', silent: true }],
  })
})

test('여러 탭을 열어도 한 탭만 알리고, 한 탭에서 보고 있으면 알리지 않는다', async ({ context }) => {
  const { alice, bob, roomPath } = await openRoomWithAlerts(context)
  const session = await bob.evaluate(() => ({ ...sessionStorage }))
  const otherTab = await context.newPage()
  await recordAlerts(otherTab)
  await otherTab.addInitScript((session) => Object.assign(sessionStorage, session), session)
  await otherTab.goto(roomPath)
  await expect(message(otherTab, firstMessage)).toBeVisible()
  await otherTab.waitForLoadState('networkidle')
  const bodies = async () => [...(await notificationBodies(bob)), ...(await notificationBodies(otherTab))].sort()

  await setAway(otherTab, true)
  await sendAndStore(alice, '1 한 탭에서 보는 중')
  await expect(message(otherTab, '1 한 탭에서 보는 중')).toBeVisible()
  await setAway(bob, true)
  await sendAndStore(alice, '2 아무 탭도 안 봄')
  await expect.poll(bodies).toEqual(['2 아무 탭도 안 봄'])
  await setAway(bob, false)
  await sendAndStore(alice, '3 다시 보는 중')
  await expect(message(otherTab, '3 다시 보는 중')).toBeVisible()
  await setAway(bob, true)
  await sendAndStore(alice, '4 다시 안 봄')
  await expect.poll(bodies).toEqual(['2 아무 탭도 안 봄', '4 다시 안 봄'])
})

const messageActions = (sent: Locator) => sent.locator('[data-slot=message-actions]')

/* 말풍선 아래 끝에서 버튼 줄까지의 거리 */
const actionsGap = async (sent: Locator) => {
  const bubble = await sent.locator('[data-slot=bubble-content]').boundingBox()
  const actions = await messageActions(sent).locator('> div').boundingBox()
  if (!bubble || !actions) {
    throw new Error('메시지나 버튼이 보이지 않습니다')
  }
  return actions.y - (bubble.y + bubble.height)
}

test('메시지 버튼은 말풍선 바로 아래에 나오고, 대화를 밀지 않는다', async ({ context }) => {
  const { alice } = await openDirectRoom(context)
  for (const text of ['짧은 글', '길게 쓴 글 '.repeat(40).trim(), '마지막 글']) {
    await sendAndStore(alice, text)
  }
  const viewport = alice.getByLabel('메시지 목록')
  const height = () => viewport.evaluate((element) => element.scrollHeight)
  const before = await height()

  for (const text of ['짧은 글', '길게 쓴 글', '마지막 글']) {
    const sent = message(alice, text)
    /* 앞 메시지의 버튼이 이 메시지를 가리지 않게 한다 */
    await alice.mouse.move(0, 0)
    await sent.locator('[data-slot=bubble-content]').hover()
    await expect(messageActions(sent)).toHaveCSS('opacity', '1')
    expect(await actionsGap(sent)).toBeCloseTo(4, 0)
    expect(await height()).toBe(before)
  }

  /* 다음 메시지로 옮기는 동안 버튼이 다음 메시지 뒤에 깔려 보이지 않는다 */
  const first = message(alice, '짧은 글')
  await first.locator('[data-slot=bubble-content]').hover()
  await first.evaluate((article) => {
    const actions = article.querySelector('[data-slot=message-actions]')!
    const { x, width, bottom } = actions.getBoundingClientRect()
    const record = window as unknown as { hiddenFrames: number; frames: number }
    record.hiddenFrames = 0
    record.frames = 0
    const check = () => {
      record.frames += 1
      const isOnTop = actions.contains(document.elementFromPoint(x + width / 2, bottom - 4))
      if (getComputedStyle(actions).opacity !== '0' && !isOnTop) {
        record.hiddenFrames += 1
      }
      requestAnimationFrame(check)
    }
    requestAnimationFrame(check)
  })
  await alice.waitForTimeout(100)
  const next = await message(alice, '길게 쓴 글').locator('[data-slot=bubble-content]').boundingBox()
  await alice.mouse.move((next?.x ?? 0) + 20, (next?.y ?? 0) + (next?.height ?? 0) - 10)
  await expect(messageActions(first)).toHaveCSS('opacity', '0')
  await alice.waitForTimeout(300)
  const record = await alice.evaluate(() => {
    const { hiddenFrames, frames } = window as unknown as { hiddenFrames: number; frames: number }
    return { hiddenFrames, frames }
  })
  expect(record.frames).toBeGreaterThan(10)
  expect(record.hiddenFrames).toBe(0)

  /* 다음 메시지를 가린 채로도 누를 수 있다 */
  await first.locator('[data-slot=bubble-content]').hover()
  await first.getByRole('button', { name: '답글', exact: true }).click()
  await expect(alice.getByRole('group', { name: '답글 원문' })).toContainText('짧은 글')
})

test('반응과 첨부파일이 있어도 버튼은 말풍선에 붙어 나오고, 그 위에서는 나오지 않는다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.goto(roomPath)
  await fileInput(alice).setInputFiles(textFile('회의록.txt', '내용'))
  await expect(sendButton(alice)).toBeEnabled()
  await sendAndStore(alice, '파일을 보냅니다')
  await sendAndStore(alice, '반응을 받을 글')

  for (const page of [alice, bob]) {
    const withFile = message(page, '파일을 보냅니다')
    await withFile.locator('[data-slot=bubble-content]').hover()
    await expect(messageActions(withFile)).toHaveCSS('opacity', '1')
    expect(await actionsGap(withFile)).toBeCloseTo(4, 0)
    /* 글보다 파일이 넓어도 글, 버튼, 파일이 보낸 쪽 끝에 나란히 있다 */
    const edges = await withFile
      .locator('[data-slot=bubble-content], [data-slot=message-actions], [data-slot=message-files]')
      .evaluateAll((elements, isMine) => elements.map((element) => element.getBoundingClientRect()[isMine ? 'right' : 'left']), page === alice)
    expect(edges).toHaveLength(3)
    expect(Math.max(...edges) - Math.min(...edges)).toBeLessThan(1)
    await page.mouse.move(0, 0)
    await withFile.getByRole('button', { name: /내려받기$/ }).hover({ position: { x: 150, y: 45 } })
    await expect(messageActions(withFile)).toHaveCSS('opacity', '0')

    const reacted = message(page, '반응을 받을 글')
    await reacted.locator('[data-slot=bubble-content]').hover()
    await reacted.getByRole('button', { name: '반응', exact: true }).click()
    await page.getByRole('button', { name: '좋아요' }).click()
    const reaction = reacted.getByRole('button', { name: /^👍 반응/ })
    await expect(reaction).toHaveAttribute('aria-pressed', 'true')
    await page.mouse.move(0, 0)
    await reaction.hover()
    await expect(messageActions(reacted)).toHaveCSS('opacity', '0')

    /* 반응 옆 같은 줄에 나와서 반응을 가리지 않고, 반응을 지나가도 누를 수 있다 */
    await reacted.locator('[data-slot=bubble-content]').hover()
    await expect(messageActions(reacted)).toHaveCSS('opacity', '1')
    expect(await actionsGap(reacted)).toBeCloseTo(4, 0)
    const pill = await reaction.boundingBox()
    const actions = await messageActions(reacted).boundingBox()
    if (!pill || !actions) {
      throw new Error('반응이나 버튼이 보이지 않습니다')
    }
    expect(actions.x >= pill.x + pill.width || actions.x + actions.width <= pill.x).toBe(true)
    await page.mouse.move(pill.x + pill.width / 2, pill.y + pill.height / 2)
    await reacted.getByRole('button', { name: '답글', exact: true }).click()
    await expect(page.getByRole('group', { name: '답글 원문' })).toContainText('반응을 받을 글')
  }
})

test('브라우저가 알림을 막았으면 스위치 대신 푸는 방법을 보여 준다', async ({ context }) => {
  const { page } = await signIn(context, '가온')
  await expect(systemSwitch(page)).toBeVisible()

  /* Playwright의 권한 API에는 차단이 없다 */
  const browser = await context.newCDPSession(page)
  const { targetInfo } = await browser.send('Target.getTargetInfo')
  await browser.send('Browser.setPermission', {
    permission: { name: 'notifications' },
    setting: 'denied',
    origin: new URL(page.url()).origin,
    browserContextId: targetInfo.browserContextId,
  })

  await expect(page.getByText('브라우저가 이 사이트의 알림을 차단했습니다')).toBeVisible()
  await expect(systemSwitch(page)).toHaveCount(0)
  await expect(soundSwitch(page)).toBeChecked()
})

test('화면 안의 알림은 보낸 사람과 메시지를 보여 주고, 누르면 그 방을 연다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  const toasts = bob.locator('[data-slot="toast"]')

  await sendAndStore(alice, '점심 먹을까요?')
  await expect(toasts).toHaveText('가온점심 먹을까요?')
  await toasts.locator('[data-slot="toast-close"]').click()
  await expect(toasts).toHaveCount(0)
  await expect(bob).toHaveURL('/settings')

  await composer(alice).pressSequentially('@나')
  await alice.getByRole('option', { name: '나래' }).click()
  await composer(alice).pressSequentially('확인 부탁해요')
  await composer(alice).press('Enter')
  await expect(toasts).toHaveText('가온 · 나를 멘션함@나래 확인 부탁해요')

  /* 제목만이 아니라 알림의 빈 곳을 눌러도 열린다 */
  await toasts.click({ position: { x: 8, y: 8 } })
  await expect(bob).toHaveURL(roomPath)
  await expect(message(bob, '확인 부탁해요')).toBeVisible()
  await expect(toasts).toHaveCount(0)
})

test('종 버튼으로 그 대화방의 알림만 끄고 켜며, 새로고침해도 설정이 남는다', async ({ context }) => {
  const { alice, bob } = await openRoomWithAlerts(context)
  const toasts = bob.locator('[data-slot="toast"]')
  const contact = bob.getByRole('region', { name: '연락처' }).getByRole('button', { name: '가온' })
  const turnOn = bob.getByRole('button', { name: '이 대화방 알림 켜기' })

  await bob.getByRole('button', { name: '이 대화방 알림 끄기' }).click()
  await expect(turnOn).toBeVisible()
  await bob.reload()
  await expect(turnOn).toHaveText('알림 꺼짐')
  await expect(roomRow(bob, '가온')).toContainText('알림 꺼짐')

  await bob.getByRole('button', { name: '연락처', exact: true }).click()
  await setAway(bob, true)
  await sendAndStore(alice, '끈 동안')
  await expect(contact).toContainText('끈 동안')
  await expect(contact).toContainText('1개 안 읽음')

  await bob.getByRole('button', { name: '설정', exact: true }).click()
  await expect(systemSwitch(bob)).toBeVisible()
  await openRoomFromSettings(bob, '가온')
  await turnOn.click()
  await expect(roomRow(bob, '가온')).not.toContainText('알림 꺼짐')
  await bob.getByRole('button', { name: '연락처', exact: true }).click()
  await sendAndStore(alice, '켠 뒤')
  await expect(toasts).toHaveText('가온켠 뒤')
  await expect.poll(() => notificationBodies(bob)).toEqual(['켠 뒤'])
})

test('새 1:1 대화의 첫 메시지도 한 번만 알리고, 누르면 그 방을 연다', async ({ context }) => {
  await context.grantPermissions(['notifications'])
  const { page: alice, tenantId } = await signIn(context, '가온')
  const { page: bob, userId: participantId } = await signIn(context, '나래', tenantId)
  await recordAlerts(bob)
  await bob.reload()
  await systemSwitch(bob).click()
  await expect(systemSwitch(bob)).toBeChecked()
  await setAway(bob, true)
  const toasts = bob.locator('[data-slot="toast"]')
  const sendDirect = (content: string) =>
    callApi(alice, 'POST', '/chat-rooms/direct', { participantId, clientMessageId: crypto.randomUUID(), content })

  const { chatRoomId } = await sendDirect('처음 뵙겠습니다')
  await expect(toasts).toHaveText('가온처음 뵙겠습니다')
  await expect.poll(() => alertRecord(bob)).toMatchObject({
    rings: 1,
    notifications: [{ title: '가온', body: '처음 뵙겠습니다' }],
  })

  await sendDirect('둘째 메시지')
  await expect(toasts).toHaveText('가온둘째 메시지')
  await expect.poll(() => notificationBodies(bob)).toEqual(['처음 뵙겠습니다', '둘째 메시지'])
  await expect(alice.locator('[data-slot="toast"]')).toHaveCount(0)

  await bob.evaluate(() =>
    (window as unknown as { alertRecord: AlertRecord }).alertRecord.notifications[0].instance.dispatchEvent(
      new Event('click'),
    ),
  )
  await expect(bob).toHaveURL(`/rooms/${chatRoomId}`)
})

test('다이렉트 메시지 목록을 접어 두어도 새 대화를 누르면 입력란이 보인다', async ({ context }) => {
  const { page } = await signIn(context, '가온')
  await page.getByRole('button', { name: '메시지', exact: true }).click()
  const participantInput = page.getByLabel('상대방 사용자 ID')
  const newDirect = page.getByRole('button', { name: '새 대화' })
  const group = page.getByRole('button', { name: '다이렉트 메시지' })

  await group.click()
  await newDirect.click()
  await expect(participantInput).toBeVisible()

  /* 입력란을 연 채로 접었다가 눌러도 닫히지 않고 다시 보인다 */
  await group.click()
  await expect(participantInput).toBeHidden()
  await newDirect.click()
  await expect(participantInput).toBeVisible()
  await newDirect.click()
  await expect(participantInput).toBeHidden()
})

test('없는 사용자나 자신과는 대화 화면을 열지 않는다', async ({ context }) => {
  const { page, userId, tenantId } = await signIn(context, '가온')
  const laterUserId = crypto.randomUUID()
  await page.getByRole('button', { name: '메시지', exact: true }).click()
  await expect(page).toHaveURL('/rooms')
  await page.getByRole('button', { name: '새 대화' }).click()
  const participantInput = page.getByLabel('상대방 사용자 ID')
  const open = page.getByRole('button', { name: '대화 열기' })

  await participantInput.fill(userId)
  await open.click()
  await expect(page.getByRole('alert')).toHaveText('자신에게는 메시지를 보낼 수 없습니다.')
  await participantInput.fill(laterUserId)
  await open.click()
  await expect(page.getByRole('alert')).toHaveText('사용자를 찾을 수 없습니다. ID를 확인하세요.')
  await expect(page).toHaveURL('/rooms')

  /* 주소로 바로 열어도 대화가 시작된 것처럼 보이지 않는다 */
  await page.goto(`/rooms/new/${laterUserId}`)
  await expect(page.getByText('사용자를 찾을 수 없습니다', { exact: true })).toBeVisible()
  await expect(page.getByText('대화의 시작입니다')).toHaveCount(0)

  /* 그사이 생긴 사용자는 새로고침하지 않아도 찾는다 */
  await signIn(context, '나래', tenantId, laterUserId)
  await page.getByRole('button', { name: '새 대화' }).click()
  await participantInput.fill(laterUserId)
  await open.click()
  await expect(composer(page)).toBeVisible()
  await expect(page.getByRole('heading', { name: '나래' }).first()).toBeVisible()
  await page.reload()
  await expect(page.getByRole('heading', { name: '나래' }).first()).toBeVisible()
})

const replyQuote = (page: Page) => page.locator('[data-slot="reply-quote"]')

test('답글을 쓰면 원문과 함께 보이고, 원문의 수정과 삭제가 반영된다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.goto(roomPath)
  await sendAndStore(alice, '점심 먹을까요?')
  const replyingTo = bob.getByRole('group', { name: '답글 원문' })
  const reply = bob.getByRole('button', { name: '답글', exact: true }).last()

  await message(bob, '점심 먹을까요?').hover()
  await reply.click()
  await expect(replyingTo).toContainText('가온점심 먹을까요?')
  await expect(composer(bob)).toBeFocused()
  await composer(bob).press('Escape')
  await expect(replyingTo).toHaveCount(0)

  await message(bob, '점심 먹을까요?').hover()
  await reply.click()
  await composer(bob).fill('좋아요')
  await composer(bob).press('Enter')
  await expect(replyingTo).toHaveCount(0)
  await expect(message(bob, '좋아요').locator(replyQuote(bob))).toContainText('가온점심 먹을까요?')
  await expect(message(alice, '좋아요').locator(replyQuote(alice))).toContainText('나점심 먹을까요?')

  /* 답글 다음에 보내는 메시지는 답글이 아니다 */
  await sendAndStore(bob, '열두 시에 봐요')
  await expect(message(bob, '열두 시에 봐요').locator(replyQuote(bob))).toHaveCount(0)

  const original = alice.getByRole('article').filter({ hasText: '점심 먹을까요?' }).first()
  await original.hover()
  await original.getByRole('button', { name: '수정' }).click()
  await alice.getByRole('textbox', { name: '메시지 수정' }).fill('저녁 먹을까요?')
  await alice.getByRole('button', { name: '저장' }).click()
  await expect(replyQuote(bob)).toContainText('저녁 먹을까요?')

  const edited = alice.getByRole('article').filter({ hasText: '저녁 먹을까요?' }).first()
  await edited.hover()
  await edited.getByRole('button', { name: '삭제' }).click()
  await expect(replyQuote(bob)).toContainText('삭제된 메시지입니다')
})

test('아직 읽지 않은 원문도 답글에 보여 주고, 누르면 원문으로 이동한다', async ({ context }) => {
  /* 한 페이지보다 많은 메시지를 만드느라 오래 걸린다 */
  test.slow()
  const { alice, bob, roomPath } = await openDirectRoom(context)
  const messagesPath = `/chat-${roomPath.slice(1)}/messages`
  const { messages } = await callApi(alice, 'GET', `${messagesPath}?size=1`, undefined)
  await sendMany(alice, roomPath, 1, 160)
  await callApi(alice, 'POST', `${messagesPath}/${messages[0].messageId}/replies`, {
    clientMessageId: crypto.randomUUID(),
    content: '처음 인사에 답합니다',
  })

  await bob.bringToFront()
  await bob.goto(roomPath)
  await expect(message(bob, '처음 인사에 답합니다')).toBeInViewport()
  await expect(replyQuote(bob)).toContainText(`가온${firstMessage}`)
  await expect(message(bob, '메시지 1번')).toHaveCount(0)

  await replyQuote(bob).click()
  await expect(message(bob, '메시지 1번').first()).toBeInViewport()
  await expect(bob.getByRole('article').first()).toContainText(firstMessage)
  await expect(bob.getByRole('article').first()).toBeInViewport()
})

test('원문을 읽는 동안 로그인 정보가 바뀌어도 답글의 원문을 다시 읽는다', async ({ context }) => {
  test.slow()
  const { alice, bob, roomPath } = await openDirectRoom(context)
  const messagesPath = `/chat-${roomPath.slice(1)}/messages`
  const { messages } = await callApi(alice, 'GET', `${messagesPath}?size=1`, undefined)
  await sendMany(alice, roomPath, 1, 60)
  await callApi(alice, 'POST', `${messagesPath}/${messages[0].messageId}/replies`, {
    clientMessageId: crypto.randomUUID(),
    content: '처음 인사에 답합니다',
  })
  let finish = () => {}
  const canRespond = new Promise<void>((resolve) => {
    finish = resolve
  })
  /* 로그인 정보가 바뀌기 전의 요청만 붙잡아 둔다 */
  await bob.route(
    `**/messages/${messages[0].messageId}`,
    async (route) => {
      await canRespond
      await route.continue()
    },
    { times: 1 },
  )

  await bob.goto(roomPath)
  await expect(replyQuote(bob)).toContainText('원문을 불러오는 중')
  await bob.getByRole('button', { name: '설정', exact: true }).click()
  const issued = bob.waitForResponse((response) => response.url().includes('token') && response.ok())
  await bob.getByRole('button', { name: 'Issue local token' }).click()
  await issued
  await expect(bob.getByText('Token ready')).toBeVisible()
  await bob.getByRole('button', { name: '메시지', exact: true }).click()
  await roomRow(bob, '가온').click()

  await expect(replyQuote(bob)).toContainText(`가온${firstMessage}`)
  finish()
})

test('원문을 읽는 동안 연결이 끊겼다 이어지면, 그사이 바뀐 원문을 답글에 보여 준다', async ({ context }) => {
  test.slow()
  const { alice, bob, roomPath } = await openDirectRoom(context)
  const messagesPath = `/chat-${roomPath.slice(1)}/messages`
  const { messages } = await callApi(alice, 'GET', `${messagesPath}?size=1`, undefined)
  const originalPath = `${messagesPath}/${messages[0].messageId}`
  /* 다시 연결하면 최근 100개를 읽으므로, 원문이 그보다 앞에 있게 한다 */
  await sendMany(alice, roomPath, 1, 120)
  await callApi(alice, 'POST', `${originalPath}/replies`, {
    clientMessageId: crypto.randomUUID(),
    content: '처음 인사에 답합니다',
  })
  let respond = () => {}
  const canRespond = new Promise<void>((resolve) => {
    respond = resolve
  })
  let hasRead = false
  /* 끊기기 전에 읽은 응답을 다시 연결한 뒤에 돌려준다 */
  await bob.route(
    `**${originalPath}`,
    async (route) => {
      const response = await route.fetch()
      hasRead = true
      await canRespond
      await route.fulfill({ response })
    },
    { times: 1 },
  )
  const connection = await controlConnection(bob)

  await bob.goto(roomPath)
  await expect(replyQuote(bob)).toContainText('원문을 불러오는 중')
  await expect.poll(() => hasRead).toBe(true)
  await connection.drop()
  await callApi(alice, 'PATCH', originalPath, { newContent: '고친 첫인사' })
  await sendAndStore(alice, '끊긴 동안 보낸 글')
  connection.restore()
  await expect(message(bob, '끊긴 동안 보낸 글')).toBeVisible({ timeout: 15_000 })

  /* 먼저 보낸 요청이 끝나지 않았어도 새로 읽고, 늦게 온 옛 응답은 버린다 */
  await expect(replyQuote(bob)).toContainText('고친 첫인사')
  const lateResponse = bob.waitForResponse(`**${originalPath}`)
  respond()
  await (await lateResponse).finished()
  await bob.evaluate(() => new Promise((resolve) => requestAnimationFrame(() => setTimeout(resolve))))
  await expect(replyQuote(bob)).toContainText('고친 첫인사')
})

test('원문을 읽는 동안 다른 방으로 옮겨 다시 연결해도, 돌아오면 답글의 원문을 보여 준다', async ({ context }) => {
  test.slow()
  const { alice, bob, roomPath, tenantId } = await openDirectRoom(context)
  const messagesPath = `/chat-${roomPath.slice(1)}/messages`
  const { messages } = await callApi(alice, 'GET', `${messagesPath}?size=1`, undefined)
  const originalId = messages[0].messageId
  await sendMany(alice, roomPath, 1, 60)
  await callApi(alice, 'POST', `${messagesPath}/${originalId}/replies`, {
    clientMessageId: crypto.randomUUID(),
    content: '처음 인사에 답합니다',
  })
  const carol = await signIn(context, '다솜', tenantId)
  const other = await callApi(bob, 'POST', '/chat-rooms/direct', {
    participantId: carol.userId,
    clientMessageId: crypto.randomUUID(),
    content: '다른 방',
  })
  let finish = () => {}
  const canRespond = new Promise<void>((resolve) => {
    finish = resolve
  })
  /* 끊기기 전의 요청과 다른 방으로 잘못 보낸 요청은 끝나지 않게 한다 */
  const requested: string[] = []
  await bob.route(`**/messages/${originalId}`, async (route) => {
    const { pathname } = new URL(route.request().url())
    requested.push(pathname)
    if (requested.length === 1 || !pathname.includes(messagesPath)) {
      await canRespond
    }
    await route.continue()
  })
  const connection = await controlConnection(bob)

  await bob.goto(roomPath)
  await expect(replyQuote(bob)).toContainText('원문을 불러오는 중')
  await expect.poll(() => requested.length).toBe(1)
  await roomRow(bob, '다솜').click()
  await expect(message(bob, '다른 방')).toBeVisible()
  await connection.drop()
  await callApi(carol.page, 'POST', `/chat-rooms/${other.chatRoomId}/messages`, {
    clientMessageId: crypto.randomUUID(),
    content: '끊긴 동안 보낸 글',
  })
  connection.restore()
  await expect(message(bob, '끊긴 동안 보낸 글')).toBeVisible({ timeout: 15_000 })

  await roomRow(bob, '가온').click()
  await expect(replyQuote(bob)).toContainText(`가온${firstMessage}`)
  expect(requested.filter((path) => !path.includes(messagesPath))).toEqual([])
  finish()
})

/* 한 가지 색으로 채운 PNG */
const pngFile = (name: string, width: number, height: number, color: [number, number, number]) => {
  const chunk = (type: string, data: Buffer) => {
    const body = Buffer.concat([Buffer.from(type), data])
    const size = Buffer.alloc(4)
    const checksum = Buffer.alloc(4)
    size.writeUInt32BE(data.length)
    checksum.writeUInt32BE(crc32(body))
    return Buffer.concat([size, body, checksum])
  }
  const header = Buffer.alloc(13)
  header.writeUInt32BE(width, 0)
  header.writeUInt32BE(height, 4)
  header.set([8, 2, 0, 0, 0], 8)
  const row = Buffer.concat([Buffer.from([0]), Buffer.alloc(width * 3, Buffer.from(color))])

  return {
    name,
    mimeType: 'image/png',
    buffer: Buffer.concat([
      Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
      chunk('IHDR', header),
      chunk('IDAT', deflateSync(Buffer.concat(Array.from({ length: height }, () => row)))),
      chunk('IEND', Buffer.alloc(0)),
    ]),
  }
}

const landscape = pngFile('landscape.png', 400, 300, [40, 120, 200])
const portrait = pngFile('portrait.png', 150, 300, [220, 120, 60])
/* 화면 밖의 사진은 가까이 가야 받으므로, 여러 장을 한 화면에서 확인할 때 쓴다 */
const small = pngFile('small.png', 60, 30, [90, 90, 160])
const photoInput = (page: Page) => page.getByLabel('사진 넣기 파일 선택')
const fileInput = (page: Page) => page.getByLabel('파일 첨부 파일 선택')
const draftPhotos = (page: Page) => page.getByRole('textbox').getByRole('img', { name: '넣은 사진' })

/* 입력창에 실제로 그려진 사진의 원본 너비 */
const drawnWidths = (page: Page) =>
  draftPhotos(page).evaluateAll((photos) => photos.map((photo) => (photo as HTMLImageElement).naturalWidth))

/* 입력창의 글과 사진을 보이는 순서대로 읽는다. 사진은 #으로 적는다 */
const draftBody = (textbox: Locator) =>
  textbox.evaluate((editor) =>
    [...editor.children]
      .map((line) =>
        [...line.childNodes]
          .map((node) => {
            if (node instanceof Text) {
              return node.data
            }
            const { imageId, mentionName } = (node as HTMLElement).dataset
            return imageId ? '#' : mentionName ? `@${mentionName}` : ''
          })
          .join(''),
      )
      .join('\n'),
  )
const draftFiles = (page: Page) => page.getByRole('group', { name: '첨부할 파일' })
const sendButton = (page: Page) => page.getByRole('button', { name: '보내기' })
const bodyPhotos = (page: Page) => page.getByRole('article').getByRole('img', { name: '본문 사진' })
const textFile = (name: string, text: string) => ({ name, mimeType: 'text/plain', buffer: Buffer.from(text) })

/* 자리만 잡힌 것이 아니라 사진을 실제로 받아서 그렸는지 본다 */
const photoSizes = (page: Page) =>
  bodyPhotos(page).evaluateAll((images) =>
    images.map((image) => `${(image as HTMLImageElement).naturalWidth}x${(image as HTMLImageElement).naturalHeight}`),
  )

/* 마지막 메시지의 글과 사진을 보이는 순서대로 읽는다. 사진은 #으로 적는다 */
const lastBody = (page: Page) =>
  page
    .getByRole('article')
    .last()
    .locator('[data-slot="bubble-content"]')
    .evaluate((body) => [...body.childNodes].map((node) => (node instanceof Text ? node.data : '#')).join(''))

test('사진이 입력창의 글 사이에 그대로 보이고, 쓴 모양대로 보내진다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.goto(roomPath)

  await composer(alice).pressSequentially('앞 글')
  await photoInput(alice).setInputFiles(landscape)
  await expect.poll(() => draftBody(composer(alice))).toBe('앞 글#')
  await composer(alice).pressSequentially('뒤 글')
  await composer(alice).press('Shift+Enter')
  await composer(alice).pressSequentially('다음 줄')
  /* 편집기는 글자를 쓴 직후 잠깐 커서 이동을 되돌리므로, 옮긴 자리에 머물 때까지 누른다 */
  await expect(async () => {
    await composer(alice).press('ControlOrMeta+Home')
    await alice.evaluate(() => new Promise((resolve) => requestAnimationFrame(() => setTimeout(resolve))))
    expect(
      await composer(alice).evaluate((editor) => {
        const selection = getSelection()
        const beforeCaret = document.createRange()
        beforeCaret.setStart(editor, 0)
        beforeCaret.setEnd(selection?.focusNode ?? editor, selection?.focusOffset ?? 0)
        return beforeCaret.toString()
      }),
    ).toBe('')
  }).toPass()
  await photoInput(alice).setInputFiles(portrait)
  await expect.poll(() => draftBody(composer(alice))).toBe('#앞 글#뒤 글\n다음 줄')
  /* 자리만 잡힌 것이 아니라 고른 사진이 실제로 그려져 있다 */
  await expect
    .poll(() => drawnWidths(alice))
    .toEqual([150, 400])
  await expect(sendButton(alice)).toBeEnabled()
  const draftSize = await draftPhotos(alice).last().boundingBox()
  await composer(alice).press('Enter')
  await expect.poll(() => draftBody(composer(alice))).toBe('')
  await expect(composer(alice)).toBeFocused()

  await expect.poll(() => photoSizes(bob)).toEqual(['150x300', '400x300'])
  expect(await lastBody(bob)).toBe('#앞 글#뒤 글\n다음 줄')
  const sentSize = await bodyPhotos(alice).last().boundingBox()
  expect(sentSize?.width).toBeCloseTo(draftSize?.width ?? 0, 0)
  expect(sentSize?.height).toBeCloseTo(draftSize?.height ?? 0, 0)
  await bob.reload()
  await expect.poll(() => photoSizes(bob)).toEqual(['150x300', '400x300'])
  await expect(roomRow(bob, '가온')).toContainText('[사진]앞 글[사진]뒤 글')
  await bob.getByRole('button', { name: '사진 크게 보기' }).first().click()
  await expect(bob.getByRole('dialog').getByRole('img', { name: '본문 사진' })).toBeVisible()
})

test('보낸 메시지를 수정할 때도 사진이 보이고, 더하거나 뺄 수 있다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.goto(roomPath)
  await photoInput(alice).setInputFiles(portrait)
  await expect(draftPhotos(alice)).toHaveCount(1)
  await composer(alice).pressSequentially('가운데')
  await photoInput(alice).setInputFiles(landscape)
  await expect(draftPhotos(alice)).toHaveCount(2)
  await expect(sendButton(alice)).toBeEnabled()
  await composer(alice).press('Enter')
  await expect.poll(() => photoSizes(bob)).toEqual(['150x300', '400x300'])

  /* 새로고침하면 사진을 서버에서 다시 읽어야 한다 */
  await alice.reload()
  const sent = alice.getByRole('article').last()
  await expect.poll(() => photoSizes(alice)).toEqual(['150x300', '400x300'])
  await sent.hover()
  await sent.getByRole('button', { name: '수정' }).click()
  const editor = alice.getByRole('textbox', { name: '메시지 수정' })
  expect(await draftBody(editor)).toBe('#가운데#')
  await expect
    .poll(() => drawnWidths(alice))
    .toEqual([150, 400])

  /* 사진을 클릭해 선택한 뒤에도 Backspace로 지운다 */
  await editor.getByRole('img').first().click()
  await editor.press('Backspace')
  expect(await draftBody(editor)).toBe('가운데#')
  await editor.press('End')
  await photoInput(alice).setInputFiles(portrait)
  await expect.poll(() => draftBody(editor)).toBe('가운데##')
  await expect(alice.getByRole('button', { name: '저장' })).toBeEnabled()
  await editor.press('Enter')

  await expect.poll(() => lastBody(bob)).toBe('가운데##')
  await expect.poll(() => photoSizes(bob)).toEqual(['400x300', '150x300'])
  await sent.hover()
  await sent.getByRole('button', { name: '삭제' }).click()
  await expect(message(bob, '삭제된 메시지입니다')).toBeVisible()
  await expect(bodyPhotos(bob)).toHaveCount(0)
})

test('입력창의 사진은 한 번에 지우고, 되돌리고, 잘라서 옮긴다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await context.grantPermissions(['clipboard-read', 'clipboard-write'])
  await bob.goto(roomPath)
  await alice.bringToFront()
  const body = () => draftBody(composer(alice))

  await composer(alice).pressSequentially('가')
  await photoInput(alice).setInputFiles(small)
  await expect.poll(body).toBe('가#')
  await composer(alice).pressSequentially('나')
  await composer(alice).press('ArrowLeft')
  await composer(alice).press('Backspace')
  expect(await body()).toBe('가나')
  await composer(alice).press('ControlOrMeta+z')
  expect(await body()).toBe('가#나')

  await composer(alice).press('ArrowRight')
  await composer(alice).press('End')
  await composer(alice).press('Shift+ArrowLeft')
  await composer(alice).press('Shift+ArrowLeft')
  await composer(alice).press('ControlOrMeta+x')
  expect(await body()).toBe('가')
  await composer(alice).press('Home')
  await composer(alice).press('ControlOrMeta+v')
  await expect.poll(body).toBe('#나가')
  await expect(sendButton(alice)).toBeEnabled()
  await composer(alice).press('Enter')
  await expect.poll(() => lastBody(bob)).toBe('#나가')

  /* 이미 보낸 사진은 다른 메시지에 다시 쓸 수 없으므로 붙여넣어도 글자만 들어간다 */
  await composer(alice).press('ControlOrMeta+v')
  await expect.poll(body).toBe('나')
})

test('사진과 멘션 옆에서도 한글을 조합해 쓴다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.goto(roomPath)
  const body = () => draftBody(composer(alice))
  const browser = await context.newCDPSession(alice)
  const compose = async (...steps: string[]) => {
    for (const text of steps) {
      await browser.send('Input.imeSetComposition', { text, selectionStart: text.length, selectionEnd: text.length })
    }
  }
  const commit = (text: string) => browser.send('Input.insertText', { text })

  await composer(alice).click()
  await compose('ㅎ', '하', '한')
  await commit('한')
  await compose('ㄱ', '그', '글')
  await commit('글')
  expect(await body()).toBe('한글')

  /* 사진을 올리는 동안 쓰기 시작하고, 조합하는 중에 다 올라간다 */
  let finishUpload = () => {}
  const canUpload = new Promise<void>((resolve) => {
    finishUpload = resolve
  })
  await alice.route('**/message-images', async (route) => {
    await canUpload
    await route.continue()
  })
  const uploading = alice.getByRole('img', { name: '올리는 중' })
  await photoInput(alice).setInputFiles(small)
  await expect.poll(body).toBe('한글#')
  await compose('ㄷ', '뒤')
  await commit('뒤')
  await expect(uploading).toHaveCount(1)
  expect(await body()).toBe('한글#뒤')
  await compose('ㅇ', '아')
  finishUpload()
  await expect(uploading).toHaveCount(0)
  await compose('안')
  await commit('안')
  await expect.poll(body).toBe('한글#뒤안')
  await composer(alice).press('Backspace')
  await expect.poll(body).toBe('한글#뒤')
  await composer(alice).press('ArrowLeft')
  await composer(alice).press('ArrowLeft')
  await compose('ㅇ', '아', '앞')
  await commit('앞')
  await expect.poll(body).toBe('한글앞#뒤')

  /* 사진 바로 뒤에서 쓰던 글자를 다 지우고 다시 쓴다 */
  await composer(alice).press('Shift+Enter')
  await photoInput(alice).setInputFiles(small)
  await expect.poll(body).toBe('한글앞\n##뒤')
  await compose('ㅇ', '으', 'ㅇ', '')
  await compose('ㅇ', '애')
  await commit('애')
  await expect.poll(body).toBe('한글앞\n#애#뒤')
  await composer(alice).press('Backspace')
  await composer(alice).press('Backspace')
  await composer(alice).press('Backspace')
  await expect.poll(body).toBe('한글앞#뒤')

  /* 사진과 사진 사이 */
  await composer(alice).press('ArrowRight')
  await photoInput(alice).setInputFiles(small)
  await expect.poll(body).toBe('한글앞##뒤')
  await composer(alice).press('ArrowLeft')
  await compose('ㅅ', '사', '새')
  await commit('새')
  await expect.poll(body).toBe('한글앞#새#뒤')

  await composer(alice).press('End')
  await composer(alice).pressSequentially(' @나')
  await alice.getByRole('option', { name: '나래' }).click()
  await compose('ㅂ', '보', '봐')
  /* 조합 중에 사진이 다 올라가도 쓰던 글자를 잃지 않고, Enter는 조합만 끝낸다 */
  await composer(alice).press('Enter')
  await expect(alice.getByRole('article')).toHaveCount(1)
  await commit('봐')
  await commit('요')
  await expect.poll(body).toBe('한글앞#새#뒤 @나래 봐요')

  await expect(sendButton(alice)).toBeEnabled()
  await composer(alice).press('Enter')
  await expect(message(bob, '봐요')).toContainText('뒤 @나래 봐요')
  await expect.poll(() => photoSizes(bob)).toEqual(['60x30', '60x30'])
})

test('여러 줄을 붙여넣으면 줄과 빈 줄을 지키고, 다른 곳의 서식은 버린다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.goto(roomPath)
  const paste = (text: string, html: string) =>
    composer(alice).evaluate(
      (element, { text, html }) => {
        const clipboardData = new DataTransfer()
        clipboardData.setData('text/plain', text)
        clipboardData.setData('text/html', html)
        element.dispatchEvent(new ClipboardEvent('paste', { bubbles: true, cancelable: true, clipboardData }))
      },
      { text, html },
    )

  await composer(alice).pressSequentially('시작 ')
  await paste('첫 줄\n\n셋째 줄', '<h1>첫 줄</h1><p><b>셋째 줄</b><img src="x"></p>')
  expect(await draftBody(composer(alice))).toBe('시작 첫 줄\n\n셋째 줄')
  await composer(alice).press('Enter')
  await expect(message(bob, '셋째 줄')).toBeVisible()
  expect(await lastBody(bob)).toBe('시작 첫 줄\n\n셋째 줄')

  await composer(alice).fill('가'.repeat(5001))
  await expect(alice.getByRole('alert')).toContainText('5,000자까지 보낼 수 있습니다. 지금은 5,001자입니다.')
  await expect(sendButton(alice)).toBeDisabled()
  await composer(alice).press('Backspace')
  await expect(sendButton(alice)).toBeEnabled()
})

test('본문 사진은 개수를 제한하지 않는다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.goto(roomPath)
  const count = 25

  await photoInput(alice).setInputFiles(Array.from({ length: count }, () => portrait))
  await expect(draftPhotos(alice)).toHaveCount(count)
  await expect(sendButton(alice)).toBeEnabled({ timeout: 15_000 })
  await composer(alice).press('Enter')

  await expect(bodyPhotos(alice)).toHaveCount(count)
  await expect(bob.getByRole('button', { name: '사진 크게 보기' })).toHaveCount(count)
})

test('사진을 올리는 동안 쓴 글을 지키고, 올리지 못하면 사진만 뺀다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.goto(roomPath)
  let respond = () => {}
  const canRespond = new Promise<void>((resolve) => {
    respond = resolve
  })
  let uploads = 0
  await alice.route('**/message-images', async (route) => {
    uploads += 1
    if (uploads === 2) {
      return route.fulfill({ status: 503, json: {} })
    }
    await canRespond
    await route.continue()
  })

  await photoInput(alice).setInputFiles([landscape, portrait])
  await expect.poll(() => draftBody(composer(alice))).toBe('##')
  await composer(alice).pressSequentially('올리는 동안 쓴 글')
  await expect(sendButton(alice)).toBeDisabled()
  await composer(alice).press('Enter')
  await expect(alice.getByRole('img', { name: '올리는 중' })).toHaveCount(2)
  expect(await draftBody(composer(alice))).toBe('##올리는 동안 쓴 글')

  respond()
  await expect(alice.getByText('사진을 올리지 못했습니다')).toBeVisible()
  await expect.poll(() => draftBody(composer(alice))).toBe('#올리는 동안 쓴 글')
  await expect(sendButton(alice)).toBeEnabled()
  await composer(alice).press('Enter')
  await expect.poll(() => photoSizes(bob)).toEqual(['400x300'])
  expect(await lastBody(bob)).toBe('#올리는 동안 쓴 글')
})

test('고른 사진을 글에 다 넣기 전에는 보내지 않는다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.goto(roomPath)
  const count = 8
  /* 큰 사진처럼 크기를 읽는 데 시간이 걸리게 한다 */
  await alice.evaluate(() => {
    const read = window.createImageBitmap.bind(window) as (file: ImageBitmapSource) => Promise<ImageBitmap>
    window.createImageBitmap = async (file: ImageBitmapSource) => {
      await new Promise((resolve) => setTimeout(resolve, 50))
      return read(file)
    }
  })
  await composer(alice).pressSequentially('한꺼번에 ')

  await photoInput(alice).setInputFiles(Array.from({ length: count }, () => small))
  await composer(alice).press('Enter')
  await expect(draftPhotos(alice)).toHaveCount(count)
  await expect(alice.getByRole('article')).toHaveCount(1)
  await expect(sendButton(alice)).toBeEnabled({ timeout: 15_000 })
  await composer(alice).press('Enter')

  await expect.poll(() => photoSizes(bob)).toEqual(Array(count).fill('60x30'))
  expect(await lastBody(bob)).toBe('한꺼번에 ' + '#'.repeat(count))
})

test('사진을 올리는 동안 사용자를 바꾸면 남은 사진을 올리지 않는다', async ({ context }) => {
  const { alice: page } = await openDirectRoom(context)
  let respond = () => {}
  const canRespond = new Promise<void>((resolve) => {
    respond = resolve
  })
  const uploaded: string[] = []
  await page.route('**/message-images', async (route) => {
    uploaded.push(route.request().postDataJSON().data)
    if (uploaded.length === 1) {
      await canRespond
    }
    /* 취소된 요청은 이어 갈 수 없다 */
    await route.continue().catch(() => {})
  })

  await photoInput(page).setInputFiles([landscape, portrait])
  await expect.poll(() => uploaded.length).toBe(1)
  await page.getByRole('button', { name: '설정', exact: true }).click()
  const userIdInput = page.getByLabel('User ID')
  const previousUserId = await userIdInput.inputValue()
  await userIdInput.fill(crypto.randomUUID())
  await page.getByLabel('이름').fill('다솜')
  const issued = page.waitForResponse((response) => response.url().includes('token') && response.ok())
  await page.getByRole('button', { name: 'Issue local token' }).click()
  await issued
  await expect(page.getByText('Token ready')).toBeVisible()
  await startDirect(page, previousUserId, '가온')
  respond()

  /* 사진은 고른 순서대로 올리므로, 새 사용자의 사진을 다 올렸으면 남은 사진은 올리지 않은 것이다 */
  await photoInput(page).setInputFiles(small)
  await expect(draftPhotos(page)).toHaveCount(1)
  await expect(sendButton(page)).toBeEnabled()
  expect(uploaded).toEqual([landscape, small].map(({ buffer }) => buffer.toString('base64')))
  await expect(page.getByText('사진을 올리지 못했습니다')).toHaveCount(0)
})

test('사진을 읽는 동안 다른 메시지를 수정하면 그 메시지에 사진을 넣지 않는다', async ({ context }) => {
  const { alice } = await openDirectRoom(context)
  /* 첫 사진의 크기는 finishReading을 부를 때까지 읽지 못하게 한다 */
  await alice.evaluate(() => {
    const read = window.createImageBitmap.bind(window) as (file: ImageBitmapSource) => Promise<ImageBitmap>
    const canRead = new Promise<void>((resolve) => Object.assign(window, { finishReading: resolve }))
    window.createImageBitmap = async (file: ImageBitmapSource) => {
      window.createImageBitmap = read as typeof window.createImageBitmap
      await canRead
      return read(file)
    }
  })
  let uploads = 0
  alice.on('request', (request) => {
    uploads += request.url().endsWith('/message-images') ? 1 : 0
  })

  await photoInput(alice).setInputFiles([landscape, portrait])
  const sent = message(alice, firstMessage)
  await sent.hover()
  await sent.getByRole('button', { name: '수정' }).click()
  const editor = alice.getByRole('textbox', { name: '메시지 수정' })
  await expect(editor).toHaveText(firstMessage)
  await expect(alice.getByRole('button', { name: '저장' })).toBeDisabled()
  await alice.evaluate(() => (window as unknown as { finishReading: () => void }).finishReading())

  await expect(alice.getByRole('button', { name: '저장' })).toBeEnabled()
  expect(await draftBody(editor)).toBe(firstMessage)
  await photoInput(alice).setInputFiles(small)
  await expect.poll(() => draftBody(editor)).toBe(`${firstMessage}#`)
  await expect(alice.getByRole('button', { name: '저장' })).toBeEnabled()
  expect(uploads).toBe(1)
})

test('사진을 다 올리는 순간에도 입력을 이어 갈 수 있다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.goto(roomPath)
  const failures: string[] = []
  alice.on('response', (response) => {
    if (response.status() >= 400) {
      failures.push(`${response.status()} ${response.url()}`)
    }
  })
  const count = 8
  const text = '사진이 올라가는 동안 쉬지 않고 쓰는 글입니다. '.repeat(6).trim()

  await photoInput(alice).setInputFiles(Array.from({ length: count }, () => small))
  await expect(draftPhotos(alice)).toHaveCount(count)
  await composer(alice).pressSequentially(text)
  await expect(sendButton(alice)).toBeEnabled({ timeout: 15_000 })
  await composer(alice).press('Enter')

  await expect.poll(() => photoSizes(bob)).toEqual(Array(count).fill('60x30'))
  expect(await lastBody(bob)).toBe('#'.repeat(count) + text)
  expect(failures).toEqual([])
})

test('파일은 본문과 따로 첨부하고, 받은 사람이 그대로 내려받는다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.goto(roomPath)
  await fileInput(alice).setInputFiles([
    textFile('회의록.txt', '회의 내용'),
    textFile('뺄 파일.txt', ''),
    /* 이미지도 원본 그대로 주고 싶으면 첨부할 수 있다 */
    landscape,
  ])
  await alice.getByRole('button', { name: '뺄 파일.txt 빼기' }).click()
  await expect(draftFiles(alice)).not.toContainText('뺄 파일.txt')
  await expect(sendButton(alice)).toBeEnabled()
  await sendButton(alice).click()

  const files = bob.getByRole('list', { name: '첨부파일' }).getByRole('button')
  await expect(files).toHaveText([/^회의록\.txt13 B$/, /^landscape\.png/])
  await expect(draftFiles(alice)).toHaveCount(0)
  await expect(roomRow(bob, '가온')).toContainText('[파일]')
  await expect(bodyPhotos(bob)).toHaveCount(0)

  const downloading = bob.waitForEvent('download')
  await files.first().click()
  const download = await downloading
  expect(download.suggestedFilename()).toBe('회의록.txt')
  const chunks: Buffer[] = []
  for await (const chunk of await download.createReadStream()) {
    chunks.push(chunk as Buffer)
  }
  expect(Buffer.concat(chunks).toString()).toBe('회의 내용')
  await bob.reload()
  await expect(files).toHaveCount(2)
})

test('첨부파일은 한 개에 25MB까지 보낸다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.goto(roomPath)
  const limit = 25 * 1024 * 1024

  await fileInput(alice).setInputFiles({ name: 'over.bin', mimeType: 'application/octet-stream', buffer: Buffer.alloc(limit + 1) })
  await expect(alice.getByText('너무 큰 파일을 뺐습니다')).toBeVisible()
  await expect(draftFiles(alice)).toHaveCount(0)

  await fileInput(alice).setInputFiles({ name: 'limit.bin', mimeType: 'application/octet-stream', buffer: Buffer.alloc(limit) })
  await expect(sendButton(alice)).toBeEnabled({ timeout: 20_000 })
  await sendButton(alice).click()
  await expect(bob.getByRole('button', { name: 'limit.bin 내려받기' })).toContainText('25 MB')

  /* 화면을 거치지 않아도 서버가 막는다 */
  const status = await alice.evaluate(async (size) => {
    const body = new FormData()
    body.append('file', new Blob([new Uint8Array(size)]), 'over.bin')
    const response = await fetch('/api/v1/message-files', {
      method: 'POST',
      headers: { Authorization: `Bearer ${sessionStorage.getItem('pabal.local.accessToken')}` },
      body,
    })
    return response.status
  }, limit + 1)
  expect(status).toBe(413)
})

test('붙여넣거나 끌어다 놓으면 사진은 본문에, 다른 파일은 첨부에 넣는다', async ({ context }) => {
  const { alice } = await openDirectRoom(context)
  const give = (type: 'paste' | 'drop', text = '') =>
    composer(alice).evaluate(
      (element, { type, text, base64 }) => {
        const data = new DataTransfer()
        const bytes = Uint8Array.from(atob(base64), (char) => char.charCodeAt(0))
        data.items.add(new File([bytes], 'image.png', { type: 'image/png' }))
        data.items.add(new File(['내용'], '문서.txt', { type: 'text/plain' }))
        if (text) {
          data.setData('text/plain', text)
        }
        const init = { bubbles: true, cancelable: true }
        element.dispatchEvent(
          type === 'paste'
            ? new ClipboardEvent('paste', { ...init, clipboardData: data })
            : new DragEvent('drop', { ...init, dataTransfer: data }),
        )
      },
      { type, text, base64: landscape.buffer.toString('base64') },
    )

  await give('paste')
  await expect.poll(() => draftBody(composer(alice))).toBe('#')
  await expect(draftFiles(alice).getByRole('button')).toHaveCount(1)
  await give('drop')
  await expect.poll(() => draftBody(composer(alice))).toBe('##')
  await expect(draftFiles(alice).getByRole('button')).toHaveCount(2)

  await give('paste', '표에서 복사한 글자')
  await photoInput(alice).setInputFiles({ name: 'note.svg', mimeType: 'image/svg+xml', buffer: Buffer.from('<svg/>') })
  await expect(alice.getByText('넣을 수 없는 사진을 뺐습니다')).toBeVisible()
  expect(await draftBody(composer(alice))).toBe('##표에서 복사한 글자')
  await expect(draftFiles(alice).getByRole('button')).toHaveCount(2)
})

test('새 대화의 첫 메시지와 답글에도 사진과 파일을 넣는다', async ({ context }) => {
  const alice = await signIn(context, '가온')
  const bob = await signIn(context, '나래', alice.tenantId)
  await startDirect(alice.page, bob.userId, '나래')
  await composer(alice.page).pressSequentially('여기 어때요? ')
  await photoInput(alice.page).setInputFiles(landscape)
  await fileInput(alice.page).setInputFiles(textFile('약도.txt', '약도'))
  await expect(sendButton(alice.page)).toBeEnabled()
  await composer(alice.page).press('Enter')
  await expect.poll(() => photoSizes(alice.page)).toEqual(['400x300'])

  await bob.page.getByRole('button', { name: '메시지', exact: true }).click()
  await roomRow(bob.page, '가온').click()
  await expect.poll(() => photoSizes(bob.page)).toEqual(['400x300'])
  await expect(bob.page.getByRole('button', { name: '약도.txt 내려받기' })).toBeVisible()
  await message(bob.page, '여기 어때요?').hover()
  await bob.page.getByRole('button', { name: '답글', exact: true }).click()
  await photoInput(bob.page).setInputFiles(portrait)
  await expect(sendButton(bob.page)).toBeEnabled()
  await composer(bob.page).press('Enter')

  await expect.poll(() => photoSizes(alice.page)).toEqual(['400x300', '150x300'])
  await expect(replyQuote(alice.page)).toContainText('나여기 어때요? [사진]')
})

test('사진이 있는 대화도 맨 아래부터 보이고, 사진을 받는 동안 흔들리지 않는다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  for (let index = 0; index < 3; index += 1) {
    await photoInput(alice).setInputFiles(landscape)
    await expect(sendButton(alice)).toBeEnabled()
    await composer(alice).pressSequentially(`풍경 ${index + 1}번`)
    await composer(alice).press('Enter')
    await expect(message(alice, `풍경 ${index + 1}번`)).toBeVisible()
  }
  let respond = () => {}
  const canRespond = new Promise<void>((resolve) => {
    respond = resolve
  })
  await bob.route(/\/images\//, async (route) => {
    await canRespond
    await route.continue()
  })
  const positions = () =>
    bob.getByRole('article').evaluateAll((items) => items.map((item) => Math.round(item.getBoundingClientRect().top)))

  await bob.goto(roomPath)
  await expect(message(bob, '풍경 3번')).toBeInViewport()
  const before = await positions()
  respond()
  await expect.poll(() => photoSizes(bob)).toEqual(['400x300', '400x300', '400x300'])
  expect(await positions()).toEqual(before)
})

const leaveDialog = (page: Page) => page.getByRole('alertdialog')

const openLeaveDialog = async (page: Page) => {
  await page.getByRole('button', { name: '더보기' }).click()
  await page.getByRole('menuitem', { name: '대화방 나가기' }).click()
  await expect(leaveDialog(page)).toContainText('나갈까요?')
}

test('대화방에서 나가면 목록에서 사라지고, 다시 메시지를 보내면 이어진다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  const bobId = await bob.getByLabel('User ID').inputValue()
  await expect(roomRow(alice, '나래')).toBeVisible()

  await openLeaveDialog(alice)
  await leaveDialog(alice).getByRole('button', { name: '취소' }).click()
  await expect(leaveDialog(alice)).toHaveCount(0)
  await expect(alice).toHaveURL(new RegExp(`${roomPath}$`))

  /* 구독 해제 알림이 응답보다 먼저 와도 직접 나간 방은 알리지 않는다 */
  await alice.route(/\/members\/me$/, async (route) => {
    const response = await route.fetch()
    await expect(roomRow(alice, '나래')).toHaveCount(0)
    await route.fulfill({ response })
  })
  await openLeaveDialog(alice)
  await leaveDialog(alice).getByRole('button', { name: '나가기' }).click()
  await expect(alice).toHaveURL(/\/rooms$/)
  await expect(leaveDialog(alice)).toHaveCount(0)
  await expect(roomRow(alice, '나래')).toHaveCount(0)
  await expect(alice.locator('[data-slot="toast"]')).toHaveCount(0)
  await alice.reload()
  await expect(alice.getByText('채팅방을 선택하세요')).toBeVisible()
  await expect(roomRow(alice, '나래')).toHaveCount(0)

  await startDirect(alice, bobId, '나래')
  await send(alice, '다시 왔어요')
  await expect(alice).toHaveURL(new RegExp(`${roomPath}$`))
  await expect(message(alice, firstMessage)).toBeVisible()
})

test('나간 1:1 대화방에 상대가 메시지를 보내면 새로고침 없이 다시 나타난다', async ({ context }) => {
  const { alice, bob, roomPath } = await openDirectRoom(context)
  await bob.goto(roomPath)
  await openLeaveDialog(bob)
  await leaveDialog(bob).getByRole('button', { name: '나가기' }).click()
  await expect(bob).toHaveURL(/\/rooms$/)
  await expect(roomRow(bob, '가온')).toHaveCount(0)

  await sendAndStore(alice, '아직 있어?')
  await expect(roomRow(bob, '가온')).toContainText('아직 있어?')
  await expect(roomRow(bob, '가온')).toContainText('1개 안 읽음')
  await expect(bob.locator('[data-slot="toast"]')).toHaveText('가온아직 있어?')

  await roomRow(bob, '가온').click()
  await expect(message(bob, '아직 있어?')).toBeVisible()
  await send(alice, '하나 더')
  await expect(message(bob, '하나 더')).toBeVisible()
  await send(bob, '돌아왔어')
  await expect(message(alice, '돌아왔어')).toBeVisible()
})

test('대화방에서 나가지 못하면 이유를 보여 주고, 다시 시도할 수 있다', async ({ context }) => {
  const { alice, roomPath } = await openDirectRoom(context)
  await alice.route(/\/members\/me$/, (route) =>
    route.fulfill({ status: 500, json: { message: '잠시 후 다시 시도하세요' } }),
  )
  await openLeaveDialog(alice)
  const leave = leaveDialog(alice).getByRole('button', { name: '나가기' })
  await leave.click()
  await expect(leaveDialog(alice)).toContainText('잠시 후 다시 시도하세요')
  await expect(alice).toHaveURL(new RegExp(`${roomPath}$`))
  await expect(leave).toBeEnabled()

  await alice.unroute(/\/members\/me$/)
  await leave.click()
  await expect(alice).toHaveURL(/\/rooms$/)
})
