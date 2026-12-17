import { E2E_USERS, expect, test } from '../fixtures/test'
import {
  expectToast,
  fillFormItemInput,
  gotoRoute,
  loginAs,
  logoutViaUi,
  waitForLoadingDone
} from '../helpers/ui'

test.describe('模块 10：个人中心（资料编辑 / 密码校验 / 安全退出）', () => {
  test('普通用户 admin_sz 个人资料加载、编辑保存并还原、密码不一致前端校验与退出登录', async ({ page }) => {
    await loginAs(page, E2E_USERS.user.username, E2E_USERS.user.password)

    // 点击顶栏头像跳转个人中心
    await page.locator('.top-user-trigger').click()
    await page.waitForURL(/#\/profile/, { timeout: 10_000 })
    await waitForLoadingDone(page)

    const profileCard = page.locator('.profile-grid .panel').first()
    await expect(profileCard).toContainText(E2E_USERS.user.username)
    // 等待 ProfileView onMounted 的 refreshAccess() 完成并回填表单后再操作，避免异步覆盖输入
    await expect(profileCard.getByPlaceholder('请输入姓名')).not.toHaveValue('', { timeout: 10_000 })

    // 读取原个人备注并修改保存，刷新确认持久化后恢复原备注（保持原有数据幂等）
    const remarkItem = profileCard.locator('.el-form-item').filter({ hasText: '个人备注' })
    const remarkInput = remarkItem.locator('textarea')
    const originalRemark = await remarkInput.inputValue()
    const tempRemark = 'e2e_临时个人备注校验'

    await remarkInput.fill(tempRemark)
    await profileCard.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /个人资料已保存/)

    await page.reload()
    await waitForLoadingDone(page)
    await expect(profileCard.getByPlaceholder('请输入姓名')).not.toHaveValue('', { timeout: 10_000 })
    await expect(remarkInput).toHaveValue(tempRemark)

    // 恢复原始备注
    await remarkInput.fill(originalRemark)
    await profileCard.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /个人资料已保存/)

    // 密码修改前端校验分支：两次新密码不一致应提示警告而不发错误请求
    const pwdCard = page.locator('.profile-grid .panel').nth(1)
    await fillFormItemInput(pwdCard, /原密码|当前密码/, '1')
    await fillFormItemInput(pwdCard, /新密码/, 'new_pass_123')
    await fillFormItemInput(pwdCard, /确认/, 'mismatch_pass_456')
    await pwdCard
      .getByRole('button', { name: /保存|修改密码/ })
      .first()
      .click()
    await expectToast(page, /两次输入的新密码不一致/)

    // 通过顶栏退出登录
    await gotoRoute(page, '/home')
    await logoutViaUi(page)
  })
})
