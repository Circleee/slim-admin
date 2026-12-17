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

test.describe('模块 04：资源管理（数据源 / 数据表 / SQL脚本）', () => {
  test.beforeEach(async ({ page }) => {
    await loginAs(page, E2E_USERS.admin.username, E2E_USERS.admin.password)
  })

  test('数据源管理：默认数据源连接测试、查询重置、分页与完整 CRUD + 状态切换闭环', async ({ page }) => {
    await gotoRoute(page, '/res/datasource')
    await expectPaginationTotal(page)

    const filterBar = page.locator('.slim-filter-bar')
    await filterBar.getByPlaceholder('数据源名称...').fill('默认')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)

    // 对默认数据源执行连接测试
    const defaultRow = page.locator('.el-table__body tr').first()
    const testBtn = defaultRow.getByRole('button', { name: '测试连接' }).first()
    await expect(testBtn).toBeVisible()
    await testBtn.click()
    await expectToast(page, /连接成功/)

    // CRUD 闭环
    const dsCode = e2eId('ds')
    const dsName = `E2E数据源_${dsCode.slice(-5)}`
    const dsNameEdit = `${dsName}_改`

    await page.getByRole('button', { name: '+ 新增数据源' }).click()
    const drawer = page.locator('.el-drawer:visible').last()
    await expect(drawer).toBeVisible()
    await fillFormItemInput(drawer, /数据源编码|编码/, dsCode)
    await fillFormItemInput(drawer, /数据源名称|名称/, dsName)
    await drawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /数据源新增成功/)

    await filterBar.getByPlaceholder('数据源名称...').fill(dsName)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const row = page.locator('.el-table__body tr').filter({ hasText: dsCode }).first()
    await expect(row).toBeVisible()

    // 编辑保存 + 停用状态切换
    await row.getByRole('button', { name: '编辑' }).click()
    const editDrawer = page.locator('.el-drawer:visible').last()
    await fillFormItemInput(editDrawer, /数据源名称|名称/, dsNameEdit)
    const disabledSwitch = editDrawer
      .locator('.el-form-item')
      .filter({ hasText: /停用|禁用|状态/ })
      .locator('.el-switch')
      .first()
    if (await disabledSwitch.isVisible()) {
      await disabledSwitch.click()
    }
    await editDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /数据源已更新/)

    await filterBar.getByPlaceholder('数据源名称...').fill(dsNameEdit)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const editedRow = page.locator('.el-table__body tr').filter({ hasText: dsCode }).first()
    await expect(editedRow).toBeVisible()
    await expect(editedRow).toContainText(dsNameEdit)

    // 删除 + 刷新确认已删除
    await editedRow.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认|删除/)
    await expectToast(page, /成功|删除/)
    await page.reload()
    await waitForLoadingDone(page)
    await filterBar.getByPlaceholder('数据源名称...').fill(dsNameEdit)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body tr').filter({ hasText: dsCode })).toHaveCount(0)
  })

  test('数据表管理：查询重置、分页、代码生成 7 文件预览与引用表 CRUD 闭环', async ({ page }) => {
    await gotoRoute(page, '/res/table')
    await expectPaginationTotal(page)

    const filterBar = page.locator('.slim-filter-bar')
    await filterBar.getByPlaceholder('资源名称...').fill('用户')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)

    // 代码生成 7 文件预览弹窗验证
    const firstCodegenBtn = page.locator('.el-table__body button').filter({ hasText: '代码生成' }).first()
    await expect(firstCodegenBtn).toBeVisible()
    await firstCodegenBtn.click()
    await expect(page.locator('.cg-file-item').first()).toBeVisible({ timeout: 10_000 })
    expect(await page.locator('.cg-file-item').count()).toBeGreaterThanOrEqual(7)
    await page.locator('.el-dialog:visible .el-dialog__headerbtn').click()

    // 引用物理表 CRUD 闭环
    const resCode = e2eId('tbl')
    const resName = `E2E表资源_${resCode.slice(-5)}`
    const resNameEdit = `${resName}_改`

    await page.getByRole('button', { name: '+ 引用数据表' }).click()
    const importDlg = page.locator('.el-dialog:visible').filter({ hasText: '引用数据表' })
    await expect(importDlg).toBeVisible()
    await importDlg.getByPlaceholder('搜索表名或注释...').fill('sys_area')
    await importDlg.getByRole('button', { name: '刷新表列表' }).click()
    await waitForLoadingDone(page)

    const tableRow = importDlg.locator('.el-table__body tr').filter({ hasText: 'sys_area' }).first()
    await expect(tableRow).toBeVisible()
    await tableRow.click()
    await fillFormItemInput(importDlg, '资源名称', resName)
    await fillFormItemInput(importDlg, '资源编码', resCode)
    await importDlg.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /数据表引用成功/)

    await filterBar.getByPlaceholder('资源编码...').fill(resCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const row = page.locator('.el-table__body tr').filter({ hasText: resCode }).first()
    await expect(row).toBeVisible()
    await expect(row).toContainText(resName)

    // 打开字段管理抽屉检查字段元数据加载后关闭
    await row.getByRole('button', { name: '字段管理' }).click()
    const fieldDrawer = page.locator('.el-drawer:visible').last()
    await expect(fieldDrawer).toBeVisible()
    await expect(fieldDrawer.locator('.el-table__body tr').first()).toBeVisible()
    await fieldDrawer.locator('.el-drawer__close-btn').click()

    // 编辑基础信息保存
    await row.getByRole('button', { name: '编辑' }).click()
    const editDrawer = page.locator('.el-drawer:visible').last()
    await fillFormItemInput(editDrawer, '资源名称', resNameEdit)
    await editDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /保存|更新|成功/)
    await expect(row).toContainText(resNameEdit)

    // 删除 + 刷新确认已删除
    await row.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认|删除/)
    await expectToast(page, /成功|删除/)
    await page.reload()
    await waitForLoadingDone(page)
    await filterBar.getByPlaceholder('资源编码...').fill(resCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body tr').filter({ hasText: resCode })).toHaveCount(0)
  })

  test('SQL脚本管理：查询重置、分页、SQL 测试解析与完整 CRUD 闭环', async ({ page }) => {
    await gotoRoute(page, '/res/script')
    await expectPaginationTotal(page)

    const filterBar = page.locator('.slim-filter-bar')
    await filterBar.getByPlaceholder('脚本名称...').fill('机构')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)

    const sqlCode = e2eId('sql')
    const sqlName = `E2E脚本_${sqlCode.slice(-5)}`
    const sqlNameEdit = `${sqlName}_改`

    await page.getByRole('button', { name: '+ 新增 SQL 脚本' }).click()
    const drawer = page.locator('.el-drawer:visible').filter({ hasText: '新增 SQL 脚本' })
    await expect(drawer).toBeVisible()
    await fillFormItemInput(drawer, '脚本名称', sqlName)
    await fillFormItemInput(drawer, '脚本编码', sqlCode)
    await drawer
      .locator('.sql-textarea textarea')
      .fill('SELECT id, area_code, area_name FROM sys_area WHERE deleted = 0 ORDER BY sort_no ASC')
    await drawer.getByRole('button', { name: '测试并解析字段' }).click()
    await expectToast(page, /成功|解析/)
    await expect(drawer.locator('.result-tabs')).toContainText('area_name')

    await drawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /成功|保存/)

    await filterBar.getByPlaceholder('脚本编码...').fill(sqlCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const row = page.locator('.el-table__body tr').filter({ hasText: sqlCode }).first()
    await expect(row).toBeVisible()

    // 编辑保存
    await row.getByRole('button', { name: '编辑' }).click()
    const editDrawer = page.locator('.el-drawer:visible').filter({ hasText: '编辑 SQL 脚本' })
    await waitForLoadingDone(page)
    await fillFormItemInput(editDrawer, '脚本名称', sqlNameEdit)
    await editDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /成功|保存/)
    await expect(row).toContainText(sqlNameEdit)

    // 删除 + 刷新确认已删除
    await row.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认|删除/)
    await expectToast(page, /成功|删除/)
    await page.reload()
    await waitForLoadingDone(page)
    await filterBar.getByPlaceholder('脚本编码...').fill(sqlCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body tr').filter({ hasText: sqlCode })).toHaveCount(0)
  })
})
