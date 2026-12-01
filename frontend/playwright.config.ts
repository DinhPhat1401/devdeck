import { defineConfig } from '@playwright/test'
export default defineConfig({
  testDir: './tests',
  use: {
    baseURL: 'http://127.0.0.1:5174',
    channel: 'msedge',
    hasTouch: true,
  },
  projects: [
    { name: 'compact landscape', use: { viewport: { width: 640, height: 360 } } },
    { name: 'wide landscape', use: { viewport: { width: 800, height: 360 } } },
    { name: 'portrait', use: { viewport: { width: 360, height: 640 } } },
  ],
  webServer: { command: 'npm run build && vite preview --host 127.0.0.1 --port 5174 --strictPort', url: 'http://127.0.0.1:5174', reuseExistingServer: false },
})
