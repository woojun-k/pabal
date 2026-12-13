# Pabal Frontend

React + TypeScript + Vite chat frontend for local development.

## Requirements

Node.js 26 (LTS) with the npm 11 that ships with it. `nvm use` reads `.nvmrc`. `npm ci` fails on
other major versions, because a different npm can write a lockfile that CI cannot install.
TypeScript stays on 6.0 until `typescript-eslint` supports 7.

## Scripts

```bash
npm run dev
npm run lint
npm run build
```

## Structure

Imports go one way: `app/routes` -> `app/pages`, `app/layout` -> `features` -> `shared`.
`npm run lint` fails when a file crosses these boundaries.

| Path | Holds | Must not |
| --- | --- | --- |
| `src/app/routes` | Route table, URL paths, guards, navigation hooks | Render HTML or `shared/ui` components |
| `src/app/pages` | One component per screen, composed from features | Import `react-router` |
| `src/app/layout` | Shell: workspace rail, sidebar frame | Import `react-router` |
| `src/features/<domain>` | Stores, API calls, and domain components | Import `react-router` or `app` |
| `src/shared/components` | Small compositions of `shared/ui` used by several features | Import `features` or `app` |
| `src/shared/ui` | shadcn/ui components | Import `features` or `app` |

To add a screen, write the page in `app/pages`, then add one row to `app/routes/AppRouter.tsx`.
The row names the URL, the section, and the sidebar. Components receive navigation as callback props.

## UI

The UI uses [shadcn/ui](https://ui.shadcn.com) with the `base-nova` style and Base UI.

- Add a component with `npx shadcn@latest add <name>`. It lands in `src/shared/ui`.
- Change colors, radius, and fonts in `src/index.css`, not in components.
- Keep edits to `src/shared/ui` small, so `npx shadcn@latest add <name> --diff` stays readable.
  `toast.tsx` is the only edited file: the viewport sits above the message composer.

## Backend Mode

The app supports two backend modes.

- `mock`: default in Vite dev mode. Uses MSW for REST and an in-memory realtime client.
- `real`: uses the same-origin Vite proxy for REST and SockJS/STOMP for realtime.

Set the mode with:

```bash
VITE_BACKEND_MODE=mock npm run dev
VITE_BACKEND_MODE=real npm run dev
```

In real mode, start the backend with the `local` profile first. On the settings screen, press
`새 tenant` and then `Issue local token`. The app creates the user when it does not exist yet.
See [로컬 개발](../docs/architecture/local-runtime.md#화면과-함께-실행) for the full steps.

The committed default keeps request paths same-origin. Vite proxies `/api`, `/dev`,
`/actuator`, and `/websocket` to the local backend when real mode is used.

## Mock Coverage

Mock mode currently covers:

- `/dev/token`, `/dev/tenants`, and `/api/v1/users/me`
- room list and direct/group/channel creation
- room join/leave/deletion schedule
- message list, send, reply, edit, delete, read-state, unread-count
- room events, typing events, and `/user/queue/chat.control`

Mock data is stored in memory and is reset when the browser session reloads.
