import { fileURLToPath, URL } from 'node:url'
import tailwindcss from '@tailwindcss/vite'
import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import { thirdPartyLicenses } from './scripts/thirdPartyLicenses.ts'
import {
  appPaths,
  devServerProxyPrefixes,
  localBackendOrigin,
} from './src/shared/config/paths.ts'

const proxy = Object.fromEntries(
  devServerProxyPrefixes.map((path) => [
    path,
    {
      target: localBackendOrigin,
      changeOrigin: true,
      ws: path === appPaths.websocket,
    },
  ]),
)

// https://vite.dev/config/
export default defineConfig({
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
  },
  plugins: [react(), tailwindcss(), thirdPartyLicenses()],
  server: {
    proxy,
  },
})
