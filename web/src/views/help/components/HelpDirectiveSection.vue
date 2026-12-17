<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()

const isSuperAdmin = computed(() => userStore.permissions.includes('*'))

// 1. v-copy 试测状态
const customCopyText = ref('/table?key=user_list')
const SAMPLE_SQL = 'SELECT id, username, real_name FROM slim_admin.sys_user WHERE deleted = 0;'

// 2. v-debounce 试测状态
const debounceRawClicks = ref(0)
const debounceExecCount = ref(0)
const immediateRawClicks = ref(0)
const immediateExecCount = ref(0)
const searchKeyword = ref('')
const searchInputCount = ref(0)
const searchExecCount = ref(0)
const lastSearchedKeyword = ref('')

function onDebounceSubmit() {
  debounceExecCount.value += 1
  ElMessage.success(`防抖提交生效（第 ${debounceExecCount.value} 次）`)
}

function onImmediateSubmit() {
  immediateExecCount.value += 1
  ElMessage.success(`立即防抖生效（第 ${immediateExecCount.value} 次）`)
}

function onDebounceSearch() {
  searchExecCount.value += 1
  lastSearchedKeyword.value = searchKeyword.value.trim()
}

function resetDebounceDemo() {
  debounceRawClicks.value = 0
  debounceExecCount.value = 0
  immediateRawClicks.value = 0
  immediateExecCount.value = 0
  searchKeyword.value = ''
  searchInputCount.value = 0
  searchExecCount.value = 0
  lastSearchedKeyword.value = ''
}

// 3. v-throttle 试测状态
const throttleRawClicks = ref(0)
const throttleExecCount = ref(0)
const lastThrottleTime = ref('-')

function onThrottleExport() {
  throttleExecCount.value += 1
  lastThrottleTime.value = new Date().toLocaleTimeString()
  ElMessage.info(`节流导出触发（第 ${throttleExecCount.value} 次）`)
}

function resetThrottleDemo() {
  throttleRawClicks.value = 0
  throttleExecCount.value = 0
  lastThrottleTime.value = '-'
}

const DIRECTIVE_OVERVIEW = [
  {
    name: 'v-copy',
    role: '一键 / 双击复制',
    syntax: `v-copy="text" / v-copy.dblclick="text"`,
    scene: '复制工号、SQL 脚本、流程实例 ID、低代码列表路由 /table?key=xxx 等，HTTP 内网自动降级兼容'
  },
  {
    name: 'v-debounce',
    role: '防抖（合并高频触发）',
    syntax: `v-debounce:500="fn" / v-debounce:input="fn"`,
    scene: '表单提交防连点、输入框搜索防抖，支持 .immediate 立即执行一次后冷却'
  },
  {
    name: 'v-throttle',
    role: '节流（固定间隔放行）',
    syntax: `v-throttle:1500="fn"`,
    scene: 'Excel 导出按钮防连点、手动刷新限频、高频滚动事件节流'
  },
  {
    name: 'v-perm',
    role: '按钮 / 元素级 RBAC 鉴权',
    syntax: `v-perm="'sys:user:add'" / v-perm.all="[...]"`,
    scene: '按角色权限标识控制按钮显隐，无权自动移出 DOM，权限变更时自动恢复'
  }
]

