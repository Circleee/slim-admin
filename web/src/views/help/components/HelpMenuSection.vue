<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { fetchMenuModules, type MenuModuleRecord, type MenuNode } from '@/api/system'
import SlimMenu from '@/components/common/SlimMenu.vue'
import { copyHelpCode } from './helpUtils'

const router = useRouter()

const moduleOptions = ref<MenuModuleRecord[]>([])
const demoModuleCode = ref('portal_demo')
const demoSurface = ref<'card' | 'sidebar' | 'transparent'>('card')
const demoCollapse = ref(false)
const demoAutoNavigate = ref(false)
const demoActiveIndex = ref('')
const lastSelected = ref<MenuNode | null>(null)

const CODE_MENU_BASIC = `<script setup lang="ts">
import { ref } from 'vue'
import SlimMenu from '@/components/common/SlimMenu.vue'

const collapsed = ref(false)
${'</'}script>

<template>
  <!-- 1. 横版菜单：直接传入「菜单权限」中的模块编码 -->
  <SlimMenu module-code="portal_demo" mode="horizontal" surface="card" />

  <!-- 2. 竖版菜单：支持折叠、手风琴与独立卡片外观 -->
  <SlimMenu
    module-code="portal_demo"
    mode="vertical"
    :collapse="collapsed"
    surface="card"
  />
</template>`

const CODE_MENU_CONTROLLED = `<script setup lang="ts">
import { ref } from 'vue'
import type { MenuNode } from '@/api/system'
import SlimMenu from '@/components/common/SlimMenu.vue'

const activeIndex = ref('')
const currentNode = ref<MenuNode | null>(null)

function handleSelect(node: MenuNode, index: string) {
  activeIndex.value = index
  currentNode.value = node
  // 当 autoNavigate=false 时，可在当前页面右侧自主切换列表、内嵌页或业务视图
}
${'</'}script>

<template>
  <SlimMenu
    module-code="portal_demo"
    mode="vertical"
    surface="card"
    :active-index="activeIndex"
    :auto-navigate="false"
    @select="handleSelect"
  />
</template>`

const MENU_PROPS = [
  {
    name: 'mode',
    type: "'vertical' | 'horizontal'",
    def: "'vertical'",
    desc: '菜单排列方向：竖版侧边栏或横版顶部栏'
  },
  {
    name: 'moduleCode',
    type: 'string',
    def: "''",
    desc: '菜单模块编码（如 portal_demo、admin），未传 menus 时自动拉取当前用户已授权菜单树并缓存'
  },
  {
    name: 'menus',
    type: 'MenuNode[]',
    def: 'undefined',
    desc: '外部直接传入的受控菜单树；传入后优先使用，不再请求接口'
  },
  {
    name: 'activeIndex',
    type: 'string',
    def: 'undefined',
    desc: '外部受控激活索引；不传时自动联动当前页面路由（支持含查询参数的动态列表地址）'
  },
  {
    name: 'collapse',
    type: 'boolean',
    def: 'false',
    desc: '竖版模式下是否折叠为图标栏'
  },
  {
    name: 'uniqueOpened',
    type: 'boolean',
    def: 'false',
    desc: '竖版模式下是否开启手风琴（同时仅保持一个子菜单展开）'
  },
  {
    name: 'ellipsis',
    type: 'boolean',
    def: 'true',
    desc: '横版模式下超出宽度时是否自动折叠进省略菜单'
  },
  {
    name: 'autoNavigate',
    type: 'boolean',
    def: 'true',
    desc: '点击菜单时是否自动执行默认跳转（站内路由/动态列表跳转、外链新窗口打开并保持原高亮）'
  },
  {
    name: 'surface',
    type: "'transparent' | 'card' | 'sidebar'",
    def: "'transparent'",
    desc: '容器外观风格：透明融入父容器、独立卡片边框或侧边栏语义配色'
  },
  {
    name: 'indexMode',
    type: "'path' | 'id'",
    def: "'path'",
    desc: '菜单项索引依据：按路由路径（默认）或按菜单主键'
  },
  {
    name: 'emptyText',
    type: 'string',
    def: "'暂无可用菜单'",
    desc: '菜单树为空时的提示文案'
  }
]

const MENU_EVENTS_METHODS = [
  {
    kind: '事件',
    name: '@select',
    params: '(node: MenuNode, index: string)',
    desc: '点击任意菜单项时触发，返回完整节点信息（含打开方式、路由地址、内嵌地址与权限标识）'
  },
  {
    kind: '事件',
    name: '@loaded',
    params: '(menus: MenuNode[])',
    desc: '按 moduleCode 自动拉取菜单完成后触发'
  },
  {
    kind: '事件',
    name: '@error',
    params: '(err: unknown)',
    desc: '菜单拉取失败时触发'
  },
  {
    kind: '方法',
    name: 'refresh()',
    params: '() => Promise<void>',
    desc: '通过 ref 强制清除当前模块缓存并重新拉取菜单'
  },
  {
    kind: '方法',
    name: 'open(index) / close(index)',
    params: '(index: string)',
    desc: '通过 ref 手动展开或收起指定子菜单'
  },
  {
    kind: '方法',
    name: 'updateActiveIndex(index)',
    params: '(index: string)',
    desc: '通过 ref 手动同步菜单高亮索引'
  }
]

