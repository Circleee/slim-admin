import { E2E_USERS, expect, test } from '../fixtures/test'
import { expectPaginationTotal, gotoRoute, loginAs } from '../helpers/ui'

const HELP_ROUTES = [
  { path: '/help/dict', title: '字典组件' },
  { path: '/help/lstab', title: '低代码列表组件' },
  { path: '/help/dialog', title: '自定义选择弹窗组件' },
  { path: '/help/upload', title: '通用上传与预览组件' },
  { path: '/help/menu', title: '多模块导航菜单组件' },
  { path: '/help/directive', title: '内置指令帮助' },
  { path: '/help/flow', title: '审批流组件' },
  { path: '/help/uikit', title: '表格工具栏与函数式弹窗' },
  { path: '/help/perm', title: '权限控制使用指南' }
] as const

test.describe('模块 08：组件帮助（全部 9 个文档与交互沙盒页面）', () => {
  test('管理员全量访问 9 个组件帮助页并验证核心交互沙盒渲染', async ({ page }) => {
    await loginAs(page, E2E_USERS.admin.username, E2E_USERS.admin.password)

    for (const item of HELP_ROUTES) {
      await gotoRoute(page, item.path)
      await expect(page.locator('.help-title')).toContainText(item.title)
      await expect(page.locator('.help-page')).toBeVisible()
    }

    // 列表组件帮助：验证嵌入的 SlimLsTab 真实渲染与分页
    await gotoRoute(page, '/help/lstab')
    const lsTotal = await expectPaginationTotal(page)
    expect(lsTotal).toBeGreaterThan(0)

    // 菜单组件帮助：验证横版/竖版切换演示正常渲染
    await gotoRoute(page, '/help/menu')
    await expect(page.locator('.el-menu').first()).toBeVisible()

    // 审批组件帮助：验证在线发起体验与组件 API 标签页正常渲染
    await gotoRoute(page, '/help/flow')
    await expect(page.getByRole('button', { name: '一键发起测试审批' })).toBeVisible({ timeout: 15_000 })
    await expect(page.getByRole('tab', { name: /FlowInstanceDrawer/ })).toBeVisible()

    // 工具栏与弹窗帮助：点击函数式弹窗演示按钮
    await gotoRoute(page, '/help/uikit')
    const openDlgBtn = page.getByRole('button', { name: /打开表单弹窗/ }).first()
    await expect(openDlgBtn).toBeVisible()
    await openDlgBtn.click()
    const demoDlg = page.locator('.el-dialog:visible').last()
    await expect(demoDlg).toBeVisible()
    await demoDlg.getByRole('button', { name: '取消', exact: true }).click()
    await expect(demoDlg).toBeHidden()
  })

  test('普通用户 admin_sz 访问已授权帮助页正常，未授权 /help/flow 跳转 403', async ({ page }) => {
    await loginAs(page, E2E_USERS.user.username, E2E_USERS.user.password)

    await gotoRoute(page, '/help/dict')
    await expect(page.locator('.help-title')).toContainText('字典组件')

    await gotoRoute(page, '/help/uikit')
    await expect(page.locator('.help-title')).toContainText('表格工具栏与函数式弹窗')

    // ROLE_OPS 未分配流程模型管理（flow:def:list）权限，直访应跳转 /403
    await gotoRoute(page, '/flow/manage/def')
    await page.waitForURL(/#\/403/, { timeout: 10_000 })
  })
})
