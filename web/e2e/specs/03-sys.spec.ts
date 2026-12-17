import { Buffer } from 'node:buffer'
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

test.describe('模块 03：系统配置（参数 / 公告 / 文件 / 任务 / 消息 / 通知通道 / 发送日志）', () => {
  test.beforeEach(async ({ page }) => {
    await loginAs(page, E2E_USERS.admin.username, E2E_USERS.admin.password)
  })

  test('参数配置：查询重置、分页、刷新缓存与完整 CRUD 闭环', async ({ page }) => {
    await gotoRoute(page, '/sys/config')
    await expectPaginationTotal(page)

    const filterBar = page.locator('.slim-filter-bar')
    await filterBar.getByPlaceholder('参数名称...').fill('系统')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)

    const cfgKey = e2eId('cfg')
    const cfgName = `E2E参数_${cfgKey.slice(-5)}`
    const cfgNameEdit = `${cfgName}_改`

    await page.getByRole('button', { name: '+ 新增参数' }).click()
    const drawer = page.locator('.el-drawer:visible').filter({ hasText: '新增参数配置' })
    await fillFormItemInput(drawer, '参数名称', cfgName)
    await fillFormItemInput(drawer, '参数键名', cfgKey)
    await fillFormItemInput(drawer, '参数键值', 'initial_val')
    await fillFormItemInput(drawer, '备注说明', 'E2E测试参数')
    await drawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /成功|保存/)

    await filterBar.getByPlaceholder('参数键名...').fill(cfgKey)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const row = page.locator('.el-table__body tr').filter({ hasText: cfgKey }).first()
    await expect(row).toBeVisible()
    await expect(row).toContainText(cfgName)

    await row.getByRole('button', { name: '编辑' }).click()
    const editDrawer = page.locator('.el-drawer:visible').filter({ hasText: '编辑参数配置' })
    await fillFormItemInput(editDrawer, '参数名称', cfgNameEdit)
    await fillFormItemInput(editDrawer, '参数键值', 'updated_val')
    await editDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /成功|保存/)
    await expect(row).toContainText(cfgNameEdit)
    await expect(row).toContainText('updated_val')

    await page.getByRole('button', { name: '刷新缓存' }).click()
    await expectToast(page, /参数缓存已刷新/)

    await row.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认|删除/)
    await expectToast(page, /成功|删除/)
    await page.reload()
    await waitForLoadingDone(page)
    await filterBar.getByPlaceholder('参数键名...').fill(cfgKey)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body tr').filter({ hasText: cfgKey })).toHaveCount(0)
  })

  test('通知公告：查询重置、分页、预览与完整 CRUD + 发布/撤回闭环', async ({ page }) => {
    await gotoRoute(page, '/sys/notice')
    await expectPaginationTotal(page)

    const filterBar = page.locator('.slim-filter-bar')
    await filterBar.getByPlaceholder('公告标题...').fill('SlimAdmin')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)

    const title = `${e2eId('notice')}_公告`
    const titleEdit = `${title}_改`

    // 新建草稿公告（指定机构并关闭“保存后立即发布”，避免全员广播耗时与污染全部用户收件箱）
    await page.getByRole('button', { name: '+ 新增公告' }).click()
    const drawer = page.locator('.el-drawer:visible').filter({ hasText: '新增通知公告' })
    await fillFormItemInput(drawer, '公告标题', title)
    await drawer.locator('.el-radio').filter({ hasText: '指定机构' }).click()
    const orgSelect = drawer
      .locator('.el-form-item')
      .filter({ hasText: '选择接收机构' })
      .locator('.el-select')
    await orgSelect.click()
    const orgNode = page
      .locator('.el-select-dropdown:visible .el-tree-node')
      .filter({ hasText: '集团总部' })
      .first()
    await expect(orgNode).toBeVisible()
    await orgNode.click()
    await drawer.locator('.el-drawer__header').click()
    await fillFormItemInput(drawer, '正文内容', 'E2E 通知公告正文测试内容')
    await drawer.locator('.el-form-item').filter({ hasText: '保存后立即发布' }).locator('.el-switch').click()
    await drawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /成功|保存/)

    await filterBar.getByPlaceholder('公告标题...').fill(title)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const row = page.locator('.el-table__body tr').filter({ hasText: title }).first()
    await expect(row).toBeVisible()
    await expect(row).toContainText('草稿')

    // 点击标题预览弹窗
    await row.getByRole('button', { name: title }).click()
    const previewDlg = page.locator('.el-dialog:visible').filter({ hasText: title })
    await expect(previewDlg).toBeVisible()
    await previewDlg.getByRole('button', { name: '关闭', exact: true }).click()
    await expect(previewDlg).toBeHidden()

    // 编辑标题
    await row.getByRole('button', { name: '编辑' }).click()
    const editDrawer = page.locator('.el-drawer:visible').filter({ hasText: '编辑通知公告' })
    await fillFormItemInput(editDrawer, '公告标题', titleEdit)
    await editDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /成功|保存/)

    await filterBar.getByPlaceholder('公告标题...').fill(titleEdit)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const editedRow = page.locator('.el-table__body tr').filter({ hasText: titleEdit }).first()
    await expect(editedRow).toBeVisible()

    // 状态切换：发布 -> 撤回
    await editedRow.getByRole('button', { name: '发布' }).click()
    await confirmMessageBox(page, /确认发布/)
    await expectToast(page, /已发布/)
    await expect(editedRow).toContainText('已发布')

    await editedRow.getByRole('button', { name: '撤回' }).click()
    await confirmMessageBox(page, /确认撤回/)
    await expectToast(page, /已撤回/)
    await expect(editedRow).toContainText('已撤回')

    // 删除 + 刷新确认已删除
    await editedRow.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认|删除/)
    await expectToast(page, /成功|删除/)
    await page.reload()
    await waitForLoadingDone(page)
    await filterBar.getByPlaceholder('公告标题...').fill(titleEdit)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body tr').filter({ hasText: titleEdit })).toHaveCount(0)
  })

  test('文件管理：查询重置、分页、上传与删除闭环', async ({ page }) => {
    await gotoRoute(page, '/sys/file')
    await expectPaginationTotal(page)

    const fileName = `${e2eId('file')}.txt`
    const filterBar = page.locator('.slim-filter-bar')
    await filterBar.getByPlaceholder('文件名称...').fill('e2e_')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)

    // 上传测试文本文件
    const fileInput = page.locator('.slim-toolbar-right input[type="file"]')
    await fileInput.setInputFiles({
      name: fileName,
      mimeType: 'text/plain',
      buffer: Buffer.from('SlimAdmin E2E upload payload', 'utf-8')
    })
    await expectToast(page, /上传成功|成功/)
    await waitForLoadingDone(page)

    await filterBar.getByPlaceholder('文件名称...').fill(fileName)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const row = page.locator('.el-table__body tr').filter({ hasText: fileName }).first()
    await expect(row).toBeVisible()

    // 删除 + 刷新确认已删除
    await row.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认|删除/)
    await expectToast(page, /成功|删除/)
    await page.reload()
    await waitForLoadingDone(page)
    await filterBar.getByPlaceholder('文件名称...').fill(fileName)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body tr').filter({ hasText: fileName })).toHaveCount(0)
  })

  test('定时任务：查询重置、分页、日志抽屉与完整 CRUD + 启停切换闭环', async ({ page }) => {
    await gotoRoute(page, '/sys/job')
    await expectPaginationTotal(page)

    const filterBar = page.locator('.slim-filter-bar')
    await filterBar.getByPlaceholder('任务名称...').fill('日志')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)

    // 打开全部执行日志抽屉确认渲染无异常
    await page.getByRole('button', { name: '全部执行日志' }).click()
    const logDrawer = page.locator('.el-drawer:visible').filter({ hasText: /执行日志/ })
    await expect(logDrawer).toBeVisible()
    await logDrawer.locator('.el-drawer__close-btn').click()

    const jobName = `${e2eId('job')}_任务`
    const jobNameEdit = `${jobName}_改`

    await page.getByRole('button', { name: '+ 新增任务' }).click()
    const dlg = page.locator('.el-dialog:visible').filter({ hasText: '新增定时任务' })
    await fillFormItemInput(dlg, '任务名称', jobName)
    await dlg.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /新增成功/)

    await filterBar.getByPlaceholder('任务名称...').fill(jobName)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const row = page.locator('.el-table__body tr').filter({ hasText: jobName }).first()
    await expect(row).toBeVisible()

    // 表格行开关切换状态（启用 <-> 暂停）
    const sw = row.locator('.el-switch')
    await sw.click()
    await expectToast(page, /任务已启用|任务已暂停/)
    await sw.click()
    await expectToast(page, /任务已启用|任务已暂停/)

    // 编辑保存
    await row.getByRole('button', { name: '编辑' }).click()
    const editDlg = page.locator('.el-dialog:visible').filter({ hasText: '编辑定时任务' })
    await fillFormItemInput(editDlg, '任务名称', jobNameEdit)
    await editDlg.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /保存成功/)

    await filterBar.getByPlaceholder('任务名称...').fill(jobNameEdit)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const editedRow = page.locator('.el-table__body tr').filter({ hasText: jobNameEdit }).first()
    await expect(editedRow).toBeVisible()

    // 删除 + 刷新确认已删除
    await editedRow.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认|删除/)
    await expectToast(page, /成功|删除/)
    await page.reload()
    await waitForLoadingDone(page)
    await filterBar.getByPlaceholder('任务名称...').fill(jobNameEdit)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body tr').filter({ hasText: jobNameEdit })).toHaveCount(0)
  })

  test('我的消息：分类切换、筛选查询、重置、分页与详情浏览', async ({ page }) => {
    await gotoRoute(page, '/sys/message')
    await expectPaginationTotal(page)

    // 切换业务分类页签
    const noticeTab = page.locator('.cat-tab, .el-tabs__item, button').filter({ hasText: '通知公告' }).first()
    if (await noticeTab.isVisible()) {
      await noticeTab.click()
      await waitForLoadingDone(page)
    }
    const allTab = page.locator('.cat-tab, .el-tabs__item, button').filter({ hasText: '全部消息' }).first()
    if (await allTab.isVisible()) {
      await allTab.click()
      await waitForLoadingDone(page)
    }

    const filterBar = page.locator('.slim-filter-bar')
    const kwInput = filterBar.locator('input').first()
    if (await kwInput.isVisible()) {
      await kwInput.fill('e2e_not_exist_kw')
      await filterBar.getByRole('button', { name: '查询', exact: true }).click()
      await waitForLoadingDone(page)
      await filterBar.getByRole('button', { name: '重置', exact: true }).click()
      await waitForLoadingDone(page)
    }
    await exercisePagination(page)
  })

  test('通知通道：查询重置、分页与完整 CRUD + 启停切换闭环', async ({ page }) => {
    await gotoRoute(page, '/sys/notify/channel')
    await expectPaginationTotal(page)

    const filterBar = page.locator('.slim-filter-bar')
    await filterBar.getByPlaceholder('通道名称或编码...').fill('站内')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)

    const chCode = e2eId('ch').replace(/[^a-zA-Z0-9_]/g, '_')
    const chName = `E2E通道_${chCode.slice(-5)}`
    const chNameEdit = `${chName}_改`

    await page.getByRole('button', { name: '+ 新增通道' }).click()
    const drawer = page.locator('.el-drawer:visible').filter({ hasText: '新增通知通道' })
    await fillFormItemInput(drawer, '通道名称', chName)
    await fillFormItemInput(drawer, '通道编码', chCode)
    await fillFormItemInput(drawer, '备注说明', 'E2E 通道测试')
    await drawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /成功|保存/)

    await filterBar.getByPlaceholder('通道名称或编码...').fill(chCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const row = page.locator('.el-table__body tr').filter({ hasText: chCode }).first()
    await expect(row).toBeVisible()

    // 切换启停状态开关
    const sw = row.locator('.el-switch')
    await sw.click()
    await expectToast(page, /已停用通道|已启用通道/)

    // 编辑保存
    await row.getByRole('button', { name: '编辑' }).click()
    const editDrawer = page.locator('.el-drawer:visible').filter({ hasText: '编辑通知通道' })
    await fillFormItemInput(editDrawer, '通道名称', chNameEdit)
    await editDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /成功|保存/)
    await expect(row).toContainText(chNameEdit)

    // 删除 + 刷新确认已删除
    await row.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认|删除/)
    await expectToast(page, /成功|删除/)
    await page.reload()
    await waitForLoadingDone(page)
    await filterBar.getByPlaceholder('通道名称或编码...').fill(chCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body tr').filter({ hasText: chCode })).toHaveCount(0)
  })

  test('发送日志：SlimLsTab 渲染、查询重置与分页验证', async ({ page }) => {
    await gotoRoute(page, '/sys/notify/log')
    await expectPaginationTotal(page)

    const filterBar = page.locator('.slim-filter-bar, .lstab-filter-bar').first()
    const input = filterBar.locator('input').first()
    if (await input.isVisible()) {
      await input.fill('测试')
      await filterBar.getByRole('button', { name: '查询', exact: true }).click()
      await waitForLoadingDone(page)
      await filterBar.getByRole('button', { name: '重置', exact: true }).click()
      await waitForLoadingDone(page)
    }
    await exercisePagination(page)

    const firstRowViewBtn = page
      .locator('.el-table__body tr')
      .first()
      .getByRole('button', { name: /详情|查看/ })
      .first()
    if (await firstRowViewBtn.isVisible()) {
      await firstRowViewBtn.click()
      const detailDrawer = page.locator('.el-drawer:visible').filter({ hasText: '发送日志详情' })
      await expect(detailDrawer).toBeVisible()
      await detailDrawer.locator('.el-drawer__close-btn').click()
    }
  })
})
