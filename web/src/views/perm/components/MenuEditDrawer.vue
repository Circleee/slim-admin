<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchLstabOptions, type LstabOption } from '@/api/cmpt'
import {
  PAGE_TRANSITION_OPTIONS,
  saveMenuApi,
  updateMenuApi,
  type MenuModuleRecord,
  type MenuNode
} from '@/api/system'
import SlimIconPicker from '@/components/common/SlimIconPicker.vue'

export interface NavTreeNode extends MenuNode {
  buttonCount: number
  navChildren: NavTreeNode[]
}

interface ParentOption {
  id: string
  menuName: string
  disabled?: boolean
  children?: ParentOption[]
}

const EXTRA_ICON_PRESETS = ['NEW', 'HOT', 'BETA', 'Star', 'Promotion', 'MagicStick', 'Bell']

const props = defineProps<{
  activeModuleCode: string
  activeModule: MenuModuleRecord | null
  navTree: NavTreeNode[]
  rootCount: number
}>()

const emit = defineEmits<{
  saved: [newActiveId?: string]
}>()

const visible = ref(false)
const isEdit = ref(false)
const saving = ref(false)
const advancedOpen = ref(false)
const lstabOptions = ref<LstabOption[]>([])
const linkedListCode = ref('')

const form = reactive({
  id: '',
  moduleCode: 'admin',
  parentId: '0',
  menuType: 'C' as 'M' | 'C' | 'F',
  menuName: '',
  path: '',
  component: '',
  icon: '',
  openMode: 'INTERNAL' as 'INTERNAL' | 'IFRAME' | 'BLANK',
  frameSrc: '',
  frameLoading: true,
  keepAlive: true,
  hiddenTag: false,
  fixedTag: false,
  activePath: '',
  showParent: true,
  extraIcon: '',
  redirect: '',
  enterTransition: '',
  leaveTransition: '',
  permCode: '',
  sortNo: 10,
  visible: true,
  disabled: false
})

const parentSelectTree = computed<ParentOption[]>(() => {
  const build = (nodes: NavTreeNode[], ancestorDisabled = false): ParentOption[] =>
    nodes.map((n) => {
      const disabled = ancestorDisabled || (isEdit.value && n.id === form.id)
      return {
        id: n.id,
        menuName: n.menuName,
        disabled,
        children: n.navChildren.length ? build(n.navChildren, disabled) : undefined
      }
    })
  return [{ id: '0', menuName: '顶级目录', children: build(props.navTree) }]
})

/** 当前模块下已有站内菜单路径列表（供 activePath / redirect 快捷选择） */
const existingRouteOptions = computed(() => {
  const out: Array<{ path: string; label: string }> = []
  const walk = (nodes: NavTreeNode[]) => {
    for (const n of nodes) {
      if (n.menuType === 'C' && n.path && n.openMode !== 'BLANK') {
        out.push({ path: n.path, label: `${n.menuName}（${n.path}）` })
      }
      if (n.navChildren.length) walk(n.navChildren)
    }
  }
  walk(props.navTree)
  return out
})

watch(
  () => form.hiddenTag,
  (val) => {
    if (val) form.fixedTag = false
  }
)

watch(
  () => form.fixedTag,
  (val) => {
    if (val) form.hiddenTag = false
  }
)

async function loadLstabOptions() {
  if (lstabOptions.value.length > 0) return
  try {
    lstabOptions.value = await fetchLstabOptions()
  } catch {
    lstabOptions.value = []
  }
}

function extractListCodeFromPath(path?: string): string {
  if (!path) return ''
  const qMatch = path.match(/^\/table\?(?:.*&)?(?:key|code)=([^&]+)/)
  if (qMatch?.[1]) {
    try {
      return decodeURIComponent(qMatch[1])
    } catch {
      return qMatch[1]
    }
  }
  const pMatch = path.match(/^\/cmpt\/list\/([^?]+)/)
  if (pMatch?.[1]) {
    try {
      return decodeURIComponent(pMatch[1])
    } catch {
      return pMatch[1]
    }
  }
  return ''
}

function handlePickListModel(listCode: string) {
  if (!listCode) return
  form.path = `/table?key=${encodeURIComponent(listCode)}`
  const hit = lstabOptions.value.find((item) => item.listCode === listCode)
  if (hit && !form.menuName.trim()) {
    form.menuName = hit.listName
  }
  if (!form.icon) {
    form.icon = 'List'
  }
}

function handlePathInput(val: string) {
  linkedListCode.value = extractListCodeFromPath(val)
}