const DIRECTIVE_API_ROWS = [
  {
    directive: 'v-copy',
    usage: `v-copy="value"`,
    detail: '点击复制；支持字符串、数字或 () => string 动态取值函数'
  },
  {
    directive: 'v-copy',
    usage: `v-copy.dblclick="value" / v-copy:dblclick="value"`,
    detail: '双击触发复制（适合表格单元格、标签等单击需选中或跳转的区域）'
  },
  {
    directive: 'v-copy',
    usage: `v-copy="{ text, message, silent }"`,
    detail: '对象写法，自定义成功提示语 message，或设 silent: true / .silent 修饰符关闭提示'
  },
  {
    directive: 'v-debounce',
    usage: `v-debounce="fn" / v-debounce:500="fn"`,
    detail: '默认监听 click、延迟 300ms；冒号后传数字可自定义防抖毫秒数'
  },
  {
    directive: 'v-debounce',
    usage: `v-debounce:500.immediate="fn"`,
    detail: '立即触发模式：首次点击立即执行，冷却窗口内的重复点击全部忽略'
  },
  {
    directive: 'v-debounce',
    usage: `v-debounce="{ fn, event: 'input', delay: 400 }"`,
    detail: '对象写法，同时指定事件名（如 input / keyup）与延迟毫秒数，组件卸载自动清定时器'
  },
  {
    directive: 'v-throttle',
    usage: `v-throttle="fn" / v-throttle:1500="fn"`,
    detail: '默认监听 click、间隔 800ms；首次立即执行，时间窗口内忽略后续触发'
  },
  {
    directive: 'v-throttle',
    usage: `v-throttle="{ fn, event: 'scroll', delay: 300 }"`,
    detail: '对象写法，可指定任意原生 DOM 事件与节流间隔'
  },
  {
    directive: 'v-perm',
    usage: `v-perm="'a:b'" / v-perm="['a', 'b']"`,
    detail: '单权限或数组 OR（任一满足即显示）；超级管理员 (*) 自动全部放行'
  },
  {
    directive: 'v-perm',
    usage: `v-perm.all="['a:edit', 'a:audit']"`,
    detail: 'AND 修饰符：必须同时具备数组内全部权限标识才渲染元素'
  }
]

const CODE_UTILS_DIRECTIVES = `<template>
  <!-- 1. v-copy：点击复制 / 双击复制 / 自定义提示 -->
  <el-button v-copy="row.employeeNo" link type="primary">复制工号</el-button>
  <el-tag v-copy.dblclick="row.sqlText" title="双击复制 SQL">{{ row.code }}</el-tag>
  <el-button
    v-copy="{ text: () => \`/table?key=\${row.code}\`, message: '列表地址已复制' }"
    link
  >
    复制路由
  </el-button>

  <!-- 2. v-debounce：提交防连点 / 立即执行防重 / 搜索框防抖 -->
  <el-button v-debounce:500="handleSubmit" type="primary">防抖提交</el-button>
  <el-button v-debounce:800.immediate="handleSave">立即保存（800ms 冷却）</el-button>
  <el-input
    v-model="keyword"
    v-debounce="{ fn: handleSearch, event: 'input', delay: 400 }"
    placeholder="输入停止 400ms 后自动查询"
  />

  <!-- 3. v-throttle：导出 / 刷新固定间隔节流 -->
  <el-button v-throttle:1500="handleExport">导出 Excel（1.5s 节流）</el-button>
</template>`

const CODE_PERM_DIRECTIVE = `<template>
  <!-- 1. 单权限标识：无权时由指令移出 DOM，有权时自动恢复 -->
  <el-button v-perm="'sys:user:add'" type="primary">新增用户</el-button>

  <!-- 2. 数组 OR：满足任意一个权限即显示 -->
  <el-button v-perm="['sys:user:add', 'sys:user:edit']">保存</el-button>

  <!-- 3. 数组 AND（.all 修饰符）：必须同时具备全部权限才显示 -->
  <el-button v-perm.all="['sys:user:edit', 'sys:user:assignRole']">
    高级授权
  </el-button>
</template>

<!-- 全局注册位置：src/directives/index.ts（应用启动时已统一注册，页面直接使用） -->`
</script>