function openModeLabel(mode?: string) {
  if (mode === 'IFRAME') return '内嵌页面'
  if (mode === 'BLANK') return '新窗口外链'
  return '站内页面'
}

function openModeTag(mode?: string): 'primary' | 'success' | 'info' {
  if (mode === 'IFRAME') return 'primary'
  if (mode === 'BLANK') return 'info'
  return 'success'
}

async function loadModules() {
  try {
    const list = (await fetchMenuModules()).filter((m) => !m.disabled)
    moduleOptions.value = list
    if (list.length > 0 && !list.some((m) => m.moduleCode === demoModuleCode.value)) {
      demoModuleCode.value = list[0].moduleCode
    }
  } catch {
    // 非管理员无模块管理接口权限时，保留内置演示模块选项
  }
}

function handleDemoSelect(node: MenuNode, index: string) {
  lastSelected.value = node
  if (!demoAutoNavigate.value) {
    demoActiveIndex.value = index
    ElMessage.info(`已选中：${node.menuName}（${openModeLabel(node.openMode)}）`)
  }
}

function handleOpenSelected() {
  const node = lastSelected.value
  if (!node) return
  if (node.openMode === 'BLANK' && /^https?:\/\//i.test(node.path)) {
    window.open(node.path, '_blank', 'noopener,noreferrer')
    return
  }
  if (node.openMode === 'IFRAME' && /^https?:\/\//i.test(node.frameSrc)) {
    window.open(node.frameSrc, '_blank', 'noopener,noreferrer')
    return
  }
  if (node.path && !/^https?:\/\//i.test(node.path)) {
    void router.push(node.path)
  }
}

onMounted(() => {
  void loadModules()
})
</script>

