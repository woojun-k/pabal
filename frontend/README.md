# Pabal Frontend

React와 TypeScript로 만든 로컬 개발용 채팅 화면입니다. 백엔드 없이 mock 데이터로 실행하거나, [백엔드](../backend/README.md)의 HTTP API와 WebSocket(STOMP)에 연결할 수 있습니다.

## 개발 환경

Node.js 26과 npm 11이 필요합니다. 버전 범위는 [package.json](package.json)의 `engines`에 있으며 [.npmrc](.npmrc)의 `engine-strict` 설정 때문에 다른 버전에서는 설치가 실패합니다. nvm은 [.nvmrc](.nvmrc)를 읽습니다.

아래 명령은 저장소 최상위에서 실행합니다. nvm을 사용하지 않는다면 Node.js 26과 npm 11을 준비한 뒤 `frontend` 폴더에서 `npm ci`부터 진행합니다.

```bash
cd frontend
nvm install
nvm use
npm ci
npm run dev
```

기본 주소는 `http://localhost:5173`입니다. 개발 서버는 기본적으로 mock 모드로 실행됩니다. 처음 열면 설정 화면에 User ID와 Tenant ID가 채워져 있습니다. **Issue local token**을 누른 뒤 **메시지**를 열면 예시 대화가 보입니다.

## 백엔드 연결 모드

아래 명령은 `frontend` 폴더에서 실행합니다.

| 모드 | 명령 | 동작 |
| --- | --- | --- |
| `mock` | `VITE_BACKEND_MODE=mock npm run dev` | MSW로 HTTP 요청을 처리하고 메모리 안에서 실시간 이벤트를 전달 |
| `real` | `VITE_BACKEND_MODE=real npm run dev` | 실제 백엔드의 HTTP API와 WebSocket(STOMP) 사용 |

