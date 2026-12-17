<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { copyHelpCode } from './helpUtils'

const router = useRouter()
const userStore = useUserStore()

const testPermInput = ref('sys:user:add')
const isSuperAdmin = computed(() => userStore.permissions.includes('*'))
const testPermPassed = computed(() => userStore.hasPerm(testPermInput.value.trim()))
const QUICK_PERM_SAMPLES = [
  'sys:user:add',
  'sys:user:delete',
  'sys:role:assignMenu',
  'cmpt:lstab:edit',
  'biz:demo:approve'
]

const CODE_PERM_FRONTEND = `<script setup lang="ts">
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()

// 1. 在 JS/TS 逻辑中判断权限（如条件分支、动态禁用）
const canResetPwd = userStore.hasPerm('sys:user:resetPwd')
${'</'}script>

<template>
  <!-- 2. 单个按钮权限：无权时直接从 DOM 移除 -->
  <el-button v-perm="'sys:user:add'" type="primary">+ 新增用户</el-button>

  <!-- 3. 满足任意一个权限即显示（OR） -->
  <el-button v-perm="['sys:user:add', 'sys:user:edit']">保存</el-button>

  <!-- 4. 必须同时具备全部权限才显示（AND） -->
  <el-button v-perm.all="['sys:user:edit', 'sys:user:assignRole']">高级授权</el-button>

  <!-- 5. 结合 JS 方法控制状态（保留按钮但置灰） -->
  <el-button :disabled="!canResetPwd">重置密码</el-button>
</template>`

const CODE_PERM_ROUTE = `// src/router/modules/biz.ts
import type { RouteRecordRaw } from 'vue-router'

const bizRoutes: RouteRecordRaw[] = [
  {
    path: 'biz/order',
    name: 'OrderManage',
    component: () => import('@/views/biz/OrderManageView.vue'),
    meta: {
      title: '订单管理',
      group: '业务中心',
      perm: 'biz:order:list' // 与「菜单权限」中的权限标识一致，无权自动跳 /403
    }
  }
]`

const CODE_PERM_BACKEND = `@RestController
@RequestMapping("/biz/order")
public class BizOrderController {

    // 1. 接口权限 + 行级数据范围自动过滤（按角色 5 档范围自动拼装机构/本人条件）
    @SaCheckPermission("biz:order:list")
    @DataScope(table = "biz_order", orgColumn = "org_id", userColumn = "create_by")
    @GetMapping("/page")
    public R<PageResult<OrderRecord>> page(...) { ... }

    // 2. 单个按钮接口校验（无权返回 403）
    @SaCheckPermission("biz:order:add")
    @PostMapping("/save")
    public R<Void> save(...) { ... }

    // 3. 满足任意一个权限即放行（OR 模式）
    @SaCheckPermission(value = {"biz:order:add", "biz:order:edit"}, mode = SaMode.OR)
    @PostMapping("/submit")
    public R<Void> submit(...) { ... }
}`

const PERM_CHEATSHEET = [
  {
    layer: '前端模板',
    syntax: `v-perm="'sys:user:add'"`,
    desc: '单个权限控制，无权时直接从 DOM 中移除元素（推荐用于按钮、操作列）'
  },
  {
    layer: '前端模板',
    syntax: `v-perm="['a:add', 'a:edit']"`,
    desc: '数组任一满足（OR）：拥有其中任意一个权限标识即显示'
  },
  {
    layer: '前端模板',
    syntax: `v-perm.all="['a:edit', 'a:audit']"`,
    desc: '数组全部满足（AND）：必须同时具备列出的全部权限标识才显示'
  },
  {
    layer: '前端脚本',
    syntax: `userStore.hasPerm('sys:user:edit')`,
    desc: '在 script 逻辑中判断当前用户是否具备某权限（超级管理员自动放行）'
  },
  {
    layer: '前端路由',
    syntax: `meta: { perm: 'sys:user:list' }`,
    desc: '路由守卫自动校验页面权限或已授权菜单路径，无权访问跳转 403 页面'
  },
  {
    layer: '低代码列表',
    syntax: '列表模型 → 操作按钮 → 权限标识',
    desc: '为 SlimLsTab 头部/行内按钮配置权限标识后，运行时自动隐藏无权按钮'
  },
  {
    layer: '后端接口',
    syntax: `@SaCheckPermission("sys:user:add")`,
    desc: '服务端强制校验接口权限（支持 SaMode.OR / SaMode.AND），防止绕过前端调用'
  },
  {
    layer: '数据范围',
    syntax: `@DataScope(table, orgColumn, userColumn)`,
    desc: '按角色配置的 5 档数据范围自动过滤机构与本人数据，多角色自动取最大并集'
  }
]
</script>