<template>
  <div class="doc-stack">
    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>1. 在线交互演示（横版 &amp; 竖版实时预览）</h3>
        <div class="demo-switcher">
          <span>菜单模块：</span>
          <el-select v-model="demoModuleCode" style="width: 190px">
            <el-option
              v-for="m in moduleOptions"
              :key="m.moduleCode"
              :label="`${m.moduleName} (${m.moduleCode})`"
              :value="m.moduleCode"
            />
            <el-option
              v-if="moduleOptions.length === 0"
              label="演示业务门户 (portal_demo)"
              value="portal_demo"
            />
            <el-option v-if="moduleOptions.length === 0" label="管理后台 (admin)" value="admin" />
          </el-select>

          <span>外观：</span>
          <el-radio-group v-model="demoSurface">
            <el-radio-button value="card">卡片</el-radio-button>
            <el-radio-button value="sidebar">侧栏配色</el-radio-button>
            <el-radio-button value="transparent">透明</el-radio-button>
          </el-radio-group>

          <span>自动跳转：</span>
          <el-switch v-model="demoAutoNavigate" />
        </div>
      </div>

      <div class="demo-body">
        <div class="menu-demo-section">
          <div class="demo-box-title">横版顶部菜单（mode="horizontal"，超宽自动省略）</div>
          <div class="menu-horizontal-stage">
            <SlimMenu
              :module-code="demoModuleCode"
              mode="horizontal"
              :surface="demoSurface"
              :active-index="demoAutoNavigate ? undefined : demoActiveIndex"
              :auto-navigate="demoAutoNavigate"
              @select="handleDemoSelect"
            />
          </div>
        </div>

        <div class="menu-demo-section">
          <div class="menu-vertical-head">
            <span class="demo-box-title">竖版侧边菜单（mode="vertical"，支持折叠与多级展开）</span>
            <div class="menu-vertical-ctrl">
              <span>折叠菜单：</span>
              <el-switch v-model="demoCollapse" />
            </div>
          </div>

          <div class="menu-vertical-layout">
            <div class="menu-vertical-aside" :class="{ collapsed: demoCollapse }">
              <SlimMenu
                :module-code="demoModuleCode"
                mode="vertical"
                :surface="demoSurface"
                :collapse="demoCollapse"
                :active-index="demoAutoNavigate ? undefined : demoActiveIndex"
                :auto-navigate="demoAutoNavigate"
                @select="handleDemoSelect"
              />
            </div>

            <div class="menu-preview-panel">
              <template v-if="lastSelected">
                <div class="preview-header">
                  <div>
                    <div class="preview-title">{{ lastSelected.menuName }}</div>
                    <div class="preview-sub">已通过 @select 事件捕获当前菜单节点信息</div>
                  </div>
                  <div class="preview-actions">
                    <el-tag :type="openModeTag(lastSelected.openMode)" effect="plain">
                      {{ openModeLabel(lastSelected.openMode) }}
                    </el-tag>
                    <el-button type="primary" plain @click="handleOpenSelected">
                      {{ lastSelected.openMode === 'INTERNAL' ? '跳转到该页面' : '打开链接地址' }}
                    </el-button>
                  </div>
                </div>

                <el-descriptions :column="2" border>
                  <el-descriptions-item label="菜单模块">{{ lastSelected.moduleCode }}</el-descriptions-item>
                  <el-descriptions-item label="权限标识">
                    <span class="slim-mono">{{ lastSelected.permCode || '-' }}</span>
                  </el-descriptions-item>
                  <el-descriptions-item label="路由 / 外链地址" :span="2">
                    <span class="slim-mono">{{ lastSelected.path || '-' }}</span>
                  </el-descriptions-item>
                  <el-descriptions-item v-if="lastSelected.frameSrc" label="内嵌页面地址" :span="2">
                    <span class="slim-mono">{{ lastSelected.frameSrc }}</span>
                  </el-descriptions-item>
                </el-descriptions>

                <div
                  v-if="lastSelected.openMode === 'IFRAME' && lastSelected.frameSrc"
                  class="preview-iframe-tip"
                >
                  内嵌模式可在业务容器内直接用
                  <code>&lt;iframe :src="node.frameSrc" /&gt;</code>
                  承载展示。
                </div>
              </template>

              <el-empty v-else description="点击左侧竖版菜单或上方横版菜单，实时查看选中节点与交互效果" />
            </div>
          </div>
        </div>
      </div>
    </div>

    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>2. 标准代码示例</h3>
      </div>

      <div class="code-stack">
        <div class="code-box">
          <div class="code-head">
            <span>基础接入（横版 / 竖版一键切换）</span>
            <el-button link type="primary" @click="copyHelpCode(CODE_MENU_BASIC)">复制代码</el-button>
          </div>
          <pre class="code-pre"><code>{{ CODE_MENU_BASIC }}</code></pre>
        </div>

        <div class="code-box">
          <div class="code-head">
            <span>受控模式（局部内容切换，不跳转浏览器路由）</span>
            <el-button link type="primary" @click="copyHelpCode(CODE_MENU_CONTROLLED)">复制代码</el-button>
          </div>
          <pre class="code-pre"><code>{{ CODE_MENU_CONTROLLED }}</code></pre>
        </div>
      </div>
    </div>

    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>3. Props 属性</h3>
      </div>
      <div class="table-wrap">
        <el-table :data="MENU_PROPS" border>
          <el-table-column prop="name" label="属性名" width="170">
            <template #default="{ row }">
              <code class="slim-mono">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="type" label="类型" width="240">
            <template #default="{ row }">
              <code class="slim-mono">{{ row.type }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="def" label="默认值" width="130">
            <template #default="{ row }">
              <code class="slim-mono">{{ row.def }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="desc" label="说明" min-width="260" />
        </el-table>
      </div>
    </div>

    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>4. 事件与暴露方法</h3>
      </div>
      <div class="table-wrap">
        <el-table :data="MENU_EVENTS_METHODS" border>
          <el-table-column prop="kind" label="类别" width="90">
            <template #default="{ row }">
              <el-tag :type="row.kind === '事件' ? 'primary' : 'success'" effect="plain">
                {{ row.kind }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="名称" width="210">
            <template #default="{ row }">
              <code class="slim-mono">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="params" label="参数 / 签名" width="240">
            <template #default="{ row }">
              <code class="slim-mono">{{ row.params }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="desc" label="说明" min-width="260" />
        </el-table>
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss" src="./helpDocs.scss" />

<style lang="scss" scoped>
.menu-demo-section {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.menu-horizontal-stage {
  width: 100%;
  min-width: 0;
}

.menu-vertical-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.menu-vertical-ctrl {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: var(--slim-text-secondary);
}

.menu-vertical-layout {
  display: flex;
  align-items: stretch;
  gap: 16px;
  min-height: 360px;
}

.menu-vertical-aside {
  width: 248px;
  flex-shrink: 0;
  transition: width 0.2s ease;

  &.collapsed {
    width: 72px;
  }
}

.menu-preview-panel {
  flex: 1;
  min-width: 0;
  padding: 18px 20px;
  border: 1px solid var(--slim-border);
  border-radius: var(--slim-radius-lg);
  background: var(--slim-bg-subtle);
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.preview-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.preview-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--slim-text-primary);
}

.preview-sub {
  margin-top: 2px;
  font-size: 12.5px;
  color: var(--slim-text-muted);
}

.preview-actions {
  display: inline-flex;
  align-items: center;
  gap: 10px;
}

.preview-iframe-tip {
  padding: 10px 12px;
  border-radius: var(--slim-radius);
  background: var(--slim-primary-soft);
  color: var(--slim-text-secondary);
  font-size: 13px;
}

.code-stack {
  padding: 16px 20px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.table-wrap {
  padding: 16px 20px;
}

@media (max-width: 900px) {
  .menu-vertical-layout {
    flex-direction: column;
  }

  .menu-vertical-aside,
  .menu-vertical-aside.collapsed {
    width: 100%;
  }
}
</style>
