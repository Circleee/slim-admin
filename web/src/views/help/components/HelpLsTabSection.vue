<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchLstabPage, type LstabSummary } from '@/api/cmpt'
import SlimLsTab from '@/components/engines/SlimLsTab/SlimLsTab.vue'
import { copyHelpCode } from './helpUtils'

const lstabOptions = ref<LstabSummary[]>([])
const demoListCode = ref('demo:user:list')
const demoActionLog = ref('')
const demoLsTabRef = ref<InstanceType<typeof SlimLsTab> | null>(null)

const CODE_LSTAB_BASIC = `<script setup lang="ts">
import SlimLsTab from '@/components/engines/SlimLsTab/SlimLsTab.vue'
${'</'}script>

<template>
  <!-- 最简接入：只需传入「列表模型」中配置的 listCode -->
  <SlimLsTab code="demo:user:list" />
</template>`

const CODE_LSTAB_ADV = `<script setup lang="ts">
import { ref } from 'vue'
import SlimLsTab from '@/components/engines/SlimLsTab/SlimLsTab.vue'

const tabRef = ref<InstanceType<typeof SlimLsTab> | null>(null)
const currentOrgId = ref('100001')

function onAction(payload: { code: string; row?: Record<string, unknown>; selection: Record<string, unknown>[] }) {
  if (payload.code === 'view') {
    console.log('查看行数据：', payload.row)
  }
}

function refreshAfterSave() {
  tabRef.value?.reload(true) // 传入 true 回到第 1 页并刷新
}
${'</'}script>

<template>
  <SlimLsTab
    ref="tabRef"
    code="demo:user:list"
    :extra-params="{ orgId: currentOrgId }"
    @action="onAction"
  >
    <!-- 自定义某列渲染（插槽名：col:字段名） -->
    <template #col:username="{ row }">
      <strong>{{ row.username }}</strong>
    </template>

    <!-- 扩展顶部工具栏按钮 -->
    <template #toolbar-extra="{ selection }">
      <el-button type="primary" @click="refreshAfterSave">
        已选 {{ selection.length }} 条
      </el-button>
    </template>
  </SlimLsTab>
</template>`

const LSTAB_PROPS = [
  { name: 'code', type: 'string（必填）', def: '-', desc: '列表模型唯一标识（listCode），如 demo:user:list' },
  {
    name: 'extraParams',
    type: 'Record<string, unknown>',
    def: 'undefined',
    desc: '透传给 SQL 脚本中 #{params.xxx} 的业务参数，变化时自动重新查询'
  },
  { name: 'title', type: 'string', def: '模型名称', desc: '覆盖列表卡片标题' },
  { name: 'autoLoad', type: 'boolean', def: 'true', desc: '配置加载完成后是否自动请求首屏数据' }
]

const LSTAB_SLOTS_EVENTS = [
  {
    kind: '事件',
    name: '@action',
    params: '{ code, action, row?, selection }',
    desc: '点击 EMIT 类型按钮或 LINK 超链接列时触发'
  },
  { kind: '事件', name: '@row-click', params: 'row', desc: '点击表格数据行时触发' },
  { kind: '事件', name: '@selection-change', params: 'rows[]', desc: '多选勾选项变化时触发' },
  { kind: '事件', name: '@loaded', params: '{ rows, total }', desc: '每次列表数据加载完成后触发' },
  {
    kind: '插槽',
    name: '#col:<字段名>',
    params: '{ row, value, label, column }',
    desc: '接管指定列的自定义渲染'
  },
  {
    kind: '插槽',
    name: '#query:<字段名>',
    params: '{ model, field, search }',
    desc: '接管指定查询条件的自定义控件'
  },
  { kind: '插槽', name: '#toolbar-extra', params: '{ selection }', desc: '在顶部工具栏追加自定义按钮' },
  { kind: '插槽', name: '#row-extra', params: '{ row }', desc: '在行内操作列追加自定义按钮' },
  {
    kind: '方法',
    name: 'reload(resetPage?)',
    params: 'boolean',
    desc: '通过 ref 手动刷新数据（传 true 回到第 1 页）'
  },
  { kind: '方法', name: 'reset()', params: '-', desc: '重置所有查询条件、快捷筛选与排序并重新加载' },
  { kind: '方法', name: 'getSelection()', params: '=> rows[]', desc: '获取当前勾选行数组' },
  { kind: '方法', name: 'exportData()', params: '-', desc: '按当前查询条件导出 Excel 文件（.xlsx）' }
]

async function loadDemoModels() {
  try {
    const res = await fetchLstabPage({ pageNum: 1, pageSize: 50 })
    lstabOptions.value = res.records || []
    if (lstabOptions.value.length && !lstabOptions.value.some((m) => m.listCode === demoListCode.value)) {
      demoListCode.value = lstabOptions.value[0].listCode
    }
  } catch {
    // 非管理员若无列表模型管理权限，直接使用内置示例编码
  }
}

