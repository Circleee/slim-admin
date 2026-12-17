import { expect, type Locator, type Page } from '@playwright/test'

/**
 * 等待 Element Plus 全屏/局部 loading 遮罩结束
 */
export async function waitForLoadingDone(page: Page, timeout = 12_000) {
  await page.waitForLoadState('domcontentloaded')
  await page
    .waitForFunction(
      () => {
        const masks = Array.from(document.querySelectorAll<HTMLElement>('.el-loading-mask'))
        return masks.every((m) => getComputedStyle(m).display === 'none')
      },
      null,
      { timeout }
    )
    .catch(() => {
      // 某些后台轮询/抽屉加载遮罩会在特定操作中短暂存在，交由后续断言兜底
    })
}

/**
 * 通过登录页登录指定账号并等待进入工作台首页
 */
export async function loginAs(page: Page, username: string, password: string) {
  await page.goto('/#/login')
  const usernameInput = page.locator('input[name="username"]')
  await expect(usernameInput).toBeVisible()
  await usernameInput.fill(username)
  await page.locator('input[name="password"]').fill(password)
  await page.locator('.submit-btn').click()
  await page.waitForURL(/#\/home/, { timeout: 15_000 })
  await expect(page.locator('.home-cockpit')).toBeVisible({ timeout: 15_000 })
  await waitForLoadingDone(page)
}

/**
 * 通过顶栏用户下拉菜单安全退出登录
 */
export async function logoutViaUi(page: Page) {
  const trigger = page.locator('.top-user-trigger')
  await trigger.hover()
  const logoutItem = page.locator('.el-dropdown-menu__item').filter({ hasText: '退出登录' }).last()
  await expect(logoutItem).toBeVisible({ timeout: 5_000 })
  await logoutItem.click()
  await confirmMessageBox(page, /退出|确认/)
  await page.waitForURL(/#\/login/, { timeout: 12_000 })
  await expect(page.locator('input[name="username"]')).toBeVisible()
}

/**
 * 导航至指定路由路径并等待渲染稳定
 */
export async function gotoRoute(page: Page, routePath: string) {
  const normalized = routePath.startsWith('/') ? routePath : `/${routePath}`
  await page.goto(`/#${normalized}`)
  await waitForLoadingDone(page)
}

/**
 * 确认页底统一中文分页汇总（共 N 条）已渲染并解析出总条数
 */
export async function expectPaginationTotal(page: Page, root?: Locator): Promise<number> {
  const scope = root ?? page.locator('body')
  const summary = scope.locator('.slim-pagination-summary').first()
  await expect(summary).toBeVisible({ timeout: 12_000 })
  const text = (await summary.textContent()) || ''
  const match = text.match(/共\s*(\d+)\s*条/)
  expect(match, `分页汇总文案异常: ${text}`).not.toBeNull()
  return Number(match![1])
}

/**
 * 验证分页组件交互：切换每页条数与翻页（若总数超过每页条数）再还原
 */
export async function exercisePagination(page: Page, root?: Locator) {
  const scope = root ?? page.locator('body')
  const pagerWrap = scope.locator('.slim-pagination-wrap').first()
  await expect(pagerWrap).toBeVisible()
  const total = await expectPaginationTotal(page, scope)

  if (total > 10) {
    // 将每页条数切换为 10 条/页，确保产生第 2 页
    const sizeSelect = pagerWrap.locator('.el-pagination__sizes .el-select').first()
    if (await sizeSelect.isVisible()) {
      await sizeSelect.click()
      const opt10 = page
        .locator('.el-select-dropdown__item:visible')
        .filter({ hasText: /10\s*条\/页/ })
        .first()
      await expect(opt10).toBeVisible()
      await opt10.click()
      await waitForLoadingDone(page)
      await expect(pagerWrap.locator('.summary-pages')).toContainText(/第\s*1\s*\//)

      const page2Btn = pagerWrap.locator('.el-pager li').filter({ hasText: /^2$/ }).first()
      if (await page2Btn.isVisible()) {
        await page2Btn.click()
        await waitForLoadingDone(page)
        await expect(pagerWrap.locator('.summary-pages')).toContainText(/第\s*2\s*\//)
      }

      // 恢复每页 20 条，回到第 1 页
      await sizeSelect.click()
      const opt20 = page
        .locator('.el-select-dropdown__item:visible')
        .filter({ hasText: /20\s*条\/页/ })
        .first()
      if (await opt20.isVisible()) {
        await opt20.click()
        await waitForLoadingDone(page)
      }
    }
  } else {
    // 数据不足 10 条时验证每页条数下拉可正常切换不报错
    const sizeSelect = pagerWrap.locator('.el-pagination__sizes .el-select').first()
    if (await sizeSelect.isVisible()) {
      await sizeSelect.click()
      const opt10 = page
        .locator('.el-select-dropdown__item:visible')
        .filter({ hasText: /10\s*条\/页/ })
        .first()
      if (await opt10.isVisible()) {
        await opt10.click()
        await waitForLoadingDone(page)
      }
    }
  }
}

/**
 * 在可见的 Element Plus Select 下拉列表中按文本或正则选中选项
 */
export async function pickElSelectOption(page: Page, selectLocator: Locator, labelPattern: string | RegExp) {
  await selectLocator.click()
  const dropdown = page.locator('.el-select-dropdown:visible').last()
  await expect(dropdown).toBeVisible({ timeout: 8_000 })
  const item = dropdown.locator('.el-select-dropdown__item').filter({ hasText: labelPattern }).first()
  await expect(item).toBeVisible({ timeout: 8_000 })
  await item.click()
}

/**
 * 确认 Element Plus MessageBox 弹窗
 */
export async function confirmMessageBox(page: Page, buttonPattern: RegExp = /确认|删除|确定|退出/) {
  const box = page.locator('.el-message-box:visible').last()
  await expect(box).toBeVisible({ timeout: 8_000 })
  const btn = box.locator('.el-message-box__btns button').filter({ hasText: buttonPattern }).last()
  await expect(btn).toBeVisible()
  await btn.click()
  await expect(box).toBeHidden({ timeout: 10_000 })
}

/**
 * 校验页面顶部出现包含指定关键字的 ElMessage 提示
 */
export async function expectToast(page: Page, pattern: string | RegExp, timeout = 12_000) {
  const msg = page.locator('.el-message').filter({ hasText: pattern }).last()
  await expect(msg).toBeVisible({ timeout })
}

/**
 * 在抽屉或弹窗中按表单标签填写输入框或文本域
 */
export async function fillFormItemInput(container: Locator, labelPattern: string | RegExp, value: string) {
  const item = container.locator('.el-form-item').filter({ hasText: labelPattern }).first()
  const input = item.locator('input:not([type="hidden"]), textarea').first()
  await expect(input).toBeVisible({ timeout: 8_000 })
  await input.fill(value)
}

/**
 * 点击筛选区「查询」与「重置」按钮
 */
export async function clickQueryAndReset(
  page: Page,
  filterBar: Locator,
  setupFilter: () => Promise<void>,
  assertFiltered: () => Promise<void>
) {
  await setupFilter()
  await filterBar.getByRole('button', { name: '查询', exact: true }).click()
  await waitForLoadingDone(page)
  await assertFiltered()

  await filterBar.getByRole('button', { name: '重置', exact: true }).click()
  await waitForLoadingDone(page)
}