<template>
  <div class="doc-stack">
    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>1. 当前登录账号权限与在线试测</h3>
      </div>
      <div class="demo-body">
        <div class="perm-profile-bar">
          <div class="perm-profile-item">
            <span class="demo-label">当前账号：</span>
            <strong class="slim-mono">{{ userStore.userInfo?.username || '-' }}</strong>
            <span class="raw-hint">
              （{{ userStore.userInfo?.realName || '-' }} ·
              {{ userStore.userInfo?.orgName || '未分配机构' }}）
            </span>
          </div>
          <div class="perm-profile-item">
            <span class="demo-label">已绑定角色：</span>
            <div class="tag-strip">
              <el-tag v-for="r in userStore.roles" :key="r" type="primary" effect="light">{{ r }}</el-tag>
              <span v-if="!userStore.roles.length" class="raw-hint">未分配</span>
            </div>
          </div>
          <div class="perm-profile-item">
            <span class="demo-label">权限状态：</span>
            <el-tag v-if="isSuperAdmin" type="success" effect="light">全部放行（超级管理员）</el-tag>
            <el-tag v-else type="info" effect="light">
              已授权 {{ userStore.permissions.length }} 项权限标识
            </el-tag>
          </div>
        </div>

        <div class="demo-grid">
          <div class="demo-box">
            <div class="demo-box-title">实时检验权限标识（userStore.hasPerm）</div>
            <div class="demo-inline">
              <el-input
                v-model="testPermInput"
                placeholder="输入权限标识，如 sys:user:add"
                clearable
                style="width: 240px"
              />
              <el-tag :type="testPermPassed ? 'success' : 'danger'" effect="light">
                {{ testPermPassed ? '有权限（放行）' : '无权限（拦截）' }}
              </el-tag>
            </div>
            <div class="quick-perm-row">
              <span class="raw-hint">快捷试测：</span>
              <button
                v-for="sample in QUICK_PERM_SAMPLES"
                :key="sample"
                type="button"
                class="perm-sample-btn"
                @click="testPermInput = sample"
              >
                {{ sample }}
              </button>
            </div>
          </div>

          <div class="demo-box">
            <div
              class="demo-box-title"
              style="display: flex; align-items: center; justify-content: space-between"
            >
              <span>v-perm 指令按钮实时渲染效果</span>
              <el-button link type="primary" size="small" @click="router.push('/help/directive')">
                查看全部内置指令 →
              </el-button>
            </div>
            <div class="demo-inline">
              <el-button v-perm="'sys:user:add'" type="primary">新增用户 (sys:user:add)</el-button>
              <el-button v-perm="['sys:role:edit', 'sys:role:assignMenu']" type="success" plain>
                角色管理 (OR)
              </el-button>
              <el-button v-perm="'biz:demo:not_granted'" type="danger" plain>
                未授权按钮（非超管将隐藏）
              </el-button>
            </div>
            <div class="raw-hint" style="margin-top: 10px">
              说明：无权按钮不会仅做隐藏，而是由指令直接移出页面节点；用普通账号（如 u10001 / 密码
              1）登录可直观对比效果。
            </div>
          </div>
        </div>
      </div>
    </div>

    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>2. 新模块权限 4 步接入流程</h3>
      </div>
      <div class="step-cards perm-steps">
        <div class="step-card">
          <div class="step-num">STEP 1</div>
          <div class="step-title">登记菜单与按钮标识</div>
          <div class="step-desc">
            在「组织权限 → 菜单权限」新增页面菜单与下属按钮，按
            <code>模块:业务:动作</code>
            命名（如
            <code>biz:order:add</code>
            ）。
          </div>
        </div>
        <div class="step-card">
          <div class="step-num">STEP 2</div>
          <div class="step-title">角色授权与数据范围</div>
          <div class="step-desc">
            在「角色管理」勾选该角色可访问的菜单按钮，并按需配置 5 档数据范围，再通过批量授权分配给用户。
          </div>
        </div>
        <div class="step-card">
          <div class="step-num">STEP 3</div>
          <div class="step-title">前端路由与按钮接入</div>
          <div class="step-desc">
            路由配置
            <code>meta.perm</code>
            拦截未授权页面，模板按钮挂
            <code>v-perm</code>
            ，脚本判断用
            <code>userStore.hasPerm()</code>
            。
          </div>
        </div>
        <div class="step-card">
          <div class="step-num">STEP 4</div>
          <div class="step-title">后端接口强校验</div>
          <div class="step-desc">
            后端接口贴
            <code>@SaCheckPermission</code>
            防越权调用；列表查询贴
            <code>@DataScope</code>
            自动按机构/本人过滤。
          </div>
        </div>
      </div>
    </div>

    <div class="code-two-col">
      <div class="slim-card doc-card">
        <div class="doc-head">
          <span class="title-bar" />
          <h3>3. 前端按钮指令与脚本判断</h3>
          <el-button link type="primary" style="margin-left: auto" @click="copyHelpCode(CODE_PERM_FRONTEND)">
            复制代码
          </el-button>
        </div>
        <pre class="code-block"><code>{{ CODE_PERM_FRONTEND }}</code></pre>
      </div>

      <div class="slim-card doc-card">
        <div class="doc-head">
          <span class="title-bar" />
          <h3>4. 后端接口与数据权限注解</h3>
          <el-button link type="primary" style="margin-left: auto" @click="copyHelpCode(CODE_PERM_BACKEND)">
            复制代码
          </el-button>
        </div>
        <pre class="code-block"><code>{{ CODE_PERM_BACKEND }}</code></pre>
      </div>
    </div>

    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>5. 路由级权限配置示例</h3>
        <el-button link type="primary" style="margin-left: auto" @click="copyHelpCode(CODE_PERM_ROUTE)">
          复制代码
        </el-button>
      </div>
      <pre class="code-block"><code>{{ CODE_PERM_ROUTE }}</code></pre>
    </div>

    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>6. 权限控制方式速查表</h3>
      </div>
      <div class="doc-tables">
        <el-table :data="PERM_CHEATSHEET" stripe style="width: 100%">
          <el-table-column prop="layer" label="层级" width="115">
            <template #default="{ row }">
              <el-tag
                :type="
                  row.layer.startsWith('前端')
                    ? 'primary'
                    : row.layer === '低代码列表'
                      ? 'warning'
                      : 'success'
                "
                effect="light"
              >
                {{ row.layer }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="syntax" label="写法 / 配置入口" width="320">
            <template #default="{ row }">
              <code class="inline-code">{{ row.syntax }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="desc" label="作用与使用场景" min-width="300" />
        </el-table>
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss" src="./helpDocs.scss" />
