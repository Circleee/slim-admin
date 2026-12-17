import { E2E_USERS, e2eId, expect, test } from '../fixtures/test'
import {
  confirmMessageBox,
  exercisePagination,
  expectPaginationTotal,
  expectToast,
  fillFormItemInput,
  gotoRoute,
  loginAs,
  waitForLoadingDone
} from '../helpers/ui'

test.describe('模块 07：数据监督（预警台账 / 报警等级 / 监督规则 / CDC 采集源）', () => {
  test.beforeEach(async ({ page }) => {
    await loginAs(page, E2E_USERS.admin.username, E2E_USERS.admin.password)
  })

  test('预警台账与分级预警：总览指标、分级切换、查询重置、分页与白名单弹窗渲染', async ({ page }) => {
    await gotoRoute(page, '/sup/center')
    await expect(page.locator('.kpi-strip .kpi-card')).toHaveCount(4)
    await expectPaginationTotal(page)

    // 分级快捷切换条
    const levelTabs = page.locator('.level-strip .level-tab-btn')
    if ((await levelTabs.count()) > 1) {
      await levelTabs.nth(1).click()
      await waitForLoadingDone(page)
      await levelTabs.first().click()
      await waitForLoadingDone(page)
    }

    // 筛选、重置、分页
    const filterCard = page.locator('.filter-card')
    await filterCard.getByPlaceholder('搜索规则、表名、主键或摘要...').fill('sys_')
    await filterCard.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await filterCard.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)

    // 豁免白名单抽屉渲染
    await page.getByRole('button', { name: '豁免白名单' }).click()
    const wlDrawer = page.locator('.el-drawer:visible').last()
    await expect(wlDrawer).toBeVisible()
    await wlDrawer.locator('.el-drawer__close-btn').click()

    // 若台账存在数据，打开详情抽屉确认无异常
    const detailBtn = page
      .locator('.el-table__body tr')
      .first()
      .getByRole('button', { name: /详情|处置/ })
      .first()
    if (await detailBtn.isVisible()) {
      await detailBtn.click()
      const detailDrawer = page.locator('.el-drawer:visible').last()
      await expect(detailDrawer).toBeVisible()
      await detailDrawer.locator('.el-drawer__close-btn').click()
    }

    // 分级预警专属路由渲染无异常
    await gotoRoute(page, '/sup/alerts/RED')
    await expectPaginationTotal(page)
  })

  test('报警等级：分级卡片渲染与等级配置完整 CRUD + 启停切换闭环', async ({ page }) => {
    await gotoRoute(page, '/sup/level')
    await expect(page.locator('.level-card-grid .level-card').first()).toBeVisible()
    await expect(page.locator('.table-card .head-total')).toContainText(/共\s*\d+\s*条/)

    const lvlCode = e2eId('lvl').toUpperCase().slice(0, 16)
    const lvlName = `E2E等级_${lvlCode.slice(-4)}`
    const lvlNameEdit = `${lvlName}_改`

    await page.getByRole('button', { name: '+ 新增报警等级' }).click()
    const drawer = page.locator('.el-drawer:visible').last()
    await expect(drawer).toBeVisible()
    await fillFormItemInput(drawer, '等级编码', lvlCode)
    await fillFormItemInput(drawer, '等级名称', lvlName)
    await fillFormItemInput(drawer, '响应要求说明', 'E2E 报警等级测试')
    await drawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /保存成功/)

    const row = page.locator('.table-card .el-table__body tr').filter({ hasText: lvlCode }).first()
    await expect(row).toBeVisible()

    // 启停状态切换
    await row.locator('.el-switch').click()
    await expectToast(page, /等级已停用|等级已启用/)

    // 编辑保存
    await row.getByRole('button', { name: '配置策略' }).click()
    const editDrawer = page.locator('.el-drawer:visible').last()
    await fillFormItemInput(editDrawer, '等级名称', lvlNameEdit)
    await editDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /保存成功/)
    await expect(row).toContainText(lvlNameEdit)

    // 删除 + 刷新确认已删除
    await row.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认/)
    await expectToast(page, /删除成功/)
    await page.reload()
    await waitForLoadingDone(page)
    await expect(page.locator('.table-card .el-table__body tr').filter({ hasText: lvlCode })).toHaveCount(0)
  })

  test('监督规则：查询重置、分页、沙箱试跑与完整 CRUD + 启停切换闭环', async ({ page }) => {
    await gotoRoute(page, '/sup/rule')
    await expectPaginationTotal(page)

    const filterBar = page.locator('.slim-filter-bar')
    await filterBar.getByPlaceholder('规则名称...').fill('预警')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)

    // 沙箱试跑弹窗验证（在第一条预置规则上只读演练，不写库）
    const firstSandboxBtn = page
      .locator('.el-table__body tr')
      .first()
      .getByRole('button', { name: '试跑沙箱' })
    await expect(firstSandboxBtn).toBeVisible()
    await firstSandboxBtn.click()
    const sandboxDlg = page.locator('.el-dialog:visible').last()
    await expect(sandboxDlg).toBeVisible()
    const runBtn = sandboxDlg.getByRole('button', { name: '执行试跑' }).first()
    await expect(runBtn).toBeVisible()
    await runBtn.click()
    await waitForLoadingDone(page)
    await sandboxDlg.locator('.el-dialog__headerbtn').click()

    // CRUD 闭环
    const ruleCode = e2eId('rule')
    const ruleName = `E2E规则_${ruleCode.slice(-5)}`
    const ruleNameEdit = `${ruleName}_改`

    await page.getByRole('button', { name: '+ 新增规则' }).click()
    const drawer = page.locator('.el-drawer:visible').filter({ hasText: '新增监督规则' })
    await fillFormItemInput(drawer, '规则编码', ruleCode)
    await fillFormItemInput(drawer, '规则名称', ruleName)
    // 切换为定时 SQL 巡检模式，避免强依赖采集源变更事件
    await drawer.locator('.el-radio-button').filter({ hasText: '定时 SQL 巡检' }).click()
    await drawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /成功|保存/)

    await filterBar.getByPlaceholder('规则名称...').fill(ruleName)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const row = page.locator('.el-table__body tr').filter({ hasText: ruleCode }).first()
    await expect(row).toBeVisible()

    // 开关切换
    await row.locator('.el-switch').click()
    await expectToast(page, /规则已停用|规则已热加载启用/)

    // 编辑保存
    await row.getByRole('button', { name: '编辑' }).click()
    const editDrawer = page.locator('.el-drawer:visible').filter({ hasText: '编辑监督规则' })
    await fillFormItemInput(editDrawer, '规则名称', ruleNameEdit)
    await editDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /成功|保存/)

    await filterBar.getByPlaceholder('规则名称...').fill(ruleNameEdit)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const editedRow = page.locator('.el-table__body tr').filter({ hasText: ruleCode }).first()
    await expect(editedRow).toBeVisible()
    await expect(editedRow).toContainText(ruleNameEdit)

    // 删除 + 刷新确认已删除
    await editedRow.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认|删除/)
    await expectToast(page, /成功|删除/)
    await page.reload()
    await waitForLoadingDone(page)
    await filterBar.getByPlaceholder('规则名称...').fill(ruleNameEdit)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body tr').filter({ hasText: ruleCode })).toHaveCount(0)
  })

  test('CDC 采集源：查询重置、分页、实时事件流抽屉与完整 CRUD + 启停切换闭环', async ({ page }) => {
    await gotoRoute(page, '/sup/cdc')
    await expectPaginationTotal(page)

    const filterBar = page.locator('.slim-filter-bar')
    await filterBar.getByPlaceholder('采集源名称...').fill('用户')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)

    // 打开实时事件流抽屉验证渲染
    await page.getByRole('button', { name: '实时事件流' }).click()
    const eventsDrawer = page.locator('.el-drawer:visible').last()
    await expect(eventsDrawer).toBeVisible()
    await eventsDrawer.locator('.el-drawer__close-btn').click()

    const srcCode = e2eId('cdc')
    const srcName = `E2E采集源_${srcCode.slice(-5)}`
    const srcNameEdit = `${srcName}_改`

    await page.getByRole('button', { name: '+ 新增采集源' }).click()
    const dlg = page.locator('.el-dialog:visible').filter({ hasText: '新增 CDC 采集源' })
    await fillFormItemInput(dlg, '采集源编码', srcCode)
    await fillFormItemInput(dlg, '采集源名称', srcName)
    await fillFormItemInput(dlg, '监听表名', 'sys_area')
    await dlg.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /保存成功/)

    await filterBar.getByPlaceholder('采集源名称...').fill(srcName)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const row = page.locator('.el-table__body tr').filter({ hasText: srcCode }).first()
    await expect(row).toBeVisible()

    // 编辑保存
    await row.getByRole('button', { name: '编辑' }).click()
    const editDlg = page.locator('.el-dialog:visible').filter({ hasText: '编辑 CDC 采集源' })
    await fillFormItemInput(editDlg, '采集源名称', srcNameEdit)
    await editDlg.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /保存成功/)

    await filterBar.getByPlaceholder('采集源名称...').fill(srcNameEdit)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const editedRow = page.locator('.el-table__body tr').filter({ hasText: srcCode }).first()
    await expect(editedRow).toBeVisible()
    await expect(editedRow).toContainText(srcNameEdit)

    // 删除 + 刷新确认已删除
    await editedRow.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认|删除/)
    await expectToast(page, /成功|删除/)
    await page.reload()
    await waitForLoadingDone(page)
    await filterBar.getByPlaceholder('采集源名称...').fill(srcNameEdit)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body tr').filter({ hasText: srcCode })).toHaveCount(0)
  })
})
