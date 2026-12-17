<script setup lang="ts">
import { defineComponent, h, ref } from 'vue'
import { ElButton, ElMessage } from 'element-plus'
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import type { TableColumnOption } from '@/components/common/SlimTableToolbar.vue'
import { openDialog, openDialogAsync } from '@/components/common/SlimDialog'
import DemoDialogForm, { type DemoDialogResult } from './DemoDialogForm.vue'

// 1. 通用表格工具栏试测数据
const DEMO_COLUMNS: TableColumnOption[] = [
  { key: 'code', label: '任务编号', locked: true },
  { key: 'name', label: '任务名称', locked: true },
  { key: 'owner', label: '负责人' },
  { key: 'dept', label: '所属部门' },
  { key: 'status', label: '状态' },
  { key: 'updatedAt', label: '最近更新时间', defaultHidden: false }
]

const demoLoading = ref(false)
const lastRefreshAt = ref('未刷新')
const demoRows = ref([
  {
    code: 'TSK-2026-01',
    name: '季度权限巡检复核',
    owner: '林晓川',
    dept: '信息安全部',
    status: '进行中',
    updatedAt: '2026-12-12 09:20:00'
  },
  {
    code: 'TSK-2026-02',
    name: '核心表 CDC 规则上线',
    owner: '陈思远',
    dept: '数据平台组',
    status: '已完成',
    updatedAt: '2026-12-12 10:05:18'
  },
  {
    code: 'TSK-2026-03',
    name: '低代码财务汇总列表发布',
    owner: '周明远',
    dept: '财务运营组',
    status: '待审批',
    updatedAt: '2026-12-12 11:32:44'
  }
])

function handleDemoRefresh() {
  demoLoading.value = true
  window.setTimeout(() => {
    lastRefreshAt.value = new Date().toLocaleTimeString()
    demoLoading.value = false
    ElMessage.success('表格数据已刷新')
  }, 360)
}

// 2. 函数式弹窗试测
const lastDialogResult = ref('')

function handleOpenCallbackDialog() {
  openDialog<DemoDialogResult>({
    title: '填写处理意见（onConfirm 自动 loading）',
    width: '500px',
    draggable: true,
    component: DemoDialogForm,
    props: { initialTitle: '确认通过并归档' },
    async onConfirm(instance, close) {
      const res = (await instance?.submit?.()) as DemoDialogResult | false | undefined
      if (!res) return false
      lastDialogResult.value = `[onConfirm] ${res.category}：${res.title}${res.remark ? `（${res.remark}）` : ''}`
      ElMessage.success('提交成功')
      close(res)
    }
  })
}

async function handleOpenAsyncDialog() {
  const res = await openDialogAsync<DemoDialogResult>({
    title: 'Promise 风格弹窗（await 获取返回值）',
    width: '500px',
    confirmText: '保存并返回',
    component: DemoDialogForm,
    props: {
      initialTitle: '批量分配角色复核',
      initialCategory: '批量操作',
      showNestedHint: true
    }
  })
  if (res) {
    lastDialogResult.value = `[await] ${res.category}：${res.title}${res.remark ? `（${res.remark}）` : ''}`
    ElMessage.success('已收到弹窗返回结果')
  }
}

const JsonPreviewBody = defineComponent({
  props: {
    payload: { type: String, required: true }
  },
  emits: ['close'],
  setup(props, { emit }) {
    return () =>
      h('div', { class: 'json-preview-wrap' }, [
        h('pre', { class: 'json-preview-pre' }, props.payload),
        h('div', { class: 'json-preview-foot' }, [
          h(
            ElButton,
            {
              type: 'primary',
              plain: true,
              onClick: () => {
                openDialog({
                  title: '嵌套第二层弹窗示例',
                  width: '400px',
                  confirmText: '知道了',
                  component: defineComponent({
                    setup: () => () =>
                      h(
                        'p',
                        { style: 'margin:0;line-height:1.65;color:var(--slim-text-secondary)' },
                        '函数式弹窗栈天然支持多层嵌套，关闭后各自独立销毁，且完全继承全局主题、Pinia 与中文 Locale。'
                      )
                  })
                })
              }
            },
            () => '打开嵌套子弹窗'
          ),
          h(ElButton, { onClick: () => emit('close') }, () => '关闭')
        ])
      ])
  }
})

