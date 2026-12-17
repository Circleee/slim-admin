<script setup lang="ts">
import { defineAsyncComponent, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { createDefaultFlowTree, type FlowTreeNode } from '@/api/flow'
import { copyHelpCode } from './helpUtils'

const SlimFlowDesigner = defineAsyncComponent(
  () => import('@/components/engines/SlimFlow/SlimFlowDesigner.vue')
)
const SlimFlowStartButton = defineAsyncComponent(
  () => import('@/components/engines/SlimFlow/SlimFlowStartButton.vue')
)

const router = useRouter()

const demoFlowTree = ref<FlowTreeNode>(createDefaultFlowTree())
const demoLeaveDays = ref(4)
const demoFlowVars = [
  { key: 'days', label: '请假天数', type: 'number' as const },
  { key: 'leaveType', label: '请假类型', type: 'text' as const }
]

const CODE_FLOW_DEMO = `<template>
  <!-- 1. 任意页面嵌入卡片式流程设计器（传 readonly + highlight-map 可变身运行态进度高亮图） -->
  <SlimFlowDesigner v-model="flowTree" :variables="varSchema" @save="onSave" @publish="onPublish" />

  <!-- 2. 任意业务单据页：一键发起审批（自动预演下一审批节点与候选人） -->
  <SlimFlowStartButton
    flow-code="demo_leave_apply"
    biz-type="CUSTOM_PAGE"
    :biz-key="order.id"
    :biz-summary="{ 天数: order.days + ' 天', 事由: order.reason }"
    :variables="{ days: order.days }"
    @started="onStarted"
  />

  <!-- 3. 业务单据详情页：审批操作栏 + 轨迹时间线/流程图高亮 -->
  <SlimFlowPanel :instance-id="order.flowInstanceId" @success="reload" />
  <SlimFlowTimeline :instance-id="order.flowInstanceId" mode="both" />
</template>`

const FLOW_DESIGNER_PROPS = [
  {
    name: 'modelValue / v-model',
    type: 'FlowTreeNode | null',
    def: '-',
    desc: '流程编排模型（支持自动兼容图结构与树结构）'
  },
  {
    name: 'variables',
    type: 'FlowVarSchema[]',
    def: '[]',
    desc: '分支判断变量声明列表，供条件分支连线抽屉下拉选择'
  },
  {
    name: 'readonly',
    type: 'boolean',
    def: 'false',
    desc: '只读预览模式（用于审批进度图展示，隐藏编辑工具栏与节点拖拽）'
  },
  {
    name: 'highlightMap',
    type: 'Record<string, NodeHighlight>',
    def: '{}',
    desc: '运行时节点高亮状态映射（PASSED / CURRENT / REJECTED / PENDING）'
  },
  {
    name: 'returnArcs',
    type: 'Array<{ id, source, target, label? }>',
    def: '[]',
    desc: '运行时退回轨迹虚线弧（只读进度图自动绘制红色虚线退回箭头）'
  },
  { name: 'height', type: 'string', def: "'100%'", desc: '画布容器高度，如 480px 或 100%' },
  {
    name: 'showToolbar',
    type: 'boolean',
    def: 'true',
    desc: '是否显示顶部工具栏（添加节点、一键排版、缩放重置）'
  },
  {
    name: 'showActions',
    type: 'boolean',
    def: 'true',
    desc: '是否在工具栏右侧显示「保存 / 发布版本」按钮（独立工作室可关闭并由顶部栏接管）'
  },
  { name: 'saving / publishing', type: 'boolean', def: 'false', desc: '保存 / 发布按钮加载态' }
]

const FLOW_DESIGNER_EVENTS_METHODS = [
  {
    kind: '事件',
    name: '@update:modelValue',
    params: 'tree: FlowTreeNode',
    desc: '节点拖拽、增删、连线或属性修改时同步最新流程结构'
  },
  { kind: '事件', name: '@save', params: 'tree: FlowTreeNode', desc: '点击工具栏「保存」按钮时触发' },
  {
    kind: '事件',
    name: '@publish',
    params: 'tree: FlowTreeNode',
    desc: '点击工具栏「发布版本」且合法性校验通过后触发'
  },
  {
    kind: '事件',
    name: '@validate-error',
    params: 'errors: FlowValidationError[]',
    desc: '流程合法性校验不通过时触发，返回具体错误节点与原因列表'
  },
  {
    kind: '方法',
    name: 'validate(showSuccess?)',
    params: '=> Promise<FlowValidationError[]>',
    desc: '通过 ref 主动触发流程完整性校验（返回空数组表示通过）'
  },
  { kind: '方法', name: 'resetZoom()', params: '-', desc: '重置画布缩放比例并居中适应视口' }
]

const FLOW_START_PROPS = [
  { name: 'flowCode', type: 'string（必填）', def: '-', desc: '已发布流程模型的编码（如 demo_leave_apply）' },
  {
    name: 'bizType',
    type: "'SUMMARY' | 'CUSTOM_PAGE' | 'DYNAMIC_FORM'",
    def: "'SUMMARY'",
    desc: '业务单据承载类型：摘要卡片 / 自定义业务页 / 动态表单'
  },
  { name: 'bizKey', type: 'string', def: "''", desc: '关联业务表主键 ID（回写业务单据状态时使用）' },
  { name: 'bizRef', type: 'string', def: "''", desc: '自定义页面路由路径或动态表单编码' },
  { name: 'title', type: 'string', def: "''", desc: '审批实例标题（留空将自动按流程名 + 发起人生成）' },
  {
    name: 'bizSummary',
    type: 'Record<string, unknown>',
    def: '{}',
    desc: '审批抽屉顶部展示的业务摘要键值对，如 { 请假天数: "5 天" }'
  },
  { name: 'attachments', type: 'string[]', def: '[]', desc: '随审批单一同提交的附件 URL 列表' },
  {
    name: 'variables',
    type: 'Record<string, unknown>',
    def: '{}',
    desc: '传入流程引擎的分支路由变量，如 { days: 5, amount: 12000 }'
  },
  { name: 'buttonText', type: 'string', def: "'提交审批'", desc: '触发按钮文案' },
  {
    name: 'buttonType',
    type: "'primary' | 'success' | 'warning' | 'danger' | 'info' | 'default'",
    def: "'primary'",
    desc: 'Element Plus 按钮主题色'
  },
  { name: 'disabled', type: 'boolean', def: 'false', desc: '是否禁用发起按钮' }
]

const FLOW_START_EVENTS = [
  {
    kind: '事件',
    name: '@started',
    params: 'result: FlowStartResult',
    desc: '发起审批成功后触发，返回 { instanceId, instanceNo, title, bizStatus, currentNodeNames }，常用于回写业务单据或跳转「我发起的」'
  }
]

const FLOW_PANEL_PROPS = [
  {
    name: 'instanceId',
    type: 'string | null（必填）',
    def: '-',
    desc: '审批实例 ID；自动查询当前登录人是否有待办/撤回/撤销权限并渲染操作区'
  }
]

const FLOW_PANEL_EVENTS_METHODS = [
  {
    kind: '事件',
    name: '@loaded',
    params: 'detail: InstanceDetailView',
    desc: '实例详情加载完成时触发，宿主可读取 detail.myActiveTask、detail.fieldPerms（字段读写权限）和 detail.bizStatus'
  },
  {
    kind: '事件',
    name: '@success',
    params: 'detail: InstanceDetailView',
    desc: '执行同意 / 退回 / 拒绝 / 转办 / 加签 / 撤回 / 撤销任一动作成功后触发，常用于刷新业务页面或审批轨迹'
  },
  { kind: '方法', name: 'reload()', params: '-', desc: '通过 ref 手动重新拉取当前实例待办与可执行操作' }
]

const FLOW_TIMELINE_PROPS = [
  { name: 'instanceId', type: 'string | null（必填）', def: '-', desc: '审批实例 ID' },
  {
    name: 'mode',
    type: "'timeline' | 'graph' | 'both'",
    def: "'both'",
    desc: '展示形态：仅时间线、仅只读流程图进度，或双标签页切换'
  },
  { name: 'graphHeight', type: 'string', def: "'420px'", desc: '只读流程图进度画布的高度' }
]

const FLOW_TIMELINE_METHODS = [
  {
    kind: '方法',
    name: 'reload()',
    params: '-',
    desc: '通过 ref 重新加载审批轨迹与流程图高亮状态（通常在 SlimFlowPanel 的 @success 回调中调用）'
  }
]

const FLOW_DRAWER_PROPS_EVENTS = [
  {
    kind: '属性',
    name: 'modelValue / v-model',
    params: 'boolean',
    desc: '控制审批详情组合抽屉显隐（内部聚合了业务摘要、附件预览、SlimFlowPanel 与 SlimFlowTimeline）'
  },
  { kind: '属性', name: 'instanceId', params: 'string | null', desc: '要查看/处理的审批实例 ID' },
  { kind: '事件', name: '@update:modelValue', params: 'visible: boolean', desc: '抽屉关闭时同步显隐状态' },
  {
    kind: '事件',
    name: '@changed',
    params: '-',
    desc: '抽屉内完成任意审批动作（同意/退回/转办/加签/拒绝/撤回/撤销）后触发，通知外层列表刷新'
  }
]
</script>

<template>
  <div class="doc-stack">
    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>1. SlimFlowStartButton 在线发起体验（对接内置「员工请假审批」流）</h3>
        <div style="margin-left: auto; display: flex; align-items: center; gap: 10px">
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
          <el-button @click="router.push('/flow/manage/def')">打开流程模型管理</el-button>
        </div>
      </div>
    </div>

    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>2. SlimFlowDesigner 自由拖拽连线流程设计器实时沙盒</h3>
      </div>
      <div class="demo-body">
        <SlimFlowDesigner
          v-model="demoFlowTree"
          :variables="demoFlowVars"
          height="480px"
          @save="() => ElMessage.success('沙盒流程结构已更新')"
          @publish="() => ElMessage.success('沙盒校验通过')"
        />
      </div>
    </div>

    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>3. 前端四大组件调用示例</h3>
        <el-button link type="primary" style="margin-left: auto" @click="copyHelpCode(CODE_FLOW_DEMO)">
          复制代码
        </el-button>
      </div>
      <pre class="code-block"><code>{{ CODE_FLOW_DEMO }}</code></pre>
    </div>

    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>4. 审批流组件 API 参考（Props / Events / 实例方法）</h3>
      </div>
      <div class="doc-tables">
        <div class="sub-h4">① SlimFlowDesigner（自由拖拽连线流程设计器 / 只读进度图）— Props</div>
        <el-table :data="FLOW_DESIGNER_PROPS" stripe style="width: 100%">
          <el-table-column prop="name" label="参数名" width="190">
            <template #default="{ row }">
              <code class="inline-code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="type" label="类型" width="230" />
          <el-table-column prop="def" label="默认值" width="100" />
          <el-table-column prop="desc" label="说明" min-width="260" />
        </el-table>

        <div class="sub-h4" style="margin-top: 14px">SlimFlowDesigner 事件回调 / 实例方法</div>
        <el-table :data="FLOW_DESIGNER_EVENTS_METHODS" stripe style="width: 100%">
          <el-table-column prop="kind" label="类别" width="85" align="center">
            <template #default="{ row }">
              <el-tag :type="row.kind === '事件' ? 'primary' : 'warning'" effect="light">
                {{ row.kind }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="名称" width="200">
            <template #default="{ row }">
              <code class="inline-code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="params" label="参数 / 返回值" width="250">
            <template #default="{ row }">
              <span class="slim-mono">{{ row.params }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="desc" label="说明" min-width="240" />
        </el-table>

        <div class="sub-h4" style="margin-top: 22px">② SlimFlowStartButton（一键发起审批按钮）— Props</div>
        <el-table :data="FLOW_START_PROPS" stripe style="width: 100%">
          <el-table-column prop="name" label="参数名" width="190">
            <template #default="{ row }">
              <code class="inline-code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="type" label="类型" width="230" />
          <el-table-column prop="def" label="默认值" width="100" />
          <el-table-column prop="desc" label="说明" min-width="260" />
        </el-table>

        <div class="sub-h4" style="margin-top: 14px">SlimFlowStartButton 事件回调</div>
        <el-table :data="FLOW_START_EVENTS" stripe style="width: 100%">
          <el-table-column prop="kind" label="类别" width="85" align="center">
            <template #default="{ row }">
              <el-tag type="primary" effect="light">{{ row.kind }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="事件名" width="200">
            <template #default="{ row }">
              <code class="inline-code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="params" label="回调参数" width="250">
            <template #default="{ row }">
              <span class="slim-mono">{{ row.params }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="desc" label="说明" min-width="240" />
        </el-table>

        <div class="sub-h4" style="margin-top: 22px">
          ③ SlimFlowPanel（审批操作面板：同意 / 退回 / 拒绝 / 转办 / 加签 / 撤回 / 撤销）— Props
        </div>
        <el-table :data="FLOW_PANEL_PROPS" stripe style="width: 100%">
          <el-table-column prop="name" label="参数名" width="190">
            <template #default="{ row }">
              <code class="inline-code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="type" label="类型" width="230" />
          <el-table-column prop="def" label="默认值" width="100" />
          <el-table-column prop="desc" label="说明" min-width="260" />
        </el-table>

        <div class="sub-h4" style="margin-top: 14px">SlimFlowPanel 事件回调 / 实例方法</div>
        <el-table :data="FLOW_PANEL_EVENTS_METHODS" stripe style="width: 100%">
          <el-table-column prop="kind" label="类别" width="85" align="center">
            <template #default="{ row }">
              <el-tag :type="row.kind === '事件' ? 'primary' : 'warning'" effect="light">
                {{ row.kind }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="名称" width="200">
            <template #default="{ row }">
              <code class="inline-code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="params" label="参数 / 返回值" width="250">
            <template #default="{ row }">
              <span class="slim-mono">{{ row.params }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="desc" label="说明" min-width="240" />
        </el-table>

        <div class="sub-h4" style="margin-top: 22px">
          ④ SlimFlowTimeline（审批时间线 + 流程图高亮进度）— Props
        </div>
        <el-table :data="FLOW_TIMELINE_PROPS" stripe style="width: 100%">
          <el-table-column prop="name" label="参数名" width="190">
            <template #default="{ row }">
              <code class="inline-code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="type" label="类型" width="230" />
          <el-table-column prop="def" label="默认值" width="100" />
          <el-table-column prop="desc" label="说明" min-width="260" />
        </el-table>

        <div class="sub-h4" style="margin-top: 14px">SlimFlowTimeline 实例方法</div>
        <el-table :data="FLOW_TIMELINE_METHODS" stripe style="width: 100%">
          <el-table-column prop="kind" label="类别" width="85" align="center">
            <template #default="{ row }">
              <el-tag type="warning" effect="light">{{ row.kind }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="方法名" width="200">
            <template #default="{ row }">
              <code class="inline-code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="params" label="参数 / 返回值" width="250">
            <template #default="{ row }">
              <span class="slim-mono">{{ row.params }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="desc" label="说明" min-width="240" />
        </el-table>

        <div class="sub-h4" style="margin-top: 22px">
          ⑤ FlowInstanceDrawer（开箱即用审批详情组合抽屉）— Props &amp; Events
        </div>
        <el-table :data="FLOW_DRAWER_PROPS_EVENTS" stripe style="width: 100%">
          <el-table-column prop="kind" label="类别" width="85" align="center">
            <template #default="{ row }">
              <el-tag :type="row.kind === '事件' ? 'primary' : 'info'" effect="light">{{ row.kind }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="名称" width="200">
            <template #default="{ row }">
              <code class="inline-code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="params" label="类型 / 回调参数" width="250">
            <template #default="{ row }">
              <span class="slim-mono">{{ row.params }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="desc" label="说明" min-width="240" />
        </el-table>
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss" src="./helpDocs.scss" />
