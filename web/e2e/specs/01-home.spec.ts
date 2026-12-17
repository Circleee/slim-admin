import { E2E_USERS, expect, test } from '../fixtures/test'
import { gotoRoute, loginAs, logoutViaUi, waitForLoadingDone } from '../helpers/ui'

test.describe('模块 01：首页与全局入口', () => {
  test('登录页双风格切换、密码错误校验（预期异常）与管理员登录', async ({ page, guard }) => {
    await page.goto('/#/login')
    await expect(page.locator('input[name="username"]')).toBeVisible()

    // 双风格切换：全景等距 <-> 建筑光影
    await page.locator('.mode-btn').filter({ hasText: '建筑光影' }).click()
    await expect(page.locator('.auth-panel.is-editorial')).toBeVisible()
    await page.locator('.mode-btn').filter({ hasText: '全景等距' }).click()
    await expect(page.locator('.auth-panel.is-editorial')).toBeHidden()

    // 预期异常：错误密码登录应被拦截提示且不应导致全局红线误判（严禁放行 500）
    await guard.allowExpected(
      {
        urlPattern: /\/api\/.*login/,
        statuses: [400, 401],
        codes: [400, 401],
        allowConsoleResourceError: true
      },
      async () => {
        await page.locator('input[name="username"]').fill(E2E_USERS.admin.username)
        await page.locator('input[name="password"]').fill('wrong_password_e2e')
        await page.locator('.submit-btn').click()
        await expect(page.locator('.el-message--error')).toBeVisible({ timeout: 8_000 })
      }
    )

    // 正常管理员账号登录
    await loginAs(page, E2E_USERS.admin.username, E2E_USERS.admin.password)
    await expect(page.locator('.cockpit-bar .bar-title')).toHaveText('平台运行态势')
  })

  test('管理员工作台驾驶舱渲染、趋势天数切换、顶栏检索/消息铃铛/主题抽屉', async ({ page }) => {
    await loginAs(page, E2E_USERS.admin.username, E2E_USERS.admin.password)

    // 4 张 KPI 指标卡 + 图表 + 消息 + 运行态面板渲染
    await expect(page.locator('.cockpit-kpis .kpi-card')).toHaveCount(4)
    await expect(page.locator('.viz-grid')).toBeVisible()
    await expect(page.locator('.bottom-grid')).toBeVisible()

    // 切换活跃趋势近 14 天 / 近 7 天并刷新态势
    const chartPanel = page.locator('.viz-grid .panel').first()
    const days14Btn = chartPanel.getByRole('button', { name: /14\s*天/ })
    await expect(days14Btn).toBeVisible()
    await days14Btn.click()
    await waitForLoadingDone(page)
    await expect(days14Btn).toHaveClass(/active/)

    const days7Btn = chartPanel.getByRole('button', { name: /7\s*天/ })
    await expect(days7Btn).toBeVisible()
    await days7Btn.click()
    await waitForLoadingDone(page)
    await expect(days7Btn).toHaveClass(/active/)
    await page.getByRole('button', { name: '刷新态势' }).click()
    await waitForLoadingDone(page)

    // 顶栏消息通知铃铛弹出与页签切换
    await page.locator('.top-bell-btn').click()
    await expect(page.locator('.bell-panel')).toBeVisible()
    const tabs = page.locator('.bell-tab')
    expect(await tabs.count()).toBeGreaterThanOrEqual(2)
    await tabs.nth(1).click()
    await page.locator('.top-bell-btn').click()

    // 顶栏主题配置抽屉打开并校验 4 套预设（无数字编号）
    await page.locator('.top-user-trigger').hover()
    const themeItem = page.locator('.el-dropdown-menu__item').filter({ hasText: '主题布局' }).last()
    await expect(themeItem).toBeVisible()
    await themeItem.click()
    const themeDrawer = page.locator('.el-drawer:visible').filter({ hasText: '主题配置' })
    await expect(themeDrawer).toBeVisible()
    await expect(themeDrawer.locator('.style-item')).toHaveCount(4)
    await themeDrawer.locator('.el-drawer__close-btn').click()
    await expect(themeDrawer).toBeHidden()

    // 顶栏快捷搜索菜单（拼音 gwgl -> 岗位管理）
    await page.locator('.top-search-btn').click()
    const searchInput = page.locator('.search-native-input')
    await expect(searchInput).toBeVisible()
    await searchInput.fill('gwgl')
    const hitItem = page.locator('.search-item').filter({ hasText: '岗位管理' }).first()
    await expect(hitItem).toBeVisible()
    await hitItem.click()
    await page.waitForURL(/#\/perm\/post/, { timeout: 10_000 })
  })

  test('普通用户 admin_sz 首页按权限正常渲染且未授权路由重定向至 /403', async ({ page }) => {
    await loginAs(page, E2E_USERS.user.username, E2E_USERS.user.password)
    await expect(page.locator('.cockpit-kpis .kpi-card')).toHaveCount(4)
    await expect(page.locator('.el-tag').filter({ hasText: '部分数据暂不可用' })).toHaveCount(0)

    // 普通用户（系统运维员）无角色管理与参数配置权限，直访应被路由守卫拦截至 /403
    await gotoRoute(page, '/perm/role')
    await page.waitForURL(/#\/403/, { timeout: 10_000 })
    await expect(page.locator('body')).toContainText(/403|无权|权限/)

    await gotoRoute(page, '/sys/config')
    await page.waitForURL(/#\/403/, { timeout: 10_000 })

    // 退出登录回归
    await gotoRoute(page, '/home')
    await logoutViaUi(page)
  })
})