function hasAdvancedConfig(): boolean {
  return Boolean(
    form.activePath ||
    form.redirect ||
    form.enterTransition ||
    form.leaveTransition ||
    form.hiddenTag ||
    form.fixedTag ||
    !form.keepAlive ||
    !form.showParent
  )
}

function openCreate(parent?: MenuNode | null, forceType?: 'M' | 'C' | 'F') {
  isEdit.value = false
  const targetType = forceType || (parent ? (parent.menuType === 'M' ? 'C' : 'F') : 'M')
  const siblingCount = parent ? (parent.children || []).length : props.rootCount
  Object.assign(form, {
    id: '',
    moduleCode: props.activeModuleCode,
    parentId: parent ? parent.id : '0',
    menuType: targetType,
    menuName: '',
    path: '',
    component: '',
    icon: targetType === 'M' ? 'Folder' : targetType === 'C' ? 'Document' : '',
    openMode: 'INTERNAL',
    frameSrc: '',
    frameLoading: true,
    keepAlive: true,
    hiddenTag: false,
    fixedTag: false,
    activePath: '',
    showParent: true,
    extraIcon: '',
    redirect: '',
    enterTransition: '',
    leaveTransition: '',
    permCode: '',
    sortNo: siblingCount + 1,
    visible: true,
    disabled: false
  })
  linkedListCode.value = ''
  advancedOpen.value = false
  void loadLstabOptions()
  visible.value = true
}

function openEdit(row: MenuNode) {
  isEdit.value = true
  const mode = row.openMode === 'IFRAME' || row.openMode === 'BLANK' ? row.openMode : 'INTERNAL'
  Object.assign(form, {
    id: row.id,
    moduleCode: row.moduleCode || props.activeModuleCode,
    parentId: row.parentId || '0',
    menuType: row.menuType,
    menuName: row.menuName,
    path: row.path || '',
    component: row.component || '',
    icon: row.icon || '',
    openMode: mode,
    frameSrc: row.frameSrc || '',
    frameLoading: row.frameLoading ?? true,
    keepAlive: row.keepAlive ?? true,
    hiddenTag: row.hiddenTag ?? false,
    fixedTag: row.fixedTag ?? false,
    activePath: row.activePath || '',
    showParent: row.showParent ?? true,
    extraIcon: row.extraIcon || '',
    redirect: row.redirect || '',
    enterTransition: row.enterTransition || '',
    leaveTransition: row.leaveTransition || '',
    permCode: row.permCode || '',
    sortNo: row.sortNo ?? 10,
    visible: row.visible ?? true,
    disabled: row.disabled ?? false
  })
  linkedListCode.value = extractListCodeFromPath(form.path)
  advancedOpen.value = hasAdvancedConfig()
  void loadLstabOptions()
  visible.value = true
}

async function submitForm() {
  if (!form.menuName.trim()) {
    ElMessage.warning('请填写名称')
    return
  }
  if (form.menuType === 'C' && form.openMode === 'IFRAME' && !form.frameSrc.trim()) {
    ElMessage.warning('内嵌页面请填写外站地址（frameSrc）')
    return
  }
  if (form.menuType === 'C' && form.openMode === 'BLANK' && !/^https?:\/\//i.test(form.path.trim())) {
    ElMessage.warning('外链菜单路由地址须以 http:// 或 https:// 开头')
    return
  }
  saving.value = true
  try {
    const payload = {
      ...form,
      moduleCode: props.activeModuleCode
    }
    let newActiveId: string | undefined
    if (isEdit.value) {
      await updateMenuApi(payload)
      ElMessage.success('菜单权限已更新')
    } else {
      const newId = await saveMenuApi(payload)
      ElMessage.success('菜单权限已新增')
      if (form.menuType !== 'F' && newId) {
        newActiveId = newId
      }
    }
    visible.value = false
    emit('saved', newActiveId)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  } finally {
    saving.value = false
  }
}

defineExpose({ openCreate, openEdit })
</script>

