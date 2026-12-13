import { defineConfig, devices } from '@playwright/test'

const isCi = Boolean(process.env.CI)

/* 실제 백엔드와 개발 서버를 함께 띄운다. 로컬에서 이미 실행 중이면 그 서버를 쓴다 */
export default defineConfig({
  testDir: './e2e',
  forbidOnly: isCi,
  reporter: isCi ? [['github'], ['html', { open: 'never' }]] : 'list',
  use: {
    ...devices['Desktop Chrome'],
    /* 따로 내려받지 않고 설치된 Chrome을 쓴다. CI의 ubuntu runner에도 들어 있다 */
    channel: 'chrome',
    baseURL: 'http://localhost:5173',
    trace: 'retain-on-failure',
  },
  webServer: [
    {
      /* 로그가 커서 파일로 남긴다. CI는 실패했을 때 이 파일을 첨부한다 */
      command: 'mkdir -p build && ./scripts/run-local.sh > build/e2e-backend.log 2>&1',
      cwd: '../backend',
      url: 'http://localhost:8080/actuator/health/readiness',
      timeout: 300_000,
      reuseExistingServer: !isCi,
      gracefulShutdown: { signal: 'SIGTERM', timeout: 20_000 },
    },
    {
      command: 'npm run dev -- --strictPort',
      env: { VITE_BACKEND_MODE: 'real' },
      url: 'http://localhost:5173',
      reuseExistingServer: !isCi,
    },
  ],
})
