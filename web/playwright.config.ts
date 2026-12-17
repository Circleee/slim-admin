import fs from 'node:fs'
import path from 'node:path'
import { defineConfig } from '@playwright/test'

function resolveBrowserExecutable(): string | undefined {
  if (process.env.CHROME_PATH && fs.existsSync(process.env.CHROME_PATH)) {
    return process.env.CHROME_PATH
  }

  const localAppData = process.env.LOCALAPPDATA || ''
  if (localAppData) {
    const msPlaywrightDir = path.join(localAppData, 'ms-playwright')
    if (fs.existsSync(msPlaywrightDir)) {
      const dirs = fs
        .readdirSync(msPlaywrightDir)
        .filter((name) => name.startsWith('chromium-'))
        .sort()
        .reverse()
      for (const dir of dirs) {
        const candidate = path.join(msPlaywrightDir, dir, 'chrome-win64', 'chrome.exe')
        if (fs.existsSync(candidate)) {
          return candidate
        }
      }
    }
  }

  const systemCandidates =
    process.platform === 'win32'
      ? [
          'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',
          'C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe',
          'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',
          'C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe'
        ]
      : process.platform === 'darwin'
        ? [
            '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
            '/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge'
          ]
        : ['/usr/bin/google-chrome', '/usr/bin/chromium', '/usr/bin/chromium-browser']

  return systemCandidates.find((p) => fs.existsSync(p))
}

const executablePath = resolveBrowserExecutable()

export default defineConfig({
  testDir: './e2e/specs',
  fullyParallel: false,
  workers: 1,
  retries: 0,
  timeout: 90_000,
  expect: {
    timeout: 12_000
  },
  reporter: [['list'], ['html', { open: 'never', outputFolder: 'playwright-report' }]],
  use: {
    baseURL: (process.env.E2E_BASE_URL || 'http://localhost:5173').replace(/\/$/, ''),
    headless: true,
    viewport: { width: 1440, height: 900 },
    actionTimeout: 12_000,
    navigationTimeout: 20_000,
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    video: 'off',
    launchOptions: executablePath ? { executablePath } : undefined
  }
})
