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

test.describe('模块 02：组织权限（机构 / 用户 / 角色 / 菜单 / 岗位）', () => {
  test.beforeEach(async ({ page }) => {
    await loginAs(page, E2E_USERS.admin.username, E2E_USERS.admin.password)
  })

  test('机构管理：区划树筛选、查询重置、分页与完整 CRUD 闭环', async ({ page }) => {
    await gotoRoute(page, '/perm/org')
    await expect(page.locator('.tree-panel')).toBeVisible()
    await expect(page.locator('.tree-panel .el-tree-node').first()).toBeVisible()
    await expectPaginationTotal(page)

    // 点击左侧区划节点（深圳/福田）筛选再点全部恢复
    const futianNode = page.locator('.tree-panel .tree-node').filter({ hasText: '福田区' }).first()
    if (await futianNode.isVisible()) {
      await futianNode.click()
      await waitForLoadingDone(page)
      const allNode = page.locator('.tree-panel .tree-node').filter({ hasText: '全部区域' }).first()
      if (await allNode.isVisible()) {
        await allNode.click()
        await waitForLoadingDone(page)
      }
    }

    // 筛选查询、重置、分页
    const filterBar = page.locator('.filter-bar')
    await filterBar.getByPlaceholder('机构名称检索...').fill('集团总部')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body')).toContainText('集团总部')
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)

    // CRUD 闭环（e2e_ 前缀）
    const orgCode = e2eId('org').toUpperCase()
    const orgName = `${e2eId('机构')}`
    const updatedName = `${orgName}_已编辑`

    await page.getByRole('button', { name: '+ 新增机构' }).click()
    const drawer = page.locator('.el-drawer:visible').filter({ hasText: '新增组织机构' })
    await expect(drawer).toBeVisible()
    await fillFormItemInput(drawer, '机构编号', orgCode)
    await fillFormItemInput(drawer, '机构名称', orgName)
    await fillFormItemInput(drawer, '机构简称', 'E2E测试')
    await drawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /保存成功/)

    // 列表查到
    await filterBar.getByPlaceholder('机构编号...').fill(orgCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const row = page.locator('.el-table__body tr').filter({ hasText: orgCode }).first()
    await expect(row).toBeVisible()
    await expect(row).toContainText(orgName)
    await expect(row).toContainText('正常')

    // 编辑保存 + 停用状态切换
    await row.getByRole('button', { name: '编辑' }).click()
    const editDrawer = page.locator('.el-drawer:visible').filter({ hasText: '编辑组织机构' })
    await expect(editDrawer).toBeVisible()
    await fillFormItemInput(editDrawer, '机构名称', updatedName)
    await editDrawer.locator('.el-form-item').filter({ hasText: '是否停用' }).locator('.el-switch').click()
    await editDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /保存成功/)
    await expect(row).toContainText(updatedName)
    await expect(row).toContainText('停用')

    // 删除 + 刷新确认已删除
    await row.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认删除/)
    await expectToast(page, /已删除/)
    await page.reload()
    await waitForLoadingDone(page)
    await filterBar.getByPlaceholder('机构编号...').fill(orgCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body tr').filter({ hasText: orgCode })).toHaveCount(0)
  })

  test('用户管理：筛选查询、重置、分页与完整 CRUD + 状态切换闭环', async ({ page }) => {
    await gotoRoute(page, '/perm/user')
    await expectPaginationTotal(page)

    const filterBar = page.locator('.slim-filter-bar')
    await filterBar.getByPlaceholder('登录账号...').fill('admin')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body')).toContainText('系统管理员')
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)

    // demo.sql 含 241+ 用户，必可翻页
    await exercisePagination(page)

    const uname = e2eId('user')
    const rname = `E2E用户_${uname.slice(-6)}`
    const rnameEdit = `${rname}_改`

    await page.getByRole('button', { name: '+ 新增用户' }).click()
    const drawer = page.locator('.el-drawer:visible').filter({ hasText: '新增用户' })
    await expect(drawer).toBeVisible()
    await fillFormItemInput(drawer, '登录账号', uname)
    await fillFormItemInput(drawer, '姓名', rname)
    await fillFormItemInput(drawer, '工号', `E9${uname.slice(-4)}`)
    await fillFormItemInput(drawer, '手机号', '13900009999')
    await drawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /用户新增成功/)

    // 查询定位
    await filterBar.getByPlaceholder('登录账号...').fill(uname)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const row = page.locator('.el-table__body tr').filter({ hasText: uname }).first()
    await expect(row).toBeVisible()
    await expect(row).toContainText(rname)
    await expect(row).toContainText('正常')

    // 编辑保存 + 禁用状态切换
    await row.getByRole('button', { name: '编辑' }).click()
    const editDrawer = page.locator('.el-drawer:visible').filter({ hasText: '编辑用户' })
    await expect(editDrawer).toBeVisible()
    await fillFormItemInput(editDrawer, '姓名', rnameEdit)
    await editDrawer.locator('.el-form-item').filter({ hasText: '是否禁用' }).locator('.el-switch').click()
    await editDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /用户信息已更新/)
    await expect(row).toContainText(rnameEdit)
    await expect(row).toContainText('禁用')

    // 打开分配角色弹窗后关闭，验证交互正常
    await row.getByRole('button', { name: '分配角色' }).click()
    const roleDlg = page.locator('.el-dialog:visible').filter({ hasText: '分配角色' })
    await expect(roleDlg).toBeVisible()
    await roleDlg.getByRole('button', { name: '取消' }).click()
    await expect(roleDlg).toBeHidden()

    // 删除 + 刷新确认已删除
    await row.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认|删除/)
    await expectToast(page, /已删除|删除成功/)
    await page.reload()
    await waitForLoadingDone(page)
    await filterBar.getByPlaceholder('登录账号...').fill(uname)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body tr').filter({ hasText: uname })).toHaveCount(0)
  })

  test('角色管理：查询重置、分页、抽屉检查与完整 CRUD 闭环', async ({ page }) => {
    await gotoRoute(page, '/perm/role')
    await expectPaginationTotal(page)

    const filterBar = page.locator('.slim-filter-bar')
    await filterBar.getByPlaceholder('角色编码...').fill('ROLE_ADMIN')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body')).toContainText('超级管理员')
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)

    const roleCode = e2eId('role').toUpperCase()
    const roleName = `E2E角色_${roleCode.slice(-5)}`
    const roleNameEdit = `${roleName}_改`

    await page.getByRole('button', { name: '+ 新增角色' }).click()
    const drawer = page.locator('.el-drawer:visible').filter({ hasText: '新增角色' })
    await fillFormItemInput(drawer, '角色编码', roleCode)
    await fillFormItemInput(drawer, '角色名称', roleName)
    await drawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /角色已新增/)

    await filterBar.getByPlaceholder('角色编码...').fill(roleCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const row = page.locator('.el-table__body tr').filter({ hasText: roleCode }).first()
    await expect(row).toBeVisible()
    await expect(row).toContainText('启用')

    // 编辑 + 禁用状态切换
    await row.getByRole('button', { name: '编辑' }).click()
    const editDrawer = page.locator('.el-drawer:visible').filter({ hasText: '编辑角色' })
    await fillFormItemInput(editDrawer, '角色名称', roleNameEdit)
    await editDrawer.locator('.el-form-item').filter({ hasText: '是否禁用' }).locator('.el-switch').click()
    await editDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /角色已更新/)
    await expect(row).toContainText(roleNameEdit)
    await expect(row).toContainText('禁用')

    // 验证菜单授权抽屉与数据权限抽屉可正常打开
    await row.getByRole('button', { name: '菜单授权' }).click()
    const permDrawer = page.locator('.el-drawer:visible').filter({ hasText: /菜单授权|权限/ })
    await expect(permDrawer).toBeVisible()
    await permDrawer.locator('.el-drawer__close-btn').click()

    await row.getByRole('button', { name: '数据权限' }).click()
    const scopeDrawer = page.locator('.el-drawer:visible').filter({ hasText: /数据范围|数据权限/ })
    await expect(scopeDrawer).toBeVisible()
    await scopeDrawer.locator('.el-drawer__close-btn').click()

    // 删除 + 刷新确认已删除
    await row.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认|删除/)
    await expectToast(page, /已删除|删除成功/)
    await page.reload()
    await waitForLoadingDone(page)
    await filterBar.getByPlaceholder('角色编码...').fill(roleCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body tr').filter({ hasText: roleCode })).toHaveCount(0)
  })

  test('菜单权限：模块切换、树搜索与菜单模块/菜单节点 CRUD 闭环', async ({ page }) => {
    await gotoRoute(page, '/perm/menu')
    await expect(page.locator('.tree-panel')).toBeVisible()
    await expect(page.locator('.tree-panel .el-tree-node').first()).toBeVisible()

    // 树关键词检索与清除
    const searchBox = page.getByPlaceholder('搜索菜单名称 / 路由 / 权限标识...')
    await searchBox.fill('岗位管理')
    await expect(page.locator('.tree-panel')).toContainText('岗位管理')
    await searchBox.fill('')

    // 创建独立测试菜单模块，再在其下创建目录/菜单节点并完成编辑、状态切换与删除闭环
    const modCode = e2eId('mod').replace(/[^a-zA-Z0-9_]/g, '_')
    const modName = `E2E模块_${modCode.slice(-5)}`
    const menuName = `E2E菜单_${modCode.slice(-5)}`
    const menuNameEdit = `${menuName}_改`

    await page.getByRole('button', { name: '模块管理' }).click()
    const modDrawer = page.locator('.el-drawer:visible').filter({ hasText: '菜单模块管理' })
    await expect(modDrawer).toBeVisible()
    await modDrawer.getByRole('button', { name: '+ 新增模块' }).click()

    const modDlg = page.locator('.el-dialog:visible').filter({ hasText: '新增菜单模块' })
    await fillFormItemInput(modDlg, '模块名称', modName)
    await fillFormItemInput(modDlg, '模块编码', modCode)
    await modDlg.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /菜单模块已新增/)
    await modDrawer.locator('.el-drawer__close-btn').click()

    // 已自动切换到新模块，新增顶级目录与页面菜单
    await page.locator('.tree-subbar').getByRole('button', { name: '+ 新增顶级菜单' }).click()
    const menuDrawer = page.locator('.el-drawer:visible').last()
    await expect(menuDrawer).toBeVisible()
    await fillFormItemInput(menuDrawer, /名称/, menuName)
    await fillFormItemInput(menuDrawer, /目录路由前缀/, `/${modCode}`)
    await menuDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /菜单权限已新增|保存成功|新增成功/)

    // 树中查到新建节点，编辑名称并切换停用状态
    const createdNode = page.locator('.tree-panel .tree-node').filter({ hasText: menuName }).first()
    await expect(createdNode).toBeVisible()
    await createdNode.click()

    await page.locator('.detail-actions').getByRole('button', { name: '编辑', exact: true }).click()
    const editMenuDrawer = page.locator('.el-drawer:visible').last()
    await fillFormItemInput(editMenuDrawer, /名称/, menuNameEdit)
    await editMenuDrawer
      .locator('.el-form-item')
      .filter({ hasText: '是否停用' })
      .locator('.el-switch')
      .click()
    await editMenuDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /菜单权限已更新|保存成功|更新成功/)
    await expect(
      page.locator('.tree-panel .tree-node').filter({ hasText: menuNameEdit }).first()
    ).toBeVisible()
    await expect(page.locator('.tree-panel')).toContainText('停用')

    // 删除该测试菜单节点
    await page.locator('.detail-actions').getByRole('button', { name: '删除', exact: true }).click()
    await confirmMessageBox(page, /确认删除/)
    await expectToast(page, /删除成功/)
    await expect(page.locator('.tree-panel .tree-node').filter({ hasText: menuNameEdit })).toHaveCount(0)

    // 删除测试菜单模块并刷新确认已删除
    await page.getByRole('button', { name: '模块管理' }).click()
    await expect(modDrawer).toBeVisible()
    const modRow = modDrawer.locator('tr').filter({ hasText: modCode }).first()
    await expect(modRow).toBeVisible()
    await modRow.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认删除/)
    await expectToast(page, /删除成功/)
    await modDrawer.locator('.el-drawer__close-btn').click()

    await page.reload()
    await waitForLoadingDone(page)
    await page.getByRole('button', { name: '模块管理' }).click()
    await expect(page.locator('.el-drawer:visible').locator('tr').filter({ hasText: modCode })).toHaveCount(0)
    await page.locator('.el-drawer:visible .el-drawer__close-btn').click()
  })

  test('岗位管理：查询重置、分页与完整 CRUD + 状态切换闭环', async ({ page }) => {
    await gotoRoute(page, '/perm/post')
    await expectPaginationTotal(page)

    const filterBar = page.locator('.slim-filter-bar')
    await filterBar.getByPlaceholder('岗位编码...').fill('CEO')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body')).toContainText('总经理')
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)

    const postCode = e2eId('post').toUpperCase()
    const postName = `E2E岗位_${postCode.slice(-5)}`
    const postNameEdit = `${postName}_改`

    await page.getByRole('button', { name: '+ 新增岗位' }).click()
    const drawer = page.locator('.el-drawer:visible').filter({ hasText: '新增岗位' })
    await fillFormItemInput(drawer, '岗位编码', postCode)
    await fillFormItemInput(drawer, '岗位名称', postName)
    await fillFormItemInput(drawer, '职责说明', 'E2E自动化测试岗位')
    await drawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /岗位新增成功/)

    await filterBar.getByPlaceholder('岗位编码...').fill(postCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const row = page.locator('.el-table__body tr').filter({ hasText: postCode }).first()
    await expect(row).toBeVisible()
    await expect(row).toContainText('正常')

    // 编辑 + 状态切换（停用）
    await row.getByRole('button', { name: '编辑' }).click()
    const editDrawer = page.locator('.el-drawer:visible').filter({ hasText: '编辑岗位' })
    await fillFormItemInput(editDrawer, '岗位名称', postNameEdit)
    await editDrawer.locator('.el-form-item').filter({ hasText: '状态' }).locator('.el-switch').click()
    await editDrawer.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /岗位已更新/)
    await expect(row).toContainText(postNameEdit)
    await expect(row).toContainText('停用')

    // 验证状态下拉筛选能查到停用岗位
    await pickElSelectOption(page, filterBar.locator('.el-select').first(), '停用')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body tr').filter({ hasText: postCode })).toBeVisible()

    // 删除 + 刷新确认已删除
    await row.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认|删除/)
    await expectToast(page, /已删除|删除成功/)
    await page.reload()
    await waitForLoadingDone(page)
    await filterBar.getByPlaceholder('岗位编码...').fill(postCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body tr').filter({ hasText: postCode })).toHaveCount(0)
  })
})