function handleOpenPreviewDialog() {
  openDialog({
    title: '只读预览弹窗（hideFooter + 嵌套演示）',
    width: '560px',
    hideFooter: true,
    closeOnClickModal: true,
    component: JsonPreviewBody,
    props: {
      payload: JSON.stringify(
        {
          listCode: 'sys_user_list',
          storageKey: 'sys-user',
          features: ['refresh', 'density', 'column-persist', 'pseudo-fullscreen'],
          dialogStack: 'App.vue -> SlimDialogHost'
        },
        null,
        2
      )
    }
  })
}

const CODE_TABLE_TOOLBAR = `<script setup lang="ts">
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import type { TableColumnOption } from '@/components/common/SlimTableToolbar.vue'

const TABLE_COLUMNS: TableColumnOption[] = [
  { key: 'username', label: '登录账号', locked: true }, // 锁定必显
  { key: 'phone', label: '手机号' },
  { key: 'createTime', label: '创建时间', defaultHidden: true } // 默认隐藏
]
${'</'}script>

<template>
  <!-- 传入 columns 或监听 @refresh 即自动在表头右侧开启工具栏 -->
  <SlimPageShell
    title="用户列表"
    storage-key="sys-user"
    :columns="TABLE_COLUMNS"
    :refreshing="loading"
    @refresh="loadTable"
  >
    <template #default="{ tableSize, isColVisible }">
      <el-table :data="list" :size="tableSize" height="100%" stripe>
        <el-table-column v-if="isColVisible('username')" prop="username" label="账号" />
        <el-table-column v-if="isColVisible('phone')" prop="phone" label="手机号" />
        <el-table-column v-if="isColVisible('createTime')" prop="createTime" label="创建时间" />
      </el-table>
    </template>
  </SlimPageShell>
</template>`

const CODE_FUNCTIONAL_DIALOG = `import { openDialog, openDialogAsync } from '@/components/common/SlimDialog'
import AssignRoleForm from './AssignRoleForm.vue'

// 方式 1：回调模式（点击确定自动切 loading，防重复提交）
openDialog({
  title: '分配角色',
  width: '480px',
  component: AssignRoleForm,
  props: { userId: row.id },
  async onConfirm(formRef, close) {
    const ok = await formRef?.submit?.()
    if (!ok) return false // 返回 false 阻止关闭
    close()
    loadTable()
  }
})

// 方式 2：Promise 模式（子组件只需 defineExpose({ submit })）
const result = await openDialogAsync({
  title: '填写审批意见',
  component: ApproveOpinionForm,
  props: { taskId }
})
if (result) {
  await submitApproval(result)
}`

const API_ROWS = [
  {
    target: 'SlimPageShell',
    prop: 'columns / storageKey',
    desc: '传入列清单开启列显隐设置，storageKey 自动持久化勾选状态到 localStorage'
  },
  {
    target: 'SlimPageShell',
    prop: '@refresh / :refreshing',
    desc: '绑定 @refresh 后自动显示刷新按钮并联动旋转加载态'
  },
  {
    target: 'SlimPageShell',
    prop: '#default="{ tableSize, isColVisible, isFullscreen }"',
    desc: '作用域插槽暴露当前单表密度、列可见性判定函数与伪全屏状态（支持 Esc 退出）'
  },
  {
    target: 'openDialog',
    prop: 'component / props / title / width',
    desc: '一行唤起任意 Vue 组件弹窗，挂载在 App.vue 内部自动继承 Pinia / Router / I18n / 指令'
  },
  {
    target: 'openDialog',
    prop: 'onConfirm(instance, close)',
    desc: '内置按钮 loading 防连点；未传 onConfirm 时自动调用子组件 defineExpose({ submit })'
  },
  {
    target: 'openDialogAsync',
    prop: 'Promise<T | undefined>',
    desc: 'Promise 语法糖，await 获取确认返回值（取消返回 undefined）；退场 @closed 后自动销毁无脏数据'
  }
]
</script>