실제 백엔드에 연결하는 방법은 [화면과 함께 실행](../docs/architecture/local-runtime.md#화면과-함께-실행)에 있습니다. 백엔드는 `local` profile로 실행해야 합니다. 설정 화면에서 **새 tenant**와 **Issue local token**을 차례로 누릅니다. 해당 user가 없으면 함께 만듭니다. 새 user의 이름과 프로필 이미지 URL도 같은 화면에서 정합니다. 로그인 정보는 탭마다 따로 저장합니다.

`real` 모드에서는 개발 서버를 5173 포트로 실행합니다. 백엔드의 로컬 WebSocket 설정은 5173과 3000 포트의 `localhost`, `127.0.0.1` origin을 허용합니다.

### 환경 변수와 프록시

환경 변수는 [env.ts](src/shared/config/env.ts)에서 읽습니다.

| 변수 | 기본값 | 용도 |
| --- | --- | --- |
| `VITE_BACKEND_MODE` | 개발 서버에서 `mock`, 빌드에서 `real` | 백엔드 연결 모드 |
| `VITE_API_BASE_URL` | 빈 문자열 | HTTP API의 기본 주소. 기본값은 화면과 같은 origin 사용 |
| `VITE_WS_URL` | `/websocket` | WebSocket 연결 주소. 상대 경로는 화면의 origin 기준으로 해석하고, `http`와 `https`는 `ws`와 `wss`로 바꿈 |

`VITE_*` 값은 빌드할 때 번들에 반영됩니다. 빌드 결과의 모드를 바꾸려면 환경 변수를 지정해 다시 빌드합니다.

[Vite 설정](vite.config.ts)은 `/api`, `/dev`, `/actuator`, `/websocket` 요청을 `http://localhost:8080`으로 프록시합니다. 백엔드 주소와 프록시 경로는 [paths.ts](src/shared/config/paths.ts)에 있습니다. 백엔드 포트를 바꾸면 `localBackendOrigin`도 맞춥니다.

이 프록시는 개발 서버 설정입니다. `dist`를 별도 서버에서 제공할 때는 API와 WebSocket 연결 경로를 따로 구성해야 합니다.

## 채팅 화면

### 답글

메시지에서 **답글**을 누르면 입력란 위에 원문이 표시됩니다. 보낸 답글의 인용 부분을 누르면 원문으로 이동합니다. 아직 불러오지 않은 원문은 메시지 ID로 따로 조회합니다.

### 사진과 첨부파일

**사진 넣기**로 고르거나 입력란에 붙여넣은 사진은 커서 자리에 들어갑니다. 입력란에서도 글 사이에 사진이 그대로 보이고, 보낸 메시지도 같은 모양입니다. 사진은 글자처럼 Backspace로 지웁니다. 보낸 메시지를 수정할 때도 사진을 더하거나 뺄 수 있습니다.

**파일 첨부**로 고른 파일은 본문과 따로 메시지 아래에 붙습니다. 형식은 제한하지 않으며, 사진도 원본 파일로 주고 싶으면 첨부할 수 있습니다. 입력란에 끌어다 놓으면 사진은 본문에, 나머지는 첨부에 들어갑니다.

사진과 파일은 고르자마자 올리기 시작하고, 다 올린 뒤에 보낼 수 있습니다. 개수 제한은 없습니다. 크기 제한은 [본문 이미지](../docs/use-cases/http-api-and-error-mapping.md#본문-이미지)와 [첨부파일](../docs/use-cases/http-api-and-error-mapping.md#첨부파일)에 있습니다.

대화방 목록과 알림에서는 사진이 `[사진]`으로, 파일만 보낸 메시지가 `[파일]`로 나옵니다. 메시지를 삭제하면 사진과 첨부파일도 사라집니다.

### 대화방 나가기

대화방 위의 **더보기**에서 **대화방 나가기**를 누르고 확인하면 나갑니다. 나간 방은 목록에서 사라집니다. 1:1 대화방은 둘 중 한 명이 새 메시지를 보내면 다시 나타납니다. 그룹과 채널에서는 새 메시지가 더 오지 않고, 나간 그룹과 비공개 채널에는 다시 들어올 수 없습니다.

### 알림

설정 화면에서 시스템 알림과 소리를 따로 켜고 끕니다. 처음에는 소리만 켜져 있습니다. 두 설정은 브라우저의 `localStorage`에 저장되며 같은 브라우저의 계정들이 공유합니다.

- 열어 두지 않은 방에 메시지가 오면 화면 안에 알림이 뜹니다. 알림을 누르면 해당 방으로 이동합니다.
- Pabal 탭이 가려졌거나 포커스가 없으면 열어 둔 방의 메시지도 소리와 시스템 알림으로 알립니다. 열린 방의 읽음 처리는 계속됩니다.
- 대화방 위의 종 버튼으로 그 방의 화면 알림, 시스템 알림, 소리를 모두 끕니다. 읽지 않은 수는 계속 셉니다. 이 설정은 계정과 방별로 저장합니다.
- 브라우저가 Web Locks를 지원하면 같은 계정의 탭 중 하나만 소리와 시스템 알림을 처리합니다. 지원하지 않으면 탭마다 알릴 수 있습니다.
- 시스템 알림에는 브라우저의 알림 권한과 HTTPS 또는 `localhost` 같은 보안 컨텍스트가 필요합니다. Pabal 탭을 모두 닫으면 알림이 오지 않습니다.

### 한글 검색

`Ctrl+K` 또는 `⌘K`로 검색창을 엽니다. 대화방 이름은 `es-hangul`로 초성(`ㅎㅇ`), 입력 중인 글자(`회으`), 영문 자판으로 친 한글(`ghldml`)도 찾습니다.

메시지 본문은 서버에서 [검색](../docs/use-cases/http-api-and-error-mapping.md#검색)합니다. 두 글자 이상이고 한글로 끝나는 검색어로 결과가 나오지 않으면 마지막 글자를 빼고 다시 찾습니다. 최근 결과 50개에서 자모가 맞는 메시지만 보여 줍니다.

## 화면에서 할 수 없는 것

남은 작업은 [TODO](TODO.md)에서 관리합니다.

- 그룹과 채널 생성, 채널 참여, 채널 삭제
- access token 갱신. 만료되면 설정 화면으로 옮기므로 그곳에서 다시 발급받습니다.

왼쪽의 workspace 목록과 사용자 이름, 메시지 목록의 "오늘" 표시는 고정된 값입니다.

## 검증과 빌드

아래 명령은 `frontend` 폴더에서 실행합니다.

| 명령 | 용도 |
| --- | --- |
| `npm run lint` | ESLint 규칙과 계층 간 import 경계 검사 |
| `npm run build` | TypeScript 검사 후 `dist`에 빌드 결과 생성 |
| `npm run preview` | 빌드 결과를 로컬에서 확인 |
| `npm run test:e2e` | 실제 백엔드와 화면을 함께 띄워 브라우저로 확인 |

프론트엔드 CI는 `npm ci`, `npm run lint`, `npm run build`를 실행하고 배포물의 고지문을 확인합니다. 단위 테스트는 없습니다. 통합 테스트를 실행하는 조건은 [테스트 전략](../docs/testing/testing-strategy.md#ci가-검사하는-시점)에 있습니다.

### 통합 테스트

[e2e](e2e)의 테스트는 두 사용자가 대화하는 과정을 Playwright로 실행합니다. 설치된 Chrome을 사용하며, 백엔드를 실행할 수 있게 JDK 25, 실행 중인 Docker와 `backend/.env.local`을 먼저 준비해야 합니다. 로컬에서는 백엔드와 개발 서버가 이미 실행 중이면 그 서버를 쓰고, 아니면 직접 띄웠다가 끝나면 종료합니다. CI에서는 기존 서버를 재사용하지 않습니다. 실행 중인 개발 서버가 mock 모드면 테스트가 실패합니다.

- 백엔드가 시작하지 못하면 `backend/build/e2e-backend.log`를 확인합니다.
- 브라우저에서는 접속되는데 `route.fetch()`에서만 시간 초과가 나면 Playwright가 `localhost`로 접속할 수 있는지 확인합니다. `127.0.0.1`로만 접속된다면 [Playwright 설정](playwright.config.ts)의 `use.baseURL`을 `http://127.0.0.1:5173`으로 바꿔 재시도합니다.

## 소스 구조

import 방향은 `app/routes` → `app/pages`와 `app/layout` → `features` → `shared`입니다. [ESLint 설정](eslint.config.js)이 계층 경계를 검사합니다.

| 경로 | 역할 | 제한 |
| --- | --- | --- |
| `src/app/routes` | 라우트 표, URL, 접근 조건, 화면 이동 | HTML과 `shared/ui` 컴포넌트를 직접 렌더링하지 않음 |
| `src/app/pages` | 기능 컴포넌트를 조합한 화면 | `react-router`를 import하지 않음 |
| `src/app/layout` | workspace rail과 sidebar frame | `react-router`를 import하지 않음 |
| `src/features/<domain>` | 도메인별 상태, API 호출, 컴포넌트 | `react-router`와 `app`을 import하지 않음 |
| `src/shared/components` | 여러 기능에서 쓰는 UI 조합 | `features`와 `app`을 import하지 않음 |
| `src/shared/ui` | shadcn/ui 컴포넌트 | `features`와 `app`을 import하지 않음 |
| `src/mocks` | MSW handler, 메모리 데이터, mock 실시간 클라이언트 | 실제 백엔드 연결에는 사용하지 않음 |

새 화면은 `app/pages`에 만들고 [AppRouter.tsx](src/app/routes/AppRouter.tsx)에 URL, section, sidebar를 등록합니다. 컴포넌트는 화면 이동 함수를 callback prop으로 받습니다.

## UI 컴포넌트

UI는 shadcn/ui의 `base-nova` 스타일과 Base UI를 사용합니다. 설정은 [components.json](components.json)에 있습니다.

- 컴포넌트를 추가할 때는 `frontend`에서 `npx shadcn add <name>`을 실행합니다. 파일은 `src/shared/ui`에 생성됩니다.
- 색상, 모서리 반경, 글꼴은 [src/index.css](src/index.css)에서 관리합니다.
- 기능과 화면에서는 HTML 컨트롤 대신 `shared/ui` 컴포넌트를 사용합니다. ESLint가 이 규칙을 검사합니다.
- 생성된 컴포넌트를 수정할 때는 `npx shadcn add <name> --diff`로 원본과 비교합니다.

### 이모지

이모지 이름과 한국어 검색어는 `emojibase-data`에서 가져옵니다. 데이터가 커서 이모지 창을 처음 열 때 불러옵니다. 자주 쓰는 이모지는 브라우저의 `localStorage`에 사용자별로 저장하며 서버로 보내지 않습니다.

## Mock 범위

mock 모드는 다음 API와 이벤트를 흉내 냅니다. 이 중 일부는 [화면에서 쓸 수 없습니다](#화면에서-할-수-없는-것).

- 개발용 tenant 생성과 token 발급, 사용자 조회
- 대화방 목록과 멤버 조회, 1:1·그룹·채널 생성, 참여와 나가기, 삭제 예약. 즉시 삭제 요청도 예약으로 처리합니다.
- 메시지 목록과 단건 조회, 검색, 전송, 답장, 본문 이미지와 첨부파일, 수정, 삭제, 멘션, 반응, 읽음 처리와 읽지 않은 메시지 수
- 대화방 이벤트, 입력 중 이벤트, 사용자 제어 이벤트

mock 데이터는 메모리에 저장하므로 새로고침하면 초기화됩니다. 등록하지 않은 사용자도 임시 이름으로 조회됩니다. 본문 이미지와 첨부파일을 읽을 때 멤버십을 검사하지 않고, 본문 이미지는 항상 `image/png`로 응답합니다. 사용자 등록, 이미지 접근 권한과 원본 삭제, 여러 사용자의 대화는 `real` 모드에서 확인합니다.

## 관련 문서

- [프로젝트 소개](../README.md)
- [백엔드 개발](../backend/README.md)
- [HTTP API](../docs/use-cases/http-api-and-error-mapping.md)
- [STOMP 연동 가이드](../docs/realtime/stomp-guide.md)
