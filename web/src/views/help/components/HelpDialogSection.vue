<script setup lang="ts">
import { ref } from 'vue'
import SlimDialogPicker, { type DialogConfirmPayload } from '@/components/common/SlimDialogPicker.vue'
import { copyHelpCode } from './helpUtils'

const demoPickerUser = ref('')
const demoPickerUsers = ref<string[]>([])
const demoPickerOrg = ref('')
const demoPickerLastPayload = ref<DialogConfirmPayload | null>(null)

const CODE_DIALOG_BASIC = `<script setup lang="ts">
import { ref } from 'vue'
import SlimDialogPicker, { type DialogConfirmPayload } from '@/components/common/SlimDialogPicker.vue'

const ownerId = ref('')
const memberIds = ref<string[]>([])
const orgId = ref('')

function onUserConfirm(payload: DialogConfirmPayload) {
  // payload.rows 包含在「选择弹窗」中配置的完整字段，可直接带出手机号、工号等
  console.log('已选值：', payload.values, '已选行：', payload.rows)
}
${'</'}script>

<template>
  <!-- 1. 单选人员弹窗（编辑态自动按主键反查姓名回显） -->
  <SlimDialogPicker v-model="ownerId" code="picker:user" placeholder="选择负责人" @confirm="onUserConfirm" />

  <!-- 2. 多选人员弹窗（支持跨页勾选与已选标签托盘） -->
  <SlimDialogPicker v-model="memberIds" code="picker:user-multi" placeholder="选择项目成员" />

  <!-- 3. 组织机构选择弹窗 -->
  <SlimDialogPicker v-model="orgId" code="picker:org" placeholder="选择归属机构" />
</template>`

const DIALOG_PROPS = [
  {
    name: 'modelValue / v-model',
    type: 'string | string[]',
    def: "''",
    desc: '绑定的键值（单选为字符串，多选为字符串数组），回显时自动反查显示名称'
  },
  {
    name: 'code',
    type: 'string（必填）',
    def: '-',
    desc: '「常用组件 → 选择弹窗」中配置的弹窗标识，如 picker:user'
  },
  { name: 'multiple', type: 'boolean', def: '跟随模型配置', desc: '可选覆盖单选/多选模式' },
  { name: 'placeholder', type: 'string', def: "'点击选择...'", desc: '输入框占位文字' },
  { name: 'clearable', type: 'boolean', def: 'true', desc: '是否允许一键清空' },
  { name: 'disabled', type: 'boolean', def: 'false', desc: '是否禁用选择' },
  {
    name: 'extraParams',
    type: 'Record<string, unknown>',
    def: '{}',
    desc: '透传给 SQL 数据源脚本的附加查询参数'
  },
  {
    name: 'triggerMode',
    type: "'input' | 'button'",
    def: "'input'",
    desc: '触发形态：表单选择框或纯按钮触发'
  },
  { name: 'buttonText', type: 'string', def: "'选择数据'", desc: 'triggerMode 为 button 时的按钮文案' }
]

const DIALOG_EVENTS_METHODS = [
  {
    kind: '事件',
    name: '@update:modelValue',
    params: 'value: string | string[]',
    desc: '确认选择或清空后同步 v-model 绑定值'
  },
  {
    kind: '事件',
    name: '@confirm',
    params: '{ values: string[], labels: string[], rows: Record<string, unknown>[] }',
    desc: '点击弹窗「确定」后触发，rows 为所选完整记录，可直接回填关联字段（如手机号、机构名）'
  },
  { kind: '事件', name: '@clear', params: '-', desc: '点击清空图标或移除全部已选项时触发' },
  { kind: '方法', name: 'open()', params: '-', desc: '通过 ref 手动打开选择弹窗' }
]
</script>

<template>
  <div class="doc-stack">
    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>1. 在线交互演示</h3>
      </div>
      <div class="demo-body">
        <div class="demo-grid">
          <div class="demo-box">
            <div class="demo-box-title">人员选择器（单选 · picker:user）</div>
            <SlimDialogPicker
              v-model="demoPickerUser"
              code="picker:user"
              placeholder="点击选择负责人"
              @confirm="(p) => (demoPickerLastPayload = p)"
            />
            <div class="raw-hint" style="margin-top: 8px">
              绑定值：
              <code class="inline-code">{{ demoPickerUser || '未选择' }}</code>
            </div>
          </div>

          <div class="demo-box">
            <div class="demo-box-title">人员选择器（多选 · picker:user-multi）</div>
            <SlimDialogPicker
              v-model="demoPickerUsers"
              code="picker:user-multi"
              placeholder="点击批量选择参与人"
              @confirm="(p) => (demoPickerLastPayload = p)"
            />
            <div class="raw-hint" style="margin-top: 8px">
              已选数量：
              <code class="inline-code">{{ demoPickerUsers.length }} 项</code>
            </div>
          </div>

          <div class="demo-box">
            <div class="demo-box-title">组织机构选择器（单选 · picker:org）</div>
            <SlimDialogPicker
              v-model="demoPickerOrg"
              code="picker:org"
              placeholder="点击选择归属机构"
              @confirm="(p) => (demoPickerLastPayload = p)"
            />
            <div class="raw-hint" style="margin-top: 8px">
              绑定值：
              <code class="inline-code">{{ demoPickerOrg || '未选择' }}</code>
            </div>
          </div>
        </div>

        <div v-if="demoPickerLastPayload" class="action-log-bar" style="margin-bottom: 0">
          最近一次 @confirm 回调：values = {{ JSON.stringify(demoPickerLastPayload.values) }}，labels =
          {{ JSON.stringify(demoPickerLastPayload.labels) }}（返回
          {{ demoPickerLastPayload.rows.length }} 行完整记录）
        </div>
      </div>
    </div>

    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>2. 代码接入示例</h3>
        <el-button link type="primary" style="margin-left: auto" @click="copyHelpCode(CODE_DIALOG_BASIC)">
          复制代码
        </el-button>
      </div>
      <pre class="code-block"><code>{{ CODE_DIALOG_BASIC }}</code></pre>
    </div>

    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>3. Props / 事件回调与实例方法</h3>
      </div>
      <div class="doc-tables">
        <div class="sub-h4">Props 属性</div>
        <el-table :data="DIALOG_PROPS" stripe style="width: 100%">
          <el-table-column prop="name" label="参数名" width="190">
            <template #default="{ row }">
              <code class="inline-code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="type" label="类型" width="180" />
          <el-table-column prop="def" label="默认值" width="120" />
          <el-table-column prop="desc" label="说明" min-width="260" />
        </el-table>

        <div class="sub-h4" style="margin-top: 18px">事件回调 / 实例方法</div>
        <el-table :data="DIALOG_EVENTS_METHODS" stripe style="width: 100%">
          <el-table-column prop="kind" label="类别" width="85" align="center">
            <template #default="{ row }">
              <el-tag :type="row.kind === '事件' ? 'primary' : 'warning'" effect="light">
                {{ row.kind }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="名称" width="190">
            <template #default="{ row }">
              <code class="inline-code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="params" label="参数 / 返回值" width="260">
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
