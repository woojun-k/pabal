import js from '@eslint/js'
import globals from 'globals'
import reactHooks from 'eslint-plugin-react-hooks'
import reactRefresh from 'eslint-plugin-react-refresh'
import tseslint from 'typescript-eslint'
import { defineConfig, globalIgnores } from 'eslint/config'

/* import 방향: app/routes → app/pages, app/layout → features → shared */
const layers = {
  router: {
    group: ['react-router', 'react-router/*', 'react-router-dom'],
    message: 'react-router는 app/routes에서만 쓴다. 이동은 콜백 props로 받는다.',
  },
  routes: {
    group: ['**/routes/**'],
    message: 'app/routes는 다른 계층에서 import하지 않는다.',
  },
  app: { group: ['**/app/**'], message: 'features와 shared는 app을 import하지 않는다.' },
  features: { group: ['**/features/**'], message: 'shared는 features를 import하지 않는다.' },
  ui: {
    group: ['**/shared/ui/**', '**/shared/components/**', 'lucide-react'],
    message: 'app/routes는 UI를 직접 그리지 않는다. app/pages나 features의 컴포넌트를 쓴다.',
  },
}

const restrictImports = (...patterns) => ({
  'no-restricted-imports': ['error', { patterns }],
})

export default defineConfig([
  globalIgnores(['dist', 'playwright-report', 'test-results', 'public/mockServiceWorker.js']),
  {
    files: ['**/*.{ts,tsx}'],
    extends: [
      js.configs.recommended,
      tseslint.configs.recommended,
      reactHooks.configs.flat.recommended,
      reactRefresh.configs.vite,
    ],
    languageOptions: {
      globals: globals.browser,
    },
  },
  {
    files: ['src/shared/**/*.{ts,tsx}'],
    rules: restrictImports(layers.router, layers.app, layers.features),
  },
  {
    files: ['src/features/**/*.{ts,tsx}'],
    rules: restrictImports(layers.router, layers.app),
  },
  {
    files: ['src/app/pages/**/*.{ts,tsx}', 'src/app/layout/**/*.{ts,tsx}'],
    rules: restrictImports(layers.router, layers.routes),
  },
  {
    files: ['src/app/routes/**/*.{ts,tsx}'],
    rules: {
      ...restrictImports(layers.ui),
      'no-restricted-syntax': [
        'error',
        {
          selector: 'JSXOpeningElement > JSXIdentifier.name[name=/^[a-z]/]',
          message: 'app/routes에는 HTML을 쓰지 않는다. app/pages나 features의 컴포넌트를 쓴다.',
        },
      ],
    },
  },
  {
    files: ['src/features/**/*.tsx', 'src/app/pages/**/*.tsx', 'src/app/layout/**/*.tsx'],
    rules: {
      'no-restricted-syntax': [
        'error',
        {
          selector: 'JSXOpeningElement > JSXIdentifier.name[name=/^(button|input|select|textarea|dialog)$/]',
          message: 'HTML 컨트롤 대신 shared/ui의 shadcn/ui 컴포넌트를 쓴다.',
        },
      ],
    },
  },
  {
    /* shadcn CLI가 만드는 파일은 원본 형태를 유지해야 업데이트를 비교할 수 있다 */
    files: ['src/shared/ui/**', 'src/shared/hooks/use-mobile.ts'],
    rules: {
      'react-refresh/only-export-components': 'off',
      'react-hooks/set-state-in-effect': 'off',
    },
  },
])
