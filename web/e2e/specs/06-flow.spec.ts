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

test.describe('模块 06：流程管理（模型设计器 / 复制草稿 / 发起与审批流转 / 流程监控）', () => {
  test.beforeEach(async ({ page }) => {
    await loginAs(page, E2E_USERS.admin.username, E2E_USERS.admin.password)
  })

  test('流程模型：查询重置、分页、分类管理、设计器画布节点/角色渲染、复制草稿删除与模型 CRUD 闭环', async ({
    page,
    context
  }) => {
    await gotoRoute(page, '/flow/manage/def')
    await expectPaginationTotal(page)

    const filterBar = page.locator('.slim-filter-bar')
    await filterBar.getByPlaceholder('流程编码...').fill('demo_leave_apply')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body')).toContainText('员工请假审批')
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)

    // 1. 流程分类管理弹窗 CRUD
    const catCode = e2eId('fc')
    const catName = `E2E分类_${catCode.slice(-5)}`
    await page.getByRole('button', { name: '分类管理' }).click()
    const catDlg = page.locator('.el-dialog:visible').filter({ hasText: '流程分类管理' })
    await expect(catDlg).toBeVisible()
    await catDlg.getByPlaceholder('分类编码').fill(catCode)
    await catDlg.getByPlaceholder('分类名称').fill(catName)
    await catDlg.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(page, /保存成功/)
    const catRow = catDlg.locator('tr').filter({ hasText: catCode }).first()
    await expect(catRow).toBeVisible()
    await catRow.getByRole('button', { name: '删除' }).click()
    await expectToast(page, /删除成功/)
    await catDlg.getByRole('button', { name: '取消' }).click()
    await expect(catDlg).toBeHidden()

    // 2. 专项：打开「员工请假审批」流程设计器，验证画布自定义节点标题与角色正常渲染
    const leaveRow = page.locator('.el-table__body tr').filter({ hasText: 'demo_leave_apply' }).first()
    await expect(leaveRow).toBeVisible()
    const [designPage] = await Promise.all([
      context.waitForEvent('page'),
      leaveRow.getByRole('button', { name: '流程设计' }).click()
    ])
    await designPage.waitForLoadState('domcontentloaded')
    await waitForLoadingDone(designPage)

    const canvasNodes = designPage.locator('.vf-node')
    await expect(canvasNodes.first()).toBeVisible({ timeout: 15_000 })
    await expect(designPage.locator('.vf-node .vf-title').filter({ hasText: '发起请假申请' })).toBeVisible()
    const approveNode = designPage.locator('.vf-node').filter({ hasText: '部门主管审批' }).first()
    await expect(approveNode).toBeVisible()
    await expect(approveNode.locator('.vf-body')).toContainText('角色：超级管理员')

    // 点击审批节点验证节点属性抽屉可打开
    await approveNode.click()
    const nodeDrawer = designPage.locator('.el-drawer:visible').filter({ hasText: '审批节点配置' })
    await expect(nodeDrawer).toBeVisible()
    await nodeDrawer.getByRole('button', { name: '取消' }).click()
    await expect(nodeDrawer).toBeHidden()
    await designPage.close()

    // 3. 专项：复制草稿并删除
    const overtimeRow = page.locator('.el-table__body tr').filter({ hasText: 'demo_overtime_apply' }).first()
    await expect(overtimeRow).toBeVisible()
    const beforeCodes = await page.locator('.el-table__body tr td:nth-child(2)').allTextContents()
    await overtimeRow.getByRole('button', { name: '复制' }).click()
    await expectToast(page, /已复制为新草稿流程/)
    await waitForLoadingDone(page)

    // 筛选草稿，找出新生成的副本编码
    await pickElSelectOption(page, filterBar.locator('.el-select').nth(1), '草稿')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const draftRows = page.locator('.el-table__body tr')
    const draftCount = await draftRows.count()
    let copiedRowIndex = -1
    let copiedCode = ''
    for (let i = 0; i < draftCount; i++) {
      const codeText = ((await draftRows.nth(i).locator('td').nth(1).textContent()) || '').trim()
      if (codeText && !beforeCodes.includes(codeText)) {
        copiedRowIndex = i
        copiedCode = codeText
        break
      }
    }
    expect(copiedRowIndex, '未找到复制生成的新草稿流程').toBeGreaterThanOrEqual(0)
    await draftRows.nth(copiedRowIndex).getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认删除/)
    await expectToast(page, /删除成功/)
    await page.reload()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body tr').filter({ hasText: copiedCode })).toHaveCount(0)

    // 4. 新建 e2e_ 流程模型（设计器填写属性 -> 校验 -> 保存 -> 发布）-> 列表查到 -> 挂起/启用 -> 删除
    const flowCode = e2eId('flow')
    const flowName = `E2E流程_${flowCode.slice(-5)}`
    const [newDesignPage] = await Promise.all([
      context.waitForEvent('page'),
      page.getByRole('button', { name: '+ 新增流程模型' }).click()
    ])
    await newDesignPage.waitForLoadState('domcontentloaded')
    await waitForLoadingDone(newDesignPage)

    await fillFormItemInput(newDesignPage.locator('.meta-pane'), '流程名称', flowName)
    await fillFormItemInput(newDesignPage.locator('.meta-pane'), '流程编码', flowCode)
    await newDesignPage.locator('.el-radio-button').filter({ hasText: '1. 审批流程画布' }).click()
    await expect(newDesignPage.locator('.vf-node').first()).toBeVisible()

    // 给默认审批节点配置发起人本人，确保合法性校验通过
    const defaultApprove = newDesignPage.locator('.vf-node.type-approve').first()
    if (await defaultApprove.isVisible()) {
      await defaultApprove.click()
      const nDrawer = newDesignPage.locator('.el-drawer:visible').filter({ hasText: '审批节点配置' })
      await expect(nDrawer).toBeVisible()
      const addRuleBtn = nDrawer.getByRole('button', { name: /\+ 添加|添加审批人/ }).first()
      if (await addRuleBtn.isVisible()) {
        await addRuleBtn.click()
        const typeSelect = nDrawer.locator('.el-select').first()
        await pickElSelectOption(newDesignPage, typeSelect, '发起人本人')
      }
      await nDrawer.getByRole('button', { name: '保存', exact: true }).click()
    }

    await newDesignPage.getByRole('button', { name: '合法性校验' }).click()
    await newDesignPage.getByRole('button', { name: '保存', exact: true }).click()
    await expectToast(newDesignPage, /流程设计已保存/)
    await newDesignPage.getByRole('button', { name: '发布版本' }).click()
    await expectToast(newDesignPage, /发布成功/)
    await newDesignPage.close()

    await filterBar.getByPlaceholder('流程编码...').fill(flowCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    const createdRow = page.locator('.el-table__body tr').filter({ hasText: flowCode }).first()
    await expect(createdRow).toBeVisible()
    await expect(createdRow).toContainText('已发布')

    // 状态切换：挂起 -> 启用
    await createdRow.getByRole('button', { name: '挂起' }).click()
    await expectToast(page, /已挂起流程/)
    await expect(createdRow).toContainText('已挂起')
    await createdRow.getByRole('button', { name: '启用' }).click()
    await expectToast(page, /已启用流程/)

    // 删除 + 刷新确认已删除
    await createdRow.getByRole('button', { name: '删除' }).click()
    await confirmMessageBox(page, /确认删除/)
    await expectToast(page, /删除成功/)
    await page.reload()
    await waitForLoadingDone(page)
    await filterBar.getByPlaceholder('流程编码...').fill(flowCode)
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)
    await expect(page.locator('.el-table__body tr').filter({ hasText: flowCode })).toHaveCount(0)
  })

  test('流程发起与审批流转闭环 + 流程监控筛选分页验证', async ({ page }) => {
    // 1. 前往「组件帮助 -> 审批组件」，使用 SlimFlowStartButton 发起 2 天请假审批（单级主管审批后直达办结）
    await gotoRoute(page, '/help/flow')
    const daysInput = page.locator('.demo-body .el-input-number input').first()
    await daysInput.fill('2')
    await daysInput.blur()

    await page.getByRole('button', { name: '一键发起测试审批' }).click()
    const confirmDlg = page.locator('.el-dialog:visible').filter({ hasText: '提交审批确认' })
    await expect(confirmDlg).toBeVisible()
    await expect(confirmDlg).toContainText('部门主管审批')
    const commentTag = e2eId('flow_start')
    await fillFormItemInput(confirmDlg, '申请说明', commentTag)
    await confirmDlg.getByRole('button', { name: '保存', exact: true }).click()

    // 发起后自动跳转 /flow/manage/instance
    await page.waitForURL(/#\/flow\/manage\/instance/, { timeout: 15_000 })
    await waitForLoadingDone(page)
    await expectPaginationTotal(page)

    // 2. 验证流程监控列表筛选、重置与分页
    const filterBar = page.locator('.slim-filter-bar')
    await filterBar.getByPlaceholder('流程标题...').fill('组件帮助演示请假')
    await filterBar.getByRole('button', { name: '查询', exact: true }).click()
    await waitForLoadingDone(page)

    const targetRow = page
      .locator('.el-table__body tr')
      .filter({ hasText: '组件帮助演示请假' })
      .filter({ hasText: '审批中' })
      .first()
    await expect(targetRow).toBeVisible({ timeout: 10_000 })

    // 3. 打开详情抽屉，执行「同意」推动流转至「已通过」
    await targetRow.getByRole('button', { name: '详情' }).click()
    const insDrawer = page.locator('.el-drawer:visible').filter({ hasText: '组件帮助演示请假' })
    await expect(insDrawer).toBeVisible()
    await expect(insDrawer.locator('.slim-flow-panel')).toBeVisible()
    await expect(insDrawer).toContainText('部门主管审批')

    await insDrawer.locator('.slim-flow-panel textarea').fill(`同意_${commentTag}`)
    await insDrawer.locator('.slim-flow-panel').getByRole('button', { name: '同意', exact: true }).click()
    await expectToast(page, /审批通过|操作成功|已同意|成功/)

    // 验证状态已流转为「已通过」且进度图与时间线可见
    await expect(insDrawer).toContainText('已通过', { timeout: 10_000 })
    await insDrawer.locator('.el-tabs__item').filter({ hasText: '流程图进度' }).click()
    await expect(insDrawer.locator('.vf-node').first()).toBeVisible({ timeout: 10_000 })
    await insDrawer.locator('.el-drawer__close-btn').click()

    // 验证重置与分页交互
    await filterBar.getByRole('button', { name: '重置', exact: true }).click()
    await waitForLoadingDone(page)
    await exercisePagination(page)
  })
})
