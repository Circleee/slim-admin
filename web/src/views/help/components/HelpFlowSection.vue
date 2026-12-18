<script setup lang="ts">
import { computed, defineAsyncComponent, ref } from 'vue'
import { useRouter } from 'vue-router'
import { copyHelpCode } from './helpUtils'
import { DEMO_FLOW_DETAIL, DEMO_FLOW_INSTANCE_ID, DEMO_FLOW_TRACK } from './helpFlowDemoData'

const SlimFlowStartButton = defineAsyncComponent(
  () => import('@/components/engines/SlimFlow/SlimFlowStartButton.vue')
)
const FlowInstanceDrawer = defineAsyncComponent(
  () => import('@/components/engines/SlimFlow/FlowInstanceDrawer.vue')
)
const SlimFlowPanel = defineAsyncComponent(() => import('@/components/engines/SlimFlow/SlimFlowPanel.vue'))
const SlimFlowTimeline = defineAsyncComponent(
  () => import('@/components/engines/SlimFlow/SlimFlowTimeline.vue')
)

type FlowApiKind = '属性' | '事件' | '方法'
type FlowComponentKey = 'start' | 'drawer' | 'panel' | 'timeline'

interface FlowApiRow {
  kind: FlowApiKind
  name: string
  type: string
  def: string
  desc: string
}

interface FlowComponentDoc {
  key: FlowComponentKey
  name: string
  title: string
  group: '常用组合' | '自定义拆分'
  summary: string
  code: string
  apis: FlowApiRow[]
}

const router = useRouter()
const demoLeaveDays = ref(4)
const activeDocTab = ref<FlowComponentKey>('start')
const demoDrawerVisible = ref(false)
const demoTimelineMode = ref<'both' | 'timeline' | 'graph'>('both')