<template>
  <div class="doc-stack">
    <!-- 1. 总览表 -->
    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>1. 平台内置指令总览</h3>
        <span class="raw-hint">已在 main.ts 全局注册，所有 Vue 页面直接使用，零第三方依赖</span>
      </div>
      <div class="doc-tables">
        <el-table :data="DIRECTIVE_OVERVIEW" stripe style="width: 100%">
          <el-table-column prop="name" label="指令名" width="130">
            <template #default="{ row }">
              <code class="inline-code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="role" label="定位" width="175" />
          <el-table-column prop="syntax" label="常用写法" width="320">
            <template #default="{ row }">
              <code class="inline-code">{{ row.syntax }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="scene" label="高频使用场景" min-width="280" />
        </el-table>
      </div>
    </div>

    <!-- 2. 在线实时试测 -->
    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>2. 指令在线实时试测</h3>
      </div>
      <div class="demo-body">
        <div class="directive-demo-grid">
          <!-- v-copy -->
          <div class="demo-box">
            <div class="demo-box-title">v-copy · 一键 / 双击复制</div>
            <div class="demo-inline" style="margin-bottom: 12px">
              <el-button v-copy="'E2026008'" size="small" type="primary" plain>复制工号 E2026008</el-button>
              <el-button
                v-copy="{ text: '/table?key=user_list', message: '列表路由已复制' }"
                size="small"
                plain
              >
                复制 /table?key=user_list
              </el-button>
              <el-button v-copy="'FL-20261212-001'" size="small" plain>复制流程 ID</el-button>
            </div>
            <div class="demo-inline" style="margin-bottom: 12px">
              <el-tag v-copy.dblclick="SAMPLE_SQL" class="dblclick-tag" effect="light">
                双击我复制 SQL 示例
              </el-tag>
              <span class="raw-hint">（使用 v-copy.dblclick，单击不触发）</span>
            </div>
            <div class="demo-inline">
              <el-input
                v-model="customCopyText"
                size="small"
                placeholder="输入任意文本试测动态复制"
                style="width: 210px"
              />
              <el-button
                v-copy="{ text: customCopyText, message: '输入框内容已复制' }"
                size="small"
                type="primary"
              >
                复制输入内容
              </el-button>
            </div>
          </div>

          <!-- v-debounce -->
          <div class="demo-box">
            <div class="demo-box-head">
              <span class="demo-box-title">v-debounce · 防连点与输入防抖</span>
              <el-button link type="primary" size="small" @click="resetDebounceDemo">重置计数</el-button>
            </div>
            <div class="demo-inline" style="margin-bottom: 10px">
              <el-button
                v-debounce:500="onDebounceSubmit"
                size="small"
                type="primary"
                @click="debounceRawClicks++"
              >
                快速连点（500ms 尾防抖）
              </el-button>
              <span class="stat-pill">
                点击
                <strong>{{ debounceRawClicks }}</strong>
                次 → 生效
                <strong>{{ debounceExecCount }}</strong>
                次
              </span>
            </div>
            <div class="demo-inline" style="margin-bottom: 12px">
              <el-button
                v-debounce:800.immediate="onImmediateSubmit"
                size="small"
                type="success"
                plain
                @click="immediateRawClicks++"
              >
                立即提交（800ms 冷却）
              </el-button>
              <span class="stat-pill">
                点击
                <strong>{{ immediateRawClicks }}</strong>
                次 → 生效
                <strong>{{ immediateExecCount }}</strong>
                次
              </span>
            </div>
            <div class="demo-inline">
              <el-input
                v-model="searchKeyword"
                v-debounce="{ fn: onDebounceSearch, event: 'input', delay: 400 }"
                size="small"
                clearable
                placeholder="连续输入（停顿 400ms 触发查询）"
                style="width: 225px"
                @input="searchInputCount++"
              />
              <span class="raw-hint">
                输入 {{ searchInputCount }} 次 / 查询 {{ searchExecCount }} 次
                <template v-if="lastSearchedKeyword">（{{ lastSearchedKeyword }}）</template>
              </span>
            </div>
          </div>

          <!-- v-throttle -->
          <div class="demo-box">
            <div class="demo-box-head">
              <span class="demo-box-title">v-throttle · 固定间隔节流</span>
              <el-button link type="primary" size="small" @click="resetThrottleDemo">重置计数</el-button>
            </div>
            <div class="demo-inline" style="margin-bottom: 10px">
              <el-button
                v-throttle:1500="onThrottleExport"
                size="small"
                type="warning"
                plain
                @click="throttleRawClicks++"
              >
                狂点导出（1.5s 仅放行 1 次）
              </el-button>
              <span class="stat-pill">
                点击
                <strong>{{ throttleRawClicks }}</strong>
                次 → 执行
                <strong>{{ throttleExecCount }}</strong>
                次
              </span>
            </div>
            <div class="raw-hint">
              最近一次放行时间：
              <strong class="slim-mono">{{ lastThrottleTime }}</strong>
              · 适合导出、刷新等需要立即响应且限制调用频率的操作。
            </div>
          </div>

          <!-- v-perm -->
          <div class="demo-box">
            <div class="demo-box-head">
              <span class="demo-box-title">v-perm · 按钮级权限控制</span>
              <el-button link type="primary" size="small" @click="router.push('/help/perm')">
                完整权限指南 →
              </el-button>
            </div>
            <div class="demo-inline" style="margin-bottom: 10px">
              <el-tag :type="isSuperAdmin ? 'success' : 'info'" size="small" effect="light">
                {{
                  isSuperAdmin ? '当前超管：全部放行 (*)' : `当前已授权 ${userStore.permissions.length} 项`
                }}
              </el-tag>
            </div>
            <div class="demo-inline" style="margin-bottom: 8px">
              <el-button v-perm="'sys:user:add'" size="small" type="primary" plain>
                单权限 (sys:user:add)
              </el-button>
              <el-button v-perm="['sys:role:edit', 'sys:role:assignMenu']" size="small" type="success" plain>
                OR 数组
              </el-button>
              <el-button v-perm.all="['sys:user:edit', 'sys:user:delete']" size="small" type="warning" plain>
                AND (.all)
              </el-button>
              <el-button v-perm="'biz:demo:not_granted'" size="small" type="danger" plain>
                未授权按钮
              </el-button>
            </div>
            <div class="raw-hint">
              无权按钮直接移出 DOM 节点；后端接口与数据范围注解详见「组件帮助 → 权限帮助」。
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- 3. 代码示例 -->
    <div class="code-two-col">
      <div class="slim-card doc-card">
        <div class="doc-head">
          <span class="title-bar" />
          <h3>3. v-copy / v-debounce / v-throttle 代码示例</h3>
          <el-button
            v-copy="{ text: CODE_UTILS_DIRECTIVES, message: '代码已复制到剪贴板' }"
            link
            type="primary"
            style="margin-left: auto"
          >
            复制代码
          </el-button>
        </div>
        <pre class="code-block"><code>{{ CODE_UTILS_DIRECTIVES }}</code></pre>
      </div>

      <div class="slim-card doc-card">
        <div class="doc-head">
          <span class="title-bar" />
          <h3>4. v-perm 权限指令代码示例</h3>
          <el-button
            v-copy="{ text: CODE_PERM_DIRECTIVE, message: '代码已复制到剪贴板' }"
            link
            type="primary"
            style="margin-left: auto"
          >
            复制代码
          </el-button>
        </div>
        <pre class="code-block"><code>{{ CODE_PERM_DIRECTIVE }}</code></pre>
      </div>
    </div>

    <!-- 4. 参数与修饰符明细 -->
    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>5. 参数、修饰符与对象配置速查</h3>
      </div>
      <div class="doc-tables">
        <el-table :data="DIRECTIVE_API_ROWS" stripe style="width: 100%">
          <el-table-column prop="directive" label="指令" width="120">
            <template #default="{ row }">
              <el-tag type="primary" effect="light">{{ row.directive }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="usage" label="写法" width="340">
            <template #default="{ row }">
              <code class="inline-code">{{ row.usage }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="detail" label="行为说明" min-width="300" />
        </el-table>
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss" src="./helpDocs.scss" />
<style lang="scss" scoped>
.directive-demo-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;

  @include respond-below(lg) {
    grid-template-columns: 1fr;
  }
}

.demo-box-head {
  @include flex-between(8px);
  margin-bottom: 12px;

  .demo-box-title {
    margin-bottom: 0;
  }
}

.dblclick-tag {
  cursor: copy;
  user-select: none;
}

.stat-pill {
  font-size: 12.5px;
  color: var(--slim-text-secondary);
  font-variant-numeric: tabular-nums;

  strong {
    color: var(--slim-primary);
    font-weight: 700;
  }
}
</style>
