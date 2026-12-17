import { E2E_USERS, expect, test } from '../fixtures/test'
import {
  exercisePagination,
  expectPaginationTotal,
  gotoRoute,
  loginAs,
  waitForLoadingDone
} from '../helpers/ui'

test.describe('模块 09：日志审计（操作日志 / 登录日志 / 在线用户 / 服务监控）', () => {
  test.beforeEach(async ({ page }) => {
    await loginAs(page, E2E_USERS.admin.username, E2E_USERS.admin.password)
  })

  test('操作日志：加载渲染、查询重置、分页与详情抽屉', async ({ page }) => {
    await gotoRoute(page, '/log/oper')
    const total = await expectPaginationTotal(page)
    expect(total).toBeGreaterThanOrEqual(0)

    const filterBar = page.locator('.slim-filter-bar').first()
    const input = filterBar.locator('input').first()
    if (await input.isVisible()) {
      await input.fill('登录')
      await filterBar.getByRole('button', { name: '查询', exact: true }).click()
      await waitForLoadingDone(page)
      await filterBar.getByRole('button', { name: '重置', exact: true }).click()
      await waitForLoadingDone(page)
    }
    await exercisePagination(page)

    const viewBtn = page
      .locator('.el-table__body tr')
      .first()
      .getByRole('button', { name: /详情|查看/ })
      .first()
    if (await viewBtn.isVisible()) {
      await viewBtn.click()
      const drawer = page.locator('.el-drawer:visible').filter({ hasText: '操作日志详情' })
      await expect(drawer).toBeVisible()
      await drawer.locator('.el-drawer__close-btn').click()
    }
  })

  test('登录日志：加载渲染、查询重置与分页', async ({ page }) => {
    await gotoRoute(page, '/log/login')
    await expect(page.locator('.el-table__body tr').first()).toBeVisible({ timeout: 10_000 })
    await expect(page.locator('.slim-pagination-summary').first()).toHaveText(/共\s*[1-9]\d*\s*条/)
    const total = await expectPaginationTotal(page)
    expect(total).toBeGreaterThan(0)

    const filterBar = page.locator('.slim-filter-bar').first()
    const input = filterBar.locator('input').first()
    if (await input.isVisible()) {
      await input.fill('admin')
      await filterBar.getByRole('button', { name: '查询', exact: true }).click()
      await waitForLoadingDone(page)
      await expect(page.locator('.el-table__body')).toContainText('admin')
      await filterBar.getByRole('button', { name: '重置', exact: true }).click()
      await waitForLoadingDone(page)
    }
    await exercisePagination(page)
  })

  test('在线用户：加载渲染、筛选查询、重置与分页', async ({ page }) => {
    await gotoRoute(page, '/log/online')
    await expect(page.locator('.el-table__body tr').first()).toBeVisible({ timeout: 10_000 })
    await expect(page.locator('.slim-pagination-summary').first()).toHaveText(/共\s*[1-9]\d*\s*条/)
    const total = await expectPaginationTotal(page)
    expect(total).toBeGreaterThan(0)

    const filterBar = page.locator('.slim-filter-bar')
    await filterBar.getByPlaceholder('登录账号...').fill('admin')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body')).toContainText('admin')
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)
  })

  test('服务监控：核心环形负载指标、JVM/主机信息渲染与刷新', async ({ page }) => {
    await gotoRoute(page, '/log/monitor')
    await expect(page.locator('.monitor-header h2')).toHaveText('服务运行监控')
    await expect(page.locator('.gauge-grid .gauge-card')).toHaveCount(4)
    await expect(page.locator('.header-meta')).toContainText('主机：')

    // 切换自动刷新开关再关闭，并点击手动刷新
    const autoSwitch = page.locator('.auto-switch .el-switch')
    await autoSwitch.click()
    await autoSwitch.click()
    await page.getByRole('button', { name: '刷新数据' }).click()
    await waitForLoadingDone(page)
  })
})
