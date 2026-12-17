#!/usr/bin/env node
/**
 * SlimAdmin 端到端冒烟测试脚本（零外部依赖，基于 Chrome DevTools Protocol）
 *
 * 用法：
 *   pnpm test:e2e
 *   E2E_BASE_URL=http://127.0.0.1:4173 E2E_SCREENSHOT_DIR=./e2e-shots pnpm test:e2e
 *
 * 环境变量：
 *   E2E_BASE_URL        前端服务地址（默认 http://127.0.0.1:5173）
 *   E2E_USERNAME        登录账号（默认 admin）
 *   E2E_PASSWORD        登录密码（默认 1）
 *   CHROME_PATH         Chrome / Edge 可执行文件路径（留空则自动探测）
 *   E2E_SCREENSHOT_DIR  可选，保存关键页面截图的目录
 */
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'

const BASE_URL = (process.env.E2E_BASE_URL || 'http://127.0.0.1:5173').replace(/\/$/, '')
const USERNAME = process.env.E2E_USERNAME || 'admin'
const PASSWORD = process.env.E2E_PASSWORD || '1'
const SHOT_DIR = process.env.E2E_SCREENSHOT_DIR || ''

function findBrowserExecutable() {
  if (process.env.CHROME_PATH && fs.existsSync(process.env.CHROME_PATH)) {
    return process.env.CHROME_PATH
  }
  const candidates =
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

  const found = candidates.find((p) => fs.existsSync(p))
  if (!found) {
    throw new Error('未找到可用的 Chrome / Edge 浏览器，请通过 CHROME_PATH 环境变量指定路径')
  }
  return found
}

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms))

class CdpClient {
  constructor(wsUrl) {
    this.ws = new WebSocket(wsUrl)
    this.id = 0
    this.pending = new Map()
    this.listeners = new Map()
    this.ready = new Promise((resolve, reject) => {
      this.ws.addEventListener('open', resolve)
      this.ws.addEventListener('error', reject)
    })
    this.ws.addEventListener('message', (evt) => {
      const msg = JSON.parse(String(evt.data))
      if (msg.id && this.pending.has(msg.id)) {
        const { resolve, reject } = this.pending.get(msg.id)
        this.pending.delete(msg.id)
        if (msg.error) reject(new Error(msg.error.message || JSON.stringify(msg.error)))
        else resolve(msg.result)
      } else if (msg.method && this.listeners.has(msg.method)) {
        for (const fn of this.listeners.get(msg.method)) fn(msg.params)
      }
    })
  }

  on(method, fn) {
    if (!this.listeners.has(method)) this.listeners.set(method, [])
    this.listeners.get(method).push(fn)
  }

  async send(method, params = {}) {
    await this.ready
    const id = ++this.id
    return new Promise((resolve, reject) => {
      this.pending.set(id, { resolve, reject })
      this.ws.send(JSON.stringify({ id, method, params }))
    })
  }

  async eval(expression) {
    const res = await this.send('Runtime.evaluate', {
      expression,
      awaitPromise: true,
      returnByValue: true
    })
    if (res.exceptionDetails) {
      throw new Error(res.exceptionDetails.exception?.description || res.exceptionDetails.text)
    }
    return res.result?.value
  }

  async waitFor(predicateExpr, timeoutMs = 10000, label = predicateExpr) {
    const deadline = Date.now() + timeoutMs
    while (Date.now() < deadline) {
      const val = await this.eval(`Boolean(${predicateExpr})`)
      if (val) return
      await sleep(150)
    }
    throw new Error(`等待超时 (${timeoutMs}ms): ${label}`)
  }

  async screenshot(name) {
    if (!SHOT_DIR) return
    fs.mkdirSync(SHOT_DIR, { recursive: true })
    const { data } = await this.send('Page.captureScreenshot', { format: 'png' })
    fs.writeFileSync(path.join(SHOT_DIR, `${name}.png`), Buffer.from(data, 'base64'))
  }

  close() {
    try {
      this.ws.close()
    } catch {
      // ignore
    }
  }
}