function handleDemoAction(payload: {
  code: string
  row?: Record<string, unknown>
  selection: Record<string, unknown>[]
}) {
  demoActionLog.value = `触发 @action：code="${payload.code}"，当前勾选 ${payload.selection.length} 条${
    payload.row ? `，行数据主键=${payload.row.id ?? '-'}` : ''
  }`
  ElMessage.success(demoActionLog.value)
}

onMounted(loadDemoModels)
</script>

<template>
  <div class="doc-stack">
    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>1. 三步零代码生成业务列表</h3>
      </div>
      <div class="step-cards">
        <div class="step-card">
          <div class="step-num">第一步</div>
          <div class="step-title">登记数据资源</div>
          <div class="step-desc">
            在「资源管理」中引用数据库物理表，或编写自定义 SELECT 查询 SQL 脚本并一键解析输出列。
          </div>
        </div>
        <div class="step-card">
          <div class="step-num">第二步</div>
          <div class="step-title">配置列表模型</div>
          <div class="step-desc">
            在「常用组件 → 列表模型」绑定资源，勾选展示列、字典翻译、查询条件、快捷筛选与操作按钮。
          </div>
        </div>
        <div class="step-card">
          <div class="step-num">第三步</div>
          <div class="step-title">页面复用或直接挂菜单</div>
          <div class="step-desc">
            在 Vue 页面引入 &lt;SlimLsTab code="列表标识" /&gt;，或在菜单管理直接关联列表模型（路由
            /table?key=列表标识）零代码上线。
          </div>
        </div>
      </div>
    </div>

    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>2. SlimLsTab 在线实时演示</h3>
        <div class="demo-switcher">
          <span>选择列表模型：</span>
          <el-select v-model="demoListCode" style="width: 260px">
            <el-option
              v-for="m in lstabOptions"
              :key="m.listCode"
              :label="`${m.listName} (${m.listCode})`"
              :value="m.listCode"
            />
            <el-option
              v-if="!lstabOptions.length"
              label="用户台账列表 (demo:user:list)"
              value="demo:user:list"
            />
            <el-option
              v-if="!lstabOptions.length"
              label="机构人员联合台账 (demo:org-user:sql)"
              value="demo:org-user:sql"
            />
          </el-select>
        </div>
      </div>
      <div class="live-lstab-wrap">
        <div v-if="demoActionLog" class="action-log-bar">{{ demoActionLog }}</div>
        <SlimLsTab
          ref="demoLsTabRef"
          :code="demoListCode"
          :fill-height="false"
          table-height="420px"
          @action="handleDemoAction"
        />
      </div>
    </div>

    <div class="code-two-col">
      <div class="slim-card doc-card">
        <div class="doc-head">
          <span class="title-bar" />
          <h3>3. 基础接入（3 行代码渲染完整列表）</h3>
          <el-button link type="primary" style="margin-left: auto" @click="copyHelpCode(CODE_LSTAB_BASIC)">
            复制代码
          </el-button>
        </div>
        <pre class="code-block"><code>{{ CODE_LSTAB_BASIC }}</code></pre>
      </div>

      <div class="slim-card doc-card">
        <div class="doc-head">
          <span class="title-bar" />
          <h3>4. 进阶接入（自定义插槽 / 透传参数 / 事件回调）</h3>
          <el-button link type="primary" style="margin-left: auto" @click="copyHelpCode(CODE_LSTAB_ADV)">
            复制代码
          </el-button>
        </div>
        <pre class="code-block"><code>{{ CODE_LSTAB_ADV }}</code></pre>
      </div>
    </div>

    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>5. SlimLsTab API 参考（Props / Events / Slots / 方法）</h3>
      </div>
      <div class="doc-tables">
        <div class="sub-h4">Props 属性</div>
        <el-table :data="LSTAB_PROPS" stripe style="width: 100%">
          <el-table-column prop="name" label="属性名" width="190">
            <template #default="{ row }">
              <code class="inline-code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="type" label="类型" width="210" />
          <el-table-column prop="def" label="默认值" width="110" />
          <el-table-column prop="desc" label="说明" min-width="260" />
        </el-table>

        <div class="sub-h4" style="margin-top: 18px">事件 / 插槽 / 实例方法</div>
        <el-table :data="LSTAB_SLOTS_EVENTS" stripe style="width: 100%">
          <el-table-column prop="kind" label="类别" width="85" align="center">
            <template #default="{ row }">
              <el-tag
                :type="row.kind === '事件' ? 'primary' : row.kind === '插槽' ? 'success' : 'warning'"
                effect="light"
              >
                {{ row.kind }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="名称" width="180">
            <template #default="{ row }">
              <code class="inline-code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="params" label="参数 / 作用域" width="240">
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