const FLOW_COMPONENT_DOCS: FlowComponentDoc[] = [
  {
    key: 'start',
    name: 'SlimFlowStartButton',
    title: '发起审批按钮',
    group: '常用组合',
    summary: '放在业务单据或列表页，一键发起审批，提交前自动预演下一节点与审批人。',
    code: `<SlimFlowStartButton
  flow-code="demo_leave_apply"
  biz-type="CUSTOM_PAGE"
  :biz-key="order.id"
  :biz-summary="{ 请假天数: order.days + ' 天', 事由: order.reason }"
  :variables="{ days: order.days }"
  @started="(res) => onStarted(res)"
/>`,
    apis: [
      {
        kind: '属性',
        name: 'flowCode',
        type: 'string（必填）',
        def: '-',
        desc: '已发布流程模型的编码（如 demo_leave_apply）'
      },
      {
        kind: '属性',
        name: 'bizType',
        type: "'SUMMARY' | 'CUSTOM_PAGE' | 'DYNAMIC_FORM'",
        def: "'SUMMARY'",
        desc: '业务单据承载类型：摘要卡片 / 自定义业务页 / 动态表单'
      },
      {
        kind: '属性',
        name: 'bizKey',
        type: 'string',
        def: "''",
        desc: '关联业务表主键 ID（回写业务单据状态时使用）'
      },
      { kind: '属性', name: 'bizRef', type: 'string', def: "''", desc: '自定义页面路由路径或动态表单编码' },
      {
        kind: '属性',
        name: 'title',
        type: 'string',
        def: "''",
        desc: '审批实例标题（留空按流程名 + 发起人自动生成）'
      },
      {
        kind: '属性',
        name: 'bizSummary',
        type: 'Record<string, unknown>',
        def: '{}',
        desc: '审批抽屉顶部展示的业务摘要键值对'
      },
      {
        kind: '属性',
        name: 'attachments',
        type: 'string[]',
        def: '[]',
        desc: '随审批单一同提交的附件 URL 列表'
      },
      {
        kind: '属性',
        name: 'variables',
        type: 'Record<string, unknown>',
        def: '{}',
        desc: '传入流程引擎的分支路由变量，如 { days: 5, amount: 12000 }'
      },
      { kind: '属性', name: 'buttonText', type: 'string', def: "'提交审批'", desc: '触发按钮文案' },
      {
        kind: '属性',
        name: 'buttonType',
        type: "'primary' | 'success' | 'warning' | 'danger' | 'info' | 'default'",
        def: "'primary'",
        desc: '按钮主题色'
      },
      { kind: '属性', name: 'disabled', type: 'boolean', def: 'false', desc: '是否禁用发起按钮' },
      {
        kind: '事件',
        name: '@started',
        type: '(result: FlowStartResult) => void',
        def: '-',
        desc: '发起成功后触发，返回 { instanceId, instanceNo, title, bizStatus, currentNodeNames }'
      }
    ]
  },
  {
    key: 'drawer',
    name: 'FlowInstanceDrawer',
    title: '审批详情抽屉',
    group: '常用组合',
    summary: '传入实例 ID 一键打开办理抽屉，内部已集成业务摘要、附件、操作栏与进度图。',
    code: `<FlowInstanceDrawer
  v-model="drawerVisible"
  :instance-id="currentInstanceId"
  @changed="reloadTable"
/>`,
    apis: [
      {
        kind: '属性',
        name: 'modelValue / v-model',
        type: 'boolean',
        def: 'false',
        desc: '控制审批详情抽屉显隐'
      },
      {
        kind: '属性',
        name: 'instanceId',
        type: 'string | null',
        def: 'null',
        desc: '要查看或处理的审批实例 ID'
      },
      {
        kind: '事件',
        name: '@update:modelValue',
        type: '(visible: boolean) => void',
        def: '-',
        desc: '抽屉关闭时同步显隐状态'
      },
      {
        kind: '事件',
        name: '@changed',
        type: '() => void',
        def: '-',
        desc: '抽屉内完成任意审批动作后触发，用于通知外层列表刷新'
      }
    ]
  },
  {
    key: 'panel',
    name: 'SlimFlowPanel',
    title: '审批操作面板',
    group: '自定义拆分',
    summary: '嵌入自定义单据详情页，按当前登录人权限自动展示同意、退回、拒绝、转办、加签等按钮。',
    code: `<SlimFlowPanel
  ref="flowPanelRef"
  :instance-id="order.flowInstanceId"
  @loaded="onFlowLoaded"
  @success="onFlowSuccess"
/>`,
    apis: [
      {
        kind: '属性',
        name: 'instanceId',
        type: 'string | null（必填）',
        def: '-',
        desc: '审批实例 ID；自动查询当前登录人可执行操作并渲染操作区'
      },
      {
        kind: '事件',
        name: '@loaded',
        type: '(detail: InstanceDetailView) => void',
        def: '-',
        desc: '实例详情加载完成时触发，可读取 myActiveTask、fieldPerms 与 bizStatus'
      },
      {
        kind: '事件',
        name: '@success',
        type: '(detail: InstanceDetailView) => void',
        def: '-',
        desc: '执行同意 / 退回 / 拒绝 / 转办 / 加签 / 撤回 / 撤销成功后触发'
      },
      {
        kind: '方法',
        name: 'reload()',
        type: '() => Promise<void>',
        def: '-',
        desc: '通过 ref 手动重新拉取当前实例待办与可执行操作'
      }
    ]
  },
  {
    key: 'timeline',
    name: 'SlimFlowTimeline',
    title: '审批轨迹与进度图',
    group: '自定义拆分',
    summary: '嵌入自定义单据详情页，支持时间线、只读进度流程图或双标签页切换展示。',
    code: `<SlimFlowTimeline
  ref="flowTimelineRef"
  :instance-id="order.flowInstanceId"
  mode="both"
  graph-height="420px"
/>`,
    apis: [
      { kind: '属性', name: 'instanceId', type: 'string | null（必填）', def: '-', desc: '审批实例 ID' },
      {
        kind: '属性',
        name: 'mode',
        type: "'timeline' | 'graph' | 'both'",
        def: "'both'",
        desc: '展示形态：仅时间线、仅只读流程图进度，或双标签页切换'
      },
      { kind: '属性', name: 'graphHeight', type: 'string', def: "'420px'", desc: '只读进度流程图画布高度' },
      {
        kind: '方法',
        name: 'reload()',
        type: '() => Promise<void>',
        def: '-',
        desc: '通过 ref 重新加载审批轨迹与进度高亮（常在 SlimFlowPanel 的 @success 中调用）'
      }
    ]
  }
]