<template>
  <el-drawer
    v-model="visible"
    :title="isEdit ? '编辑菜单权限' : form.menuType === 'F' ? '新增按钮权限' : '新增菜单'"
    size="520px"
  >
    <el-form label-position="top">
      <div class="two-col">
        <el-form-item label="所属菜单模块">
          <el-tag type="primary" effect="light">
            {{ activeModule?.moduleName || activeModuleCode }}（{{ activeModuleCode }}）
          </el-tag>
        </el-form-item>
        <el-form-item label="节点类型" required>
          <el-radio-group v-model="form.menuType">
            <el-radio-button value="M">目录</el-radio-button>
            <el-radio-button value="C">菜单</el-radio-button>
            <el-radio-button value="F">按钮</el-radio-button>
          </el-radio-group>
        </el-form-item>
      </div>

      <el-form-item label="上级节点">
        <el-tree-select
          v-model="form.parentId"
          :data="parentSelectTree"
          node-key="id"
          :props="{ label: 'menuName', children: 'children', disabled: 'disabled' }"
          check-strictly
          default-expand-all
          filterable
          style="width: 100%"
          placeholder="请选择上级目录或菜单"
        />
      </el-form-item>

      <el-form-item :label="form.menuType === 'F' ? '按钮名称' : '菜单名称'" required>
        <el-input
          v-model="form.menuName"
          :placeholder="form.menuType === 'F' ? '如：新增用户 / 重置密码' : '如：用户管理'"
        />
      </el-form-item>

      <el-form-item v-if="form.menuType === 'C'" label="打开方式">
        <el-radio-group v-model="form.openMode">
          <el-radio-button value="INTERNAL">站内页面</el-radio-button>
          <el-radio-button value="IFRAME">内嵌 IFRAME</el-radio-button>
          <el-radio-button value="BLANK">新窗口外链</el-radio-button>
        </el-radio-group>
      </el-form-item>

      <!-- 站内菜单字段 -->
      <template v-if="form.menuType === 'C' && form.openMode === 'INTERNAL'">
        <el-form-item label="关联列表模型（选填）">
          <el-select
            v-model="linkedListCode"
            clearable
            filterable
            placeholder="选择低代码列表模型，自动生成 /table?key=..."
            style="width: 100%"
            @change="handlePickListModel"
          >
            <el-option
              v-for="item in lstabOptions"
              :key="item.id"
              :label="`${item.listName} (${item.listCode})`"
              :value="item.listCode"
            >
              <div class="lstab-opt-row">
                <span>{{ item.listName }}</span>
                <span class="lstab-opt-code">{{ item.listCode }}</span>
              </div>
            </el-option>
          </el-select>
        </el-form-item>

        <el-form-item label="路由地址">
          <el-input
            v-model="form.path"
            placeholder="如：/perm/user 或 /table?key=userlist"
            @input="handlePathInput"
          />
        </el-form-item>

        <el-form-item label="页面组件（选填，供独立前台动态路由映射）">
          <el-input v-model="form.component" placeholder="如：views/order/Index" />
        </el-form-item>
      </template>

      <!-- 内嵌 IFRAME 字段 -->
      <template v-else-if="form.menuType === 'C' && form.openMode === 'IFRAME'">
        <el-form-item label="外站内嵌地址（frameSrc）" required>
          <el-input v-model="form.frameSrc" placeholder="如：https://cn.vuejs.org/ 或 /docs/guide.html" />
        </el-form-item>

        <div class="two-col">
          <el-form-item label="路由标识（选填，留空自动分配）">
            <el-input v-model="form.path" placeholder="如：/iframe/vue-doc" />
          </el-form-item>
          <el-form-item label="首次加载动画">
            <el-switch v-model="form.frameLoading" active-text="开启" inactive-text="关闭" />
          </el-form-item>
        </div>
      </template>

      <!-- 外链菜单字段 -->
      <template v-else-if="form.menuType === 'C' && form.openMode === 'BLANK'">
        <el-form-item label="外部链接地址（点击新窗口打开）" required>
          <el-input v-model="form.path" placeholder="如：https://element-plus.org/zh-CN/" />
        </el-form-item>
      </template>

      <!-- 目录路由地址（选填） -->
      <el-form-item v-else-if="form.menuType === 'M'" label="目录路由前缀（选填）">
        <el-input v-model="form.path" placeholder="如：/sys 或 /help" />
      </el-form-item>

      <!-- 图标与右侧附加图标/徽标 -->
      <div v-if="form.menuType !== 'F'" class="two-col">
        <el-form-item label="菜单图标">
          <SlimIconPicker v-model="form.icon" placeholder="点击选择图标" />
        </el-form-item>
        <el-form-item label="右侧附加图标 / 徽标">
          <el-select
            v-model="form.extraIcon"
            clearable
            filterable
            allow-create
            default-first-option
            placeholder="图标名或文字如 NEW / HOT"
            style="width: 100%"
          >
            <el-option v-for="opt in EXTRA_ICON_PRESETS" :key="opt" :label="opt" :value="opt" />
          </el-select>
        </el-form-item>
      </div>

      <div class="two-col">
        <el-form-item label="权限标识">
          <el-input v-model="form.permCode" placeholder="如：sys:user:list" />
        </el-form-item>
        <el-form-item label="排序号">
          <el-input-number v-model="form.sortNo" :min="0" style="width: 100%" />
        </el-form-item>
      </div>

      <div class="switch-row">
        <el-form-item v-if="form.menuType !== 'F'" label="侧栏可见">
          <el-switch v-model="form.visible" />
        </el-form-item>
        <el-form-item v-if="form.menuType === 'M'" label="保留父目录折叠">
          <el-switch v-model="form.showParent" active-text="保留" inactive-text="单子项提升" />
        </el-form-item>
        <el-form-item label="是否停用">
          <el-switch v-model="form.disabled" />
        </el-form-item>
      </div>

      <!-- 高级路由、缓存、标签页与动效配置 -->
      <details
        v-if="form.menuType !== 'F'"
        class="adv-details"
        :open="advancedOpen"
        @toggle="advancedOpen = ($event.target as HTMLDetailsElement).open"
      >
        <summary class="adv-summary">
          <span>高级配置（缓存 / 标签页 / 高亮 / 重定向 / 切换动效）</span>
          <el-icon class="adv-arrow"><ArrowRight /></el-icon>
        </summary>
        <div class="adv-body">
          <el-form-item label="默认重定向路径（redirect，选填）">
            <el-select
              v-model="form.redirect"
              clearable
              filterable
              allow-create
              default-first-option
              placeholder="点击目录或直访当前路径时自动跳转目标"
              style="width: 100%"
            >
              <el-option
                v-for="item in existingRouteOptions"
                :key="item.path"
                :label="item.label"
                :value="item.path"
              />
            </el-select>
          </el-form-item>

          <template v-if="form.menuType === 'C' && form.openMode !== 'BLANK'">
            <el-form-item label="高亮归属菜单（activePath，隐藏详情页专用）">
              <el-select
                v-model="form.activePath"
                clearable
                filterable
                allow-create
                default-first-option
                placeholder="打开本页时高亮指定的左侧菜单路径"
                style="width: 100%"
              >
                <el-option
                  v-for="item in existingRouteOptions"
                  :key="item.path"
                  :label="item.label"
                  :value="item.path"
                />
              </el-select>
            </el-form-item>

            <div class="switch-row">
              <el-form-item label="页面缓存 (keepAlive)">
                <el-switch v-model="form.keepAlive" />
              </el-form-item>
              <el-form-item label="固定标签页 (fixedTag)">
                <el-switch v-model="form.fixedTag" />
              </el-form-item>
              <el-form-item label="隐藏标签页 (hiddenTag)">
                <el-switch v-model="form.hiddenTag" />
              </el-form-item>
            </div>

            <div class="two-col">
              <el-form-item label="入场动画">
                <el-select v-model="form.enterTransition" clearable style="width: 100%">
                  <el-option
                    v-for="t in PAGE_TRANSITION_OPTIONS"
                    :key="t.value"
                    :label="t.label"
                    :value="t.value"
                  />
                </el-select>
              </el-form-item>
              <el-form-item label="离场动画">
                <el-select v-model="form.leaveTransition" clearable style="width: 100%">
                  <el-option
                    v-for="t in PAGE_TRANSITION_OPTIONS"
                    :key="t.value"
                    :label="t.label"
                    :value="t.value"
                  />
                </el-select>
              </el-form-item>
            </div>
          </template>
        </div>
      </details>
    </el-form>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
    </template>
  </el-drawer>
</template>

<style lang="scss" scoped>
.two-col {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 14px;
}

.switch-row {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 24px;
}

.lstab-opt-row {
  @include flex-between(12px);
}

.lstab-opt-code {
  font-size: 12px;
  color: var(--slim-text-muted);
  font-family: Consolas, monospace;
}

.adv-details {
  margin-top: 4px;
  border-radius: var(--slim-radius);
  border: 1px solid var(--slim-border);
  overflow: hidden;

  &[open] .adv-arrow {
    transform: rotate(90deg);
  }
}

.adv-summary {
  @include flex-between(8px);
  padding: 11px 14px;
  font-size: 13px;
  font-weight: 600;
  color: var(--slim-text-secondary);
  background: var(--slim-bg-subtle);
  cursor: pointer;
  list-style: none;
  user-select: none;

  &::-webkit-details-marker {
    display: none;
  }
}

.adv-arrow {
  font-size: 13px;
  color: var(--slim-text-muted);

  @include motion-ok {
    transition: transform 0.16s ease;
  }
}

.adv-body {
  padding: 14px 14px 4px;
  border-top: 1px solid var(--slim-border);
  background: var(--slim-bg-surface);
}
</style>