async function launchChrome() {
  const chromeBin = findBrowserExecutable()
  const debugPort = 9222 + Math.floor(Math.random() * 500)
  const userDataDir = fs.mkdtempSync(path.join(os.tmpdir(), 'slim-admin-e2e-'))
  const proc = spawn(
    chromeBin,
    [
      '--headless=new',
      '--disable-gpu',
      '--no-sandbox',
      `--remote-debugging-port=${debugPort}`,
      `--user-data-dir=${userDataDir}`,
      '--window-size=1440,900',
      'about:blank'
    ],
    { stdio: 'ignore' }
  )

  let targetWs = ''
  for (let i = 0; i < 40; i++) {
    try {
      const res = await fetch(`http://127.0.0.1:${debugPort}/json/list`)
      const list = await res.json()
      const page = list.find((item) => item.type === 'page' && item.webSocketDebuggerUrl)
      if (page) {
        targetWs = page.webSocketDebuggerUrl
        break
      }
    } catch {
      // wait for chrome startup
    }
    await sleep(200)
  }
  if (!targetWs) {
    proc.kill()
    throw new Error('无法连接 Chrome DevTools 调试端口')
  }

  return {
    proc,
    targetWs,
    cleanup() {
      try {
        proc.kill()
      } catch {
        // ignore
      }
      try {
        fs.rmSync(userDataDir, { recursive: true, force: true })
      } catch {
        // ignore
      }
    }
  }
}

const results = []
async function runStep(name, fn) {
  const start = Date.now()
  try {
    const detail = await fn()
    results.push({ name, ok: true, ms: Date.now() - start, detail: detail || '' })
    console.log(`  [PASS] ${name}${detail ? ` (${detail})` : ''} - ${Date.now() - start}ms`)
  } catch (err) {
    results.push({ name, ok: false, ms: Date.now() - start, detail: err.message })
    console.error(`  [FAIL] ${name}: ${err.message}`)
    throw err
  }
}

