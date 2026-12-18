import { E2E_USERS, e2eId, expect, test } from '../fixtures/test'
import {
  confirmMessageBox,
  exercisePagination,
  expectPaginationTotal,
  expectToast,
  fillFormItemInput,
  gotoRoute,
  loginAs,
  pickElSelectOption,
  waitForLoadingDone
} from '../helpers/ui'

test.describe('模块 05：常用组件（字典管理 / 列表模型 / 选择弹窗）', () => {
  test.beforeEach(async ({ page }) => {
    await loginAs(page, E2E_USERS.admin.username, E2E_USERS.admin.password)
  })

  test('字典管理：查询重置、分页、字典类型与字典项完整 CRUD + 状态切换闭环', async ({ page }) => {
    await gotoRoute(page, '/cmpt/dict')
    await expectPaginationTotal(page)

    const filterBar = page.locator('.filter-bar')
    await filterBar.getByPlaceholder('类型编码...').fill('sys_user_gender')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.dict-split')).toContainText('sys_user_gender')
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)

    const dictTypeCode = e2eId('dict')
    const dictTypeName = `E2E字典_${dictTypeCode.slice(-5)}`
    const dictTypeNameEdit = `${dictTypeName}_改`

    // 新建字典类型
    await page.getByRole('button', { name: '+ 新增字典类型' }).click()
    const typeDrawer = page.locator('.el-drawer:visible').last()
    await fillFormItemInput(typeDrawer, '字典名称', dictTypeName)
    await fillFormItemInput(typeDrawer, '类型编码', dictTypeCode)
    await typeDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /成功|保存/)

    await filterBar.getByPlaceholder('类型编码...').fill(dictTypeCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const typeRow = page
      .locator('.dict-split .panel')
      .first()
      .locator('.el-table__body tr')
      .filter({ hasText: dictTypeCode })
      .first()
    await expect(typeRow).toBeVisible()
    await typeRow.click()
    await waitForLoadingDone(page)

    // 在该字典类型下新增字典项 -> 编辑 + 停用切换 -> 删除
    await page.getByRole('button', { name: '+ 新增字典项' }).click()
    const itemDrawer = page.locator('.el-drawer:visible').filter({ hasText: '新增字典项' })
    await fillFormItemInput(itemDrawer, '显示标签', 'E2E状态项')
    await fillFormItemInput(itemDrawer, '字典键值', 'e2e_v1')
    await itemDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /保存成功/)

    const dataPanel = page.locator('.dict-split .panel').nth(1)
    const itemRow = dataPanel.locator('.el-table__body tr').filter({ hasText: 'e2e_v1' }).first()
    await expect(itemRow).toBeVisible()

    await itemRow.getByRole('button', { name: '编辑' }).click()
    const editItemDrawer = page.locator('.el-drawer:visible').filter({ hasText: '编辑字典项' })
    await fillFormItemInput(editItemDrawer, '显示标签', 'E2E状态项_改')
    await editItemDrawer
      .locator('.el-form-item')
      .filter({ hasText: '是否停用' })
      .locator('.el-switch')
      .click()
    await editItemDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /保存成功/)
    await expect(itemRow).toContainText('E2E状态项_改')
    await expect(itemRow).toContainText('停用')

    await itemRow.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认|删除/)
    await expectToast(page, /成功|删除/)

    // 编辑字典类型并切换停用状态，最后删除并刷新确认
    await typeRow.getByRole('button', { name: '编辑' }).click()
    const editTypeDrawer = page.locator('.el-drawer:visible').last()
    await fillFormItemInput(editTypeDrawer, '字典名称', dictTypeNameEdit)
    const typeDisableSwitch = editTypeDrawer
      .locator('.el-form-item')
      .filter({ hasText: /停用|禁用/ })
      .locator('.el-switch')
      .first()
    if (await typeDisableSwitch.isVisible()) {
      await typeDisableSwitch.click()
    }
    await editTypeDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /成功|保存/)
    await expect(typeRow).toContainText(dictTypeNameEdit)

    await typeRow.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认删除/)
    await expectToast(page, /成功|删除/)
    await page.reload()
    await waitForLoadingDone(page)
    await filterBar.getByPlaceholder('类型编码...').fill(dictTypeCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(
      page
        .locator('.dict-split .panel')
        .first()
        .locator('.el-table__body tr')
        .filter({ hasText: dictTypeCode })
    ).toHaveCount(0)
  })

  test('列表模型：查询重置、分页、CRUD 闭环及动态列表真实数据渲染验证', async ({ page }) => {
    await gotoRoute(page, '/cmpt/lstab')
    await expectPaginationTotal(page)

    const filterBar = page.locator('.slim-filter-bar')
    await filterBar.getByPlaceholder('列表标识...').fill('demo:user:list')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body')).toContainText('demo:user:list')
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)

    // 新建列表模型 -> 展示列导入字段 -> 保存 -> 列表查到 -> 编辑（数据资源只读）+停用 -> 删除 -> 刷新确认
    const listCode = e2eId('lstab')
    const listName = `E2E列表_${listCode.slice(-5)}`
    const listNameEdit = `${listName}_改`

    await page.getByRole('button', { name: '+ 新增列表模型' }).click()
    const drawer = page.locator('.el-drawer:visible').filter({ hasText: '新增列表模型' })
    await expect(drawer).toBeVisible()
    await fillFormItemInput(drawer, '列表名称', listName)
    await fillFormItemInput(drawer, '列表标识', listCode)

    const resSelect = drawer
      .locator('.el-form-item')
      .filter({ hasText: '绑定数据资源' })
      .locator('.el-select')
    await Promise.all([
      page.waitForResponse((res) => res.url().includes('/fields') && res.status() === 200),
      pickElSelectOption(page, resSelect, /系统用户|sys_user/)
    ])
    await drawer.getByRole('tab', { name: /展示列/ }).click()
    await drawer.getByRole('button', { name: '从资源导入全部字段' }).click()
    await expectToast(page, /导入/)
    await drawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /成功|保存/)

    await filterBar.getByPlaceholder('列表标识...').fill(listCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const row = page.locator('.el-table__body tr').filter({ hasText: listCode }).first()
    await expect(row).toBeVisible()
    await expect(row).toContainText('启用')

    await row.getByRole('button', { name: '配置' }).click()
    const editDrawer = page.locator('.el-drawer:visible').filter({ hasText: /配置列表模型/ })
    await waitForLoadingDone(page)
    await expect(
      editDrawer.locator('.el-form-item').filter({ hasText: '绑定数据资源' }).locator('.el-select')
    ).toHaveCount(0)
    await fillFormItemInput(editDrawer, '列表名称', listNameEdit)
    await editDrawer.locator('.el-form-item').filter({ hasText: '模型状态' }).locator('.el-switch').click()
    await editDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /成功|保存/)
    await expect(row).toContainText(listNameEdit)
    await expect(row).toContainText('停用')

    await row.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认|删除/)
    await expectToast(page, /成功|删除/)
    await page.reload()
    await waitForLoadingDone(page)
    await filterBar.getByPlaceholder('列表标识...').fill(listCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body tr').filter({ hasText: listCode })).toHaveCount(0)

    // 专项验证：访问预置动态列表页 /table?key=demo:user:list 验证真实数据渲染、筛选、重置与分页
    await gotoRoute(page, '/table?key=demo:user:list')
    await expect(page.locator('.el-table__body tr').first()).toBeVisible({ timeout: 10_000 })
    await expect(page.locator('.slim-pagination-summary').first()).toHaveText(/共\s*[1-9]\d*\s*条/)
    const total = await expectPaginationTotal(page)
    expect(total).toBeGreaterThan(0)

    const dynFilter = page.locator('.slim-filter-bar, .lstab-filter').first()
    const dynInput = dynFilter.locator('input').first()
    if (await dynInput.isVisible()) {
      await dynInput.fill('admin')
      await dynFilter.getByRole('button', { name: '查询', exact: true }).click()
      await waitForLoadingDone(page)
      await expect(page.locator('.el-table__body')).toContainText('admin')
      await dynFilter.getByRole('button', { name: '重置', exact: true }).click()
      await waitForLoadingDone(page)
    }
    await exercisePagination(page)
  })

  test('选择弹窗：查询重置、分页、CRUD 闭环及真实数据弹窗选择回显验证', async ({ page }) => {
    await gotoRoute(page, '/cmpt/dialog')
    await expectPaginationTotal(page)

    const filterBar = page.locator('.slim-filter-bar')
    await filterBar.getByPlaceholder('弹窗标识...').fill('picker:user')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body')).toContainText('picker:user')
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)

    // 专项验证：点击预置选择弹窗的「测试弹窗」并触发选择器弹出真实数据列表、选中并确认回显
    const presetRow = page.locator('.el-table__body tr').filter({ hasText: 'picker:user' }).first()
    await presetRow.getByRole('button', { name: '测试弹窗' }).click()
    const testDlg = page.locator('.el-dialog:visible').filter({ hasText: '测试选择弹窗' })
    await expect(testDlg).toBeVisible()

    const pickerTrigger = testDlg.locator('.slim-picker-trigger').first()
    await pickerTrigger.click()
    const pickerModal = page.locator('.el-dialog:visible').last()
    await expect(pickerModal).toBeVisible()
    await waitForLoadingDone(page)
    const pickerRows = pickerModal.locator('.el-table__body tr')
    await expect(pickerRows.first()).toBeVisible({ timeout: 10_000 })
    await pickerRows.first().click()
    await pickerModal.getByRole('button', { name: '保存', exact: true }).click()
    await expect(testDlg.locator('.test-json-wrap')).toBeVisible()
    await testDlg.getByRole('button', { name: '关闭', exact: true }).click()

    // 新建选择弹窗 CRUD 闭环
    const dlgCode = e2eId('dlg')
    const dlgName = `E2E弹窗_${dlgCode.slice(-5)}`
    const dlgNameEdit = `${dlgName}_改`

    await page.getByRole('button', { name: '+ 新增选择弹窗' }).click()
    const drawer = page.locator('.el-drawer:visible').filter({ hasText: '新增选择弹窗' })
    await expect(drawer).toBeVisible()
    await fillFormItemInput(drawer, '弹窗名称', dlgName)
    await fillFormItemInput(drawer, '弹窗标识', dlgCode)
    const resSelect = drawer
      .locator('.el-form-item')
      .filter({ hasText: '绑定数据资源' })
      .locator('.el-select')
    await Promise.all([
      page.waitForResponse((res) => res.url().includes('/fields') && res.status() === 200),
      pickElSelectOption(page, resSelect, /系统用户|sys_user/)
    ])
    await drawer.locator('.pill-tab').filter({ hasText: '展示列' }).click()
    await drawer
      .getByRole('button', { name: /一键导入|导入/ })
      .first()
      .click()
    await drawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /保存成功/)

    await filterBar.getByPlaceholder('弹窗标识...').fill(dlgCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const row = page.locator('.el-table__body tr').filter({ hasText: dlgCode }).first()
    await expect(row).toBeVisible()
    await expect(row).toContainText('启用')

    // 编辑 + 停用切换
    await row.getByRole('button', { name: '配置' }).click()
    const editDrawer = page.locator('.el-drawer:visible').filter({ hasText: /配置选择弹窗/ })
    await waitForLoadingDone(page)
    await fillFormItemInput(editDrawer, '弹窗名称', dlgNameEdit)
    await editDrawer.locator('.el-form-item').filter({ hasText: '是否停用' }).locator('.el-switch').click()
    await editDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /保存成功/)
    await expect(row).toContainText(dlgNameEdit)
    await expect(row).toContainText('停用')

    // 删除 + 刷新确认已删除
    await row.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认|删除/)
    await expectToast(page, /成功|删除/)
    await page.reload()
    await waitForLoadingDone(page)
    await filterBar.getByPlaceholder('弹窗标识...').fill(dlgCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body tr').filter({ hasText: dlgCode })).toHaveCount(0)
  })
})