const currentDoc = computed(
  () => FLOW_COMPONENT_DOCS.find((item) => item.key === activeDocTab.value) || FLOW_COMPONENT_DOCS[0]
)

function kindTagType(kind: FlowApiKind): 'info' | 'primary' | 'warning' {
  if (kind === '事件') return 'primary'
  if (kind === '方法') return 'warning'
  return 'info'
}
</script>

<template>
  <div class="doc-stack">
    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>组件分工（4 个业务接入组件）</h3>
      </div>
      <div class="flow-overview-grid">
        <button
          v-for="item in FLOW_COMPONENT_DOCS"
          :key="item.key"
          type="button"
          class="flow-overview-card"
          :class="{ active: activeDocTab === item.key }"
          @click="activeDocTab = item.key"
        >
          <div class="flow-overview-top">
            <span class="flow-overview-name">{{ item.title }}</span>
            <el-tag :type="item.group === '常用组合' ? 'primary' : 'info'" effect="light">
              {{ item.group }}
            </el-tag>
          </div>
          <code class="inline-code">{{ item.name }}</code>
          <p class="flow-overview-desc">{{ item.summary }}</p>
        </button>
      </div>
    </div>

    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>组件预览与 API 参考</h3>
      </div>
      <div class="doc-tables">
        <el-tabs v-model="activeDocTab" class="flow-api-tabs">
          <el-tab-pane
            v-for="item in FLOW_COMPONENT_DOCS"
            :key="item.key"
            :name="item.key"
            :label="`${item.name}（${item.title}）`"
          />
        </el-tabs>

        <!-- 当前选中组件的实时预览区 -->
        <div class="flow-preview-box">
          <div class="flow-preview-head">
            <div class="flow-preview-title">
              <span class="demo-label">在线预览</span>
              <el-tag v-if="activeDocTab !== 'start'" type="warning" effect="light">演示专用数据</el-tag>
            </div>
            <el-radio-group v-if="activeDocTab === 'timeline'" v-model="demoTimelineMode">
              <el-radio-button value="both">双标签页</el-radio-button>
              <el-radio-button value="timeline">仅时间线</el-radio-button>
              <el-radio-button value="graph">仅流程图</el-radio-button>
            </el-radio-group>
          </div>

          <!-- 1. 发起审批按钮预览 -->
          <div v-if="activeDocTab === 'start'" class="demo-body flow-preview-inner">
            <div class="demo-inline">
              <span class="demo-label">模拟请假天数：</span>
              <el-input-number v-model="demoLeaveDays" :min="1" :max="30" style="width: 120px" />
              <SlimFlowStartButton
                flow-code="demo_leave_apply"
                biz-type="SUMMARY"
                :title="`组件帮助演示请假（${demoLeaveDays}天）`"
                :biz-summary="{ 请假天数: `${demoLeaveDays} 天`, 来源: '组件帮助沙盒' }"
                :variables="{ days: demoLeaveDays, leaveType: '年假' }"
                button-text="一键发起测试审批"
                @started="() => router.push('/flow/manage/instance')"
              />
              <span class="raw-hint">对接内置「员工请假审批」流，点击后可体验节点预演与发起。</span>
            </div>
          </div>

          <!-- 2. 审批详情抽屉预览（演示专用数据） -->
          <div v-else-if="activeDocTab === 'drawer'" class="flow-preview-inner">
            <div class="demo-inline">
              <el-button type="primary" @click="demoDrawerVisible = true">打开审批详情抽屉</el-button>
              <span class="raw-hint">
                演示单据：{{ DEMO_FLOW_DETAIL.title }}（{{
                  DEMO_FLOW_DETAIL.instanceNo
                }}），抽屉内操作仅做前端提示，不写入数据库。
              </span>
            </div>
          </div>

          <!-- 3. 审批操作面板预览（演示专用数据） -->
          <div v-else-if="activeDocTab === 'panel'" class="flow-preview-inner">
            <SlimFlowPanel
              :instance-id="DEMO_FLOW_INSTANCE_ID"
              :initial-detail="DEMO_FLOW_DETAIL"
              demo-mode
            />
          </div>

          <!-- 4. 审批轨迹与进度图预览（演示专用数据） -->
          <div v-else-if="activeDocTab === 'timeline'" class="flow-preview-inner">
            <SlimFlowTimeline
              :instance-id="DEMO_FLOW_INSTANCE_ID"
              :initial-track="DEMO_FLOW_TRACK"
              :mode="demoTimelineMode"
              graph-height="360px"
            />
          </div>
        </div>

        <div class="flow-code-wrap">
          <div class="flow-code-bar">
            <span class="demo-label">最小接入代码</span>
            <el-button link type="primary" @click="copyHelpCode(currentDoc.code)">复制代码</el-button>
          </div>
          <pre class="code-block"><code>{{ currentDoc.code }}</code></pre>
        </div>

        <el-table :data="currentDoc.apis" stripe style="width: 100%; margin-top: 14px">
          <el-table-column prop="kind" label="类别" width="84" align="center">
            <template #default="{ row }">
              <el-tag :type="kindTagType(row.kind)" effect="light">{{ row.kind }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="名称" width="195">
            <template #default="{ row }">
              <code class="inline-code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="type" label="类型 / 参数" width="250">
            <template #default="{ row }">
              <span class="slim-mono">{{ row.type }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="def" label="默认值" width="100" />
          <el-table-column prop="desc" label="说明" min-width="260" />
        </el-table>
      </div>
    </div>

    <FlowInstanceDrawer
      v-model="demoDrawerVisible"
      :instance-id="DEMO_FLOW_INSTANCE_ID"
      :initial-detail="DEMO_FLOW_DETAIL"
      :initial-track="DEMO_FLOW_TRACK"
      demo-mode
    />
  </div>
</template>

<style scoped lang="scss" src="./helpDocs.scss" />
<style scoped lang="scss">
.flow-overview-grid {
  padding: 16px 20px 20px;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.flow-overview-card {
  text-align: left;
  padding: 14px 16px;
  border-radius: var(--slim-radius);
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-subtle);
  cursor: pointer;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 8px;
  transition:
    border-color 0.16s ease,
    background-color 0.16s ease;

  &:hover {
    border-color: color-mix(in srgb, var(--slim-primary) 45%, var(--slim-border));
  }

  &.active {
    border-color: var(--slim-primary);
    background: color-mix(in srgb, var(--slim-primary) 6%, var(--slim-bg-surface));
  }
}

.flow-overview-top {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.flow-overview-name {
  font-size: 14px;
  font-weight: 700;
  color: var(--slim-text-primary);
}

.flow-overview-desc {
  margin: 0;
  font-size: 13px;
  line-height: 1.55;
  color: var(--slim-text-secondary);
}

.flow-api-tabs {
  margin-bottom: 12px;
}

.flow-preview-box {
  margin-bottom: 14px;
  border-radius: var(--slim-radius);
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-surface);
  overflow: hidden;
}

.flow-preview-head {
  padding: 10px 14px;
  background: var(--slim-bg-subtle);
  border-bottom: 1px solid var(--slim-border);
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}

.flow-preview-title {
  display: flex;
  align-items: center;
  gap: 8px;
}

.flow-preview-inner {
  padding: 16px;
}

.flow-code-wrap {
  border-radius: var(--slim-radius);
  overflow: hidden;
  border: 1px solid var(--slim-border);
}

.flow-code-bar {
  padding: 8px 14px;
  background: var(--slim-bg-subtle);
  border-bottom: 1px solid var(--slim-border);
  display: flex;
  align-items: center;
  justify-content: space-between;
}

@media (max-width: 1200px) {
  .flow-overview-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 680px) {
  .flow-overview-grid {
    grid-template-columns: 1fr;
  }
}
</style>