<template>
  <div class="doc-stack">
    <!-- 1. 通用表格工具栏在线试测 -->
    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>1. 通用表格工具栏在线试测（刷新 / 密度 / 列显隐记忆 / 伪全屏）</h3>
        <span class="raw-hint" style="margin-left: auto">最近刷新：{{ lastRefreshAt }}</span>
      </div>
      <div class="demo-body">
        <SlimPageShell
          title="示例任务列表（点右侧图标体验刷新、密度、列显隐与全屏）"
          :fill-height="false"
          storage-key="help-uikit-demo"
          :columns="DEMO_COLUMNS"
          :refreshing="demoLoading"
          @refresh="handleDemoRefresh"
        >
          <template #default="{ tableSize, isColVisible }">
            <el-table v-loading="demoLoading" :data="demoRows" :size="tableSize" stripe style="width: 100%">
              <el-table-column v-if="isColVisible('code')" prop="code" label="任务编号" width="140">
                <template #default="{ row }">
                  <code class="inline-code">{{ row.code }}</code>
                </template>
              </el-table-column>
              <el-table-column v-if="isColVisible('name')" prop="name" label="任务名称" min-width="200" />
              <el-table-column v-if="isColVisible('owner')" prop="owner" label="负责人" width="110" />
              <el-table-column v-if="isColVisible('dept')" prop="dept" label="所属部门" width="140" />
              <el-table-column v-if="isColVisible('status')" prop="status" label="状态" width="100">
                <template #default="{ row }">
                  <el-tag
                    :type="
                      row.status === '已完成' ? 'success' : row.status === '进行中' ? 'primary' : 'warning'
                    "
                    effect="light"
                  >
                    {{ row.status }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column
                v-if="isColVisible('updatedAt')"
                prop="updatedAt"
                label="最近更新时间"
                width="175"
              />
            </el-table>
          </template>
        </SlimPageShell>
      </div>
    </div>

    <!-- 2. 函数式弹窗在线试测 -->
    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>2. 函数式弹窗（openDialog / openDialogAsync）在线试测</h3>
      </div>
      <div class="demo-body">
        <div class="demo-inline">
          <el-button type="primary" @click="handleOpenCallbackDialog">
            打开表单弹窗（onConfirm 回调）
          </el-button>
          <el-button type="success" plain @click="handleOpenAsyncDialog">
            Promise 弹窗（await openDialogAsync）
          </el-button>
          <el-button plain @click="handleOpenPreviewDialog">无底部预览弹窗（支持嵌套弹窗）</el-button>
        </div>

        <div v-if="lastDialogResult" class="action-log-bar">
          最近一次弹窗回传结果：
          <strong>{{ lastDialogResult }}</strong>
        </div>
        <div v-else class="raw-hint">
          提示：点击上方按钮体验零 visible 状态、异步确定自动 loading、关闭销毁无脏数据与多层嵌套弹窗。
        </div>
      </div>
    </div>

    <!-- 3. 代码示例 -->
    <div class="code-two-col">
      <div class="slim-card doc-card">
        <div class="doc-head">
          <span class="title-bar" />
          <h3>3. SlimPageShell 表格工具栏接入示例</h3>
          <el-button
            v-copy="{ text: CODE_TABLE_TOOLBAR, message: '代码已复制到剪贴板' }"
            link
            type="primary"
            style="margin-left: auto"
          >
            复制代码
          </el-button>
        </div>
        <pre class="code-block"><code>{{ CODE_TABLE_TOOLBAR }}</code></pre>
      </div>

      <div class="slim-card doc-card">
        <div class="doc-head">
          <span class="title-bar" />
          <h3>4. openDialog 函数式弹窗调用示例</h3>
          <el-button
            v-copy="{ text: CODE_FUNCTIONAL_DIALOG, message: '代码已复制到剪贴板' }"
            link
            type="primary"
            style="margin-left: auto"
          >
            复制代码
          </el-button>
        </div>
        <pre class="code-block"><code>{{ CODE_FUNCTIONAL_DIALOG }}</code></pre>
      </div>
    </div>

    <!-- 4. 配置速查 -->
    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>5. 核心属性与方法速查</h3>
      </div>
      <div class="doc-tables">
        <el-table :data="API_ROWS" stripe style="width: 100%">
          <el-table-column prop="target" label="模块" width="145">
            <template #default="{ row }">
              <el-tag type="primary" effect="light">{{ row.target }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="prop" label="属性 / API" width="320">
            <template #default="{ row }">
              <code class="inline-code">{{ row.prop }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="desc" label="说明" min-width="300" />
        </el-table>
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss" src="./helpDocs.scss" />
<style lang="scss">
.json-preview-wrap {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.json-preview-pre {
  margin: 0;
  padding: 14px 16px;
  border-radius: var(--slim-radius);
  background: #0f172a;
  color: #e2e8f0;
  font-family: Consolas, monospace;
  font-size: 13px;
  line-height: 1.6;
  overflow-x: auto;
}

.json-preview-foot {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