async function main() {
  console.log(`\nSlimAdmin E2E 冒烟测试 -> ${BASE_URL}`)
  const chrome = await launchChrome()
  const cdp = new CdpClient(chrome.targetWs)
  const consoleErrors = []
  const pageErrors = []
  const apiErrors = []

  try {
    await cdp.send('Page.enable')
    await cdp.send('Runtime.enable')
    await cdp.send('Network.enable')
    await cdp.send('Emulation.setDeviceMetricsOverride', {
      width: 1440,
      height: 900,
      deviceScaleFactor: 1,
      mobile: false
    })

    cdp.on('Runtime.consoleAPICalled', (p) => {
      if (p.type === 'error') {
        consoleErrors.push(p.args.map((a) => a.value ?? a.description ?? '').join(' '))
      }
    })
    cdp.on('Runtime.exceptionThrown', (p) => {
      pageErrors.push(p.exceptionDetails.exception?.description || p.exceptionDetails.text)
    })
    cdp.on('Network.responseReceived', (p) => {
      if (p.response.url.includes('/api/') && p.response.status >= 400) {
        apiErrors.push(`${p.response.status} ${p.response.url}`)
      }
    })

    await runStep('1. 登录页渲染与双风格切换（全景等距 / 建筑光影）', async () => {
      await cdp.send('Page.navigate', { url: `${BASE_URL}/#/login` })
      await cdp.waitFor(`document.querySelector('input[name="username"]')`, 10000, '登录输入框')
      await cdp.eval(`
        Array.from(document.querySelectorAll('.mode-btn')).find(b => b.textContent.includes('建筑光影'))?.click()
      `)
      await cdp.waitFor(`document.querySelector('.auth-panel.is-editorial')`, 5000, '建筑光影模式')
      await cdp.screenshot('01-login-editorial')
      await cdp.eval(`
        Array.from(document.querySelectorAll('.mode-btn')).find(b => b.textContent.includes('全景等距'))?.click()
      `)
      await cdp.waitFor(`!document.querySelector('.auth-panel.is-editorial')`, 5000, '全景等距模式')
      return '双模式切换正常'
    })

    await runStep('2. 正常账号登录并进入工作台首页', async () => {
      await cdp.eval(`(() => {
        const setVal = (sel, v) => {
          const el = document.querySelector(sel);
          const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
          setter.call(el, v);
          el.dispatchEvent(new Event('input', { bubbles: true }));
        };
        setVal('input[name="username"]', ${JSON.stringify(USERNAME)});
        setVal('input[name="password"]', ${JSON.stringify(PASSWORD)});
        document.querySelector('.submit-btn')?.click();
      })()`)
      await cdp.waitFor(`location.hash.includes('/home') && document.querySelector('.home-workbench')`, 10000, '工作台首页')
      await sleep(500)
      await cdp.screenshot('02-home-dashboard')
      return '登录成功并渲染首页'
    })

    await runStep('3. 顶栏全局消息铃铛弹出与页签切换', async () => {
      await cdp.waitFor(`document.querySelector('.top-bell-btn')`, 5000, '消息铃铛按钮')
      await cdp.eval(`document.querySelector('.top-bell-btn')?.click()`)
      await cdp.waitFor(`document.querySelector('.bell-panel')`, 5000, '消息铃铛面板')
      await sleep(350)
      await cdp.screenshot('03-notification-bell')
      const tabCount = await cdp.eval(`document.querySelectorAll('.bell-tab').length`)
      await cdp.eval(`document.querySelector('.top-bell-btn')?.click()`)
      return `${tabCount} 个消息分类页签`
    })

    await runStep('4. 菜单拼音首字母搜索 (gwgl -> 岗位管理) 与表格加载', async () => {
      await cdp.eval(`document.querySelector('.top-search-btn')?.click()`)
      await cdp.waitFor(`document.querySelector('.search-native-input')`, 5000, '菜单搜索框')
      await cdp.eval(`(() => {
        const el = document.querySelector('.search-native-input');
        const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
        setter.call(el, 'gwgl');
        el.dispatchEvent(new Event('input', { bubbles: true }));
      })()`)
      await cdp.waitFor(
        `Array.from(document.querySelectorAll('.search-item')).some(el => el.textContent.includes('岗位管理'))`,
        5000,
        '拼音搜索命中岗位管理'
      )
      await cdp.eval(`
        Array.from(document.querySelectorAll('.search-item')).find(el => el.textContent.includes('岗位管理'))?.click()
      `)
      await cdp.waitFor(
        `location.hash.includes('/orgUser/post') && document.querySelectorAll('.el-table__body tbody tr').length >= 4`,
        8000,
        '岗位管理列表数据'
      )
      await sleep(400)
      await cdp.screenshot('04-post-manage')
      const rows = await cdp.eval(`document.querySelectorAll('.el-table__body tbody tr').length`)
      return `命中并展示 ${rows} 条预置岗位`
    })

    await runStep('5. 数据表管理与轻量代码生成 7 文件预览', async () => {
      await cdp.eval(`location.hash = '#/res/table'`)
      await cdp.waitFor(
        `location.hash.includes('/res/table') && Array.from(document.querySelectorAll('.el-table__body button')).some(b => b.textContent.includes('代码生成'))`,
        8000,
        '数据表代码生成按钮'
      )
      await cdp.eval(`
        Array.from(document.querySelectorAll('.el-table__body button')).find(b => b.textContent.includes('代码生成'))?.click()
      `)
      await cdp.waitFor(`document.querySelectorAll('.cg-file-item').length >= 7`, 8000, '代码生成 7 文件预览')
      await sleep(300)
      await cdp.screenshot('05-codegen-dialog')
      const fileCount = await cdp.eval(`document.querySelectorAll('.cg-file-item').length`)
      await cdp.eval(`document.querySelector('.el-dialog__headerbtn')?.click()`)
      return `已预览 ${fileCount} 个生成文件`
    })

    await runStep('6. 存量高频管理页通用表格工具栏巡检', async () => {
      const routes = ['/orgUser/user', '/perm/role', '/sys/dict', '/log/oper', '/log/login', '/sys/job', '/sys/config', '/sys/notice']
      for (const r of routes) {
        await cdp.eval(`location.hash = ${JSON.stringify('#' + r)}`)
        await cdp.waitFor(
          `location.hash.includes(${JSON.stringify(r)}) && document.querySelector('.slim-table-tools')`,
          8000,
          `${r} 表格工具栏`
        )
      }
      return `${routes.length}/${routes.length} 页面工具栏正常`
    })

    await runStep('7. 零控制台错误 / 未捕获异常 / 失败接口校验', async () => {
      if (consoleErrors.length || pageErrors.length || apiErrors.length) {
        throw new Error(
          JSON.stringify({ consoleErrors, pageErrors, apiErrors })
        )
      }
      return '0 console / 0 page / 0 api errors'
    })

    console.log(`\n全部 ${results.length} 项 E2E 冒烟用例通过！`)
  } finally {
    cdp.close()
    chrome.cleanup()
  }
}

main().catch((err) => {
  console.error('\nE2E 冒烟测试失败:', err.message)
  process.exit(1)
})
