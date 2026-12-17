<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  copyLstabApi,
  deleteLstabApi,
  fetchLstabDetail,
  fetchLstabPage,
  fetchResourceFields,
  fetchResourceOptions,
  saveLstabApi,
  type LstabFieldConfig,
  type LstabFullConfig,
  type LstabSummary,
  type ResourceFieldRecord,
  type ResourceRecord
} from '@/api/cmpt'
import {
  fetchDictTypePage,
  fetchOrgTree,
  fetchRoleList,
  type DictTypeRecord,
  type OrgTreeNode,
  type RoleRecord
} from '@/api/system'
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import { useTablePage } from '@/composables/useTablePage'
import LsTabActionsTab from './components/LsTabActionsTab.vue'
import LsTabBaseTab from './components/LsTabBaseTab.vue'
import LsTabColumnsTab from './components/LsTabColumnsTab.vue'
import LsTabFiltersTab from './components/LsTabFiltersTab.vue'
import LsTabFormTab from './components/LsTabFormTab.vue'
import LsTabHelperDialogs from './components/LsTabHelperDialogs.vue'
import LsTabQueryTab from './components/LsTabQueryTab.vue'
import LsTabRulesTab from './components/LsTabRulesTab.vue'
import { createEmptyLstabForm } from './components/lstabDesignerUtils'

const route = useRoute()
const router = useRouter()

const resourceOptions = ref<ResourceRecord[]>([])
const dictTypeOptions = ref<DictTypeRecord[]>([])
const roleOptions = ref<RoleRecord[]>([])
const orgTreeOptions = ref<OrgTreeNode[]>([])

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =
  useTablePage({
    defaultQuery: () => ({
      listName: '',
      listCode: '',
      resId: ''
    }),
    fetcher: (q) =>
      fetchLstabPage({
        listName: q.listName || undefined,
        listCode: q.listCode || undefined,
        resId: q.resId || undefined,
        pageNum: q.pageNum,
        pageSize: q.pageSize
      }),
    errorText: '加载列表模型失败'
  })

const designerVisible = ref(false)
const designerTab = ref<'base' | 'columns' | 'form' | 'query' | 'filters' | 'actions' | 'rules'>('base')
const isEdit = ref(false)
const saving = ref(false)
const detailLoading = ref(false)
const currentResFields = ref<ResourceFieldRecord[]>([])
const form = reactive<LstabFullConfig>(createEmptyLstabForm())
const helperDialogsRef = ref<InstanceType<typeof LsTabHelperDialogs> | null>(null)

const currentBoundResource = computed(() => resourceOptions.value.find((r) => r.id === form.resId) || null)
const isCurrentTableResource = computed(() =>
  Boolean(
    currentBoundResource.value &&
    currentBoundResource.value.resType === 'TABLE' &&
    !currentBoundResource.value.isView
  )
)
const formVisibleCount = computed(() => form.columns.filter((c) => c.formVisible).length)

async function loadOptions() {
  try {
    const [resList, dictPage, roles, orgTree] = await Promise.all([
      fetchResourceOptions(),
      fetchDictTypePage({ pageNum: 1, pageSize: 200 }),
      fetchRoleList().catch(() => [] as RoleRecord[]),
      fetchOrgTree().catch(() => [] as OrgTreeNode[])
    ])
    resourceOptions.value = resList
    dictTypeOptions.value = dictPage.records || []
    roleOptions.value = roles
    orgTreeOptions.value = orgTree
  } catch {
    // ignore
  }
}

async function loadBoundResourceFields(resId: string) {
  if (!resId) {
    currentResFields.value = []
    return
  }
  try {
    currentResFields.value = await fetchResourceFields(resId)
  } catch {
    currentResFields.value = []
  }
}

function openCreate() {
  isEdit.value = false
  designerTab.value = 'base'
  Object.assign(form, createEmptyLstabForm())
  currentResFields.value = []
  designerVisible.value = true
}

async function openEditById(id: string) {
  if (!id) return
  isEdit.value = true
  designerTab.value = 'base'
  Object.assign(form, createEmptyLstabForm())
  currentResFields.value = []
  designerVisible.value = true
  detailLoading.value = true
  try {
    const detail = await fetchLstabDetail(id)
    Object.assign(form, createEmptyLstabForm(), detail)
    if (!form.rules) form.rules = []
    await loadBoundResourceFields(detail.resId)
  } catch (err: unknown) {
    const httpErr = err as { message?: string; code?: number } | null
    if (httpErr?.message) ElMessage.error(httpErr.message)
    else if (httpErr?.code !== 401) ElMessage.error('加载模型配置失败')
    designerVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

async function openEdit(row: LstabSummary) {
  await openEditById(row.id)
}

async function handleResourceChange(resId: string) {
  await loadBoundResourceFields(resId)
  const hit = resourceOptions.value.find((r) => r.id === resId)
  if (hit) {
    if (!form.rowKey) {
      form.rowKey = hit.pkField || 'id'
    }
    if (hit.resType !== 'TABLE' || hit.isView) {
      form.allowWrite = false
    }
  }
}

function importAllColumnsFromResource() {
  if (!currentResFields.value.length) {
    ElMessage.warning('当前资源暂无字段，请先在资源管理中同步或解析字段')
    return
  }
  const AUDIT_OR_HIDDEN = new Set([
    'id',
    'create_by',
    'update_by',
    'create_time',
    'update_time',
    'deleted',
    'password',
    'password_hash'
  ])
  const existedNames = new Set(form.columns.map((c) => c.fieldName.toLowerCase()))
  let added = 0
  for (const rf of currentResFields.value) {
    if (existedNames.has(rf.fieldName.toLowerCase())) continue
    const lower = rf.fieldName.toLowerCase()
    const defaultFormControl =
      rf.dataType === 'BOOLEAN'
        ? 'SWITCH'
        : rf.dataType === 'NUMBER'
          ? 'NUMBER'
          : rf.dataType === 'DATE'
            ? 'DATE'
            : rf.dataType === 'DATETIME'
              ? 'DATETIME'
              : 'INPUT'
    form.columns.push({
      fieldName: rf.fieldName,
      label: rf.fieldLabel || rf.fieldName,
      visible: !rf.isPk,
      sortNo: form.columns.length + 1,
      width: rf.dataType === 'DATETIME' ? '175' : rf.dataType === 'DATE' ? '120' : '',
      minWidth: '120',
      align:
        rf.dataType === 'DATETIME' || rf.dataType === 'DATE' || rf.dataType === 'BOOLEAN' ? 'center' : 'left',
      fixed: '',
      sortable: rf.dataType === 'DATETIME' || rf.dataType === 'DATE' || rf.dataType === 'NUMBER',
      exportable: true,
      renderType:
        rf.dataType === 'DATETIME'
          ? 'DATETIME'
          : rf.dataType === 'DATE'
            ? 'DATE'
            : rf.dataType === 'NUMBER'
              ? 'NUMBER'
              : 'TEXT',
      dictType: '',
      staticOptions: '',
      formatExpr: '',
      queryOp: rf.defaultOp || 'LIKE',
      controlType: 'INPUT',
      defaultValue: '',
      placeholder: '',
      summaryType: '',
      detailVisible: !rf.isPk,
      formVisible: !rf.isPk && !AUDIT_OR_HIDDEN.has(lower),
      formRequired: false,
      formReadonly: rf.isPk,
      formControlType: defaultFormControl
    })
    added++
  }
  ElMessage.success(added > 0 ? `已追加导入 ${added} 个展示列` : '资源字段已全部在展示列中')
}

function addColumnRow() {
  form.columns.push({
    fieldName: '',
    label: '',
    visible: true,
    sortNo: form.columns.length + 1,
    width: '',
    minWidth: '120',
    align: 'left',
    fixed: '',
    sortable: false,
    exportable: true,
    renderType: 'TEXT',
    dictType: '',
    staticOptions: '',
    formatExpr: '',
    queryOp: 'LIKE',
    controlType: 'INPUT',
    defaultValue: '',
    placeholder: '',
    summaryType: '',
    detailVisible: true,
    formVisible: false,
    formRequired: false,
    formReadonly: false,
    formControlType: 'INPUT'
  })
}

function addQueryRow() {
  form.queryFields.push({
    fieldName: currentResFields.value[0]?.fieldName || '',
    label: currentResFields.value[0]?.fieldLabel || '',
    visible: true,
    sortNo: form.queryFields.length + 1,
    width: '',
    minWidth: '',
    align: 'left',
    fixed: '',
    sortable: false,
    exportable: false,
    renderType: 'TEXT',
    dictType: '',
    staticOptions: '',
    formatExpr: '',
    queryOp: 'LIKE',
    controlType: 'INPUT',
    defaultValue: '',
    placeholder: '',
    summaryType: '',
    detailVisible: true,
    formVisible: false,
    formRequired: false,
    formReadonly: false,
    formControlType: 'INPUT'
  })
}

function onQueryFieldPicked(row: LstabFieldConfig, fieldName: string) {
  const rf = currentResFields.value.find((f) => f.fieldName === fieldName)
  if (!rf) return
  row.label = rf.fieldLabel || rf.fieldName
  row.queryOp = rf.defaultOp || 'LIKE'
  row.placeholder = `请输入${row.label}`
  if (rf.dataType === 'DATE' || rf.dataType === 'DATETIME') {
    row.controlType = 'DATE_RANGE'
    row.queryOp = 'BETWEEN'
  }
}

function addFilterRow() {
  form.filters.push({
    groupName: '状态筛选',
    label: '新分组',
    conditionsJson: '[]',
    isDefault: form.filters.length === 0,
    sortNo: form.filters.length + 1,
    disabled: false
  })
}

function applyCrudPreset() {
  if (isCurrentTableResource.value) {
    form.allowWrite = true
  }
  const existingTypes = new Set(form.actions.map((a) => a.actionType))
  const presets = [
    ...(isCurrentTableResource.value
      ? [
          {
            actionCode: 'create',
            actionName: '新增',
            position: 'TOOLBAR',
            btnType: 'primary',
            icon: 'Plus',
            actionType: 'OPEN_CREATE',
            actionTarget: '',
            confirmText: '',
            permCode: '',
            sortNo: 1,
            disabled: false
          }
        ]
      : []),
    {
      actionCode: 'detail',
      actionName: '详情',
      position: 'ROW',
      btnType: 'primary',
      icon: '',
      actionType: 'OPEN_DETAIL',
      actionTarget: '',
      confirmText: '',
      permCode: '',
      sortNo: 2,
      disabled: false
    },
    ...(isCurrentTableResource.value
      ? [
          {
            actionCode: 'edit',
            actionName: '编辑',
            position: 'ROW',
            btnType: 'primary',
            icon: '',
            actionType: 'OPEN_EDIT',
            actionTarget: '',
            confirmText: '',
            permCode: '',
            sortNo: 3,
            disabled: false
          },
          {
            actionCode: 'delete',
            actionName: '删除',
            position: 'ROW',
            btnType: 'danger',
            icon: '',
            actionType: 'DELETE_ROW',
            actionTarget: '',
            confirmText: '确认删除当前记录吗？',
            permCode: '',
            sortNo: 4,
            disabled: false
          }
        ]
      : [])
  ]
  let added = 0
  for (const p of presets) {
    if (!existingTypes.has(p.actionType)) {
      form.actions.push({ ...p, sortNo: form.actions.length + 1 })
      added++
    }
  }
  if (form.operColWidth < 180) {
    form.operColWidth = 180
  }
  ElMessage.success(added > 0 ? `已补齐 ${added} 个标准操作按钮并开启单表增删改` : '标准操作按钮已齐备')
}

function addActionRow() {
  form.actions.push({
    actionCode: `act_${form.actions.length + 1}`,
    actionName: '查看',
    position: 'ROW',
    btnType: 'primary',
    icon: '',
    actionType: 'EMIT',
    actionTarget: '',
    confirmText: '',
    permCode: '',
    sortNo: form.actions.length + 1,
    disabled: false
  })
}

function addRuleRow() {
  if (!form.rules) form.rules = []
  form.rules.push({
    ruleName: `数据权限规则 ${form.rules.length + 1}`,
    roleId: '',
    priority: 10,
    ruleMode: 'ORG_SCOPE',
    dataScope: '3',
    orgColumn: 'org_id',
    userColumn: 'id',
    customOrgIds: '[]',
    conditionsJson: '[]',
    disabled: false
  })
}

async function submitForm() {
  if (!form.listName.trim() || !form.listCode.trim() || !form.resId) {
    ElMessage.warning('请完善列表名称、列表标识及绑定数据资源')
    designerTab.value = 'base'
    return
  }
  if (!form.columns.length) {
    ElMessage.warning('请至少配置一个展示列')
    designerTab.value = 'columns'
    return
  }
  form.columns.forEach((c, i) => (c.sortNo = i + 1))
  form.queryFields.forEach((q, i) => (q.sortNo = i + 1))
  form.filters.forEach((f, i) => (f.sortNo = i + 1))
  form.actions.forEach((a, i) => (a.sortNo = i + 1))

  saving.value = true
  try {
    await saveLstabApi({
      ...form,
      id: isEdit.value ? form.id : undefined
    })
    ElMessage.success('列表模型已保存')
    designerVisible.value = false
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  } finally {
    saving.value = false
  }
}

function openPreview(row: LstabSummary) {
  const target = router.resolve({
    name: 'LsTabStandalonePreview',
    params: { code: row.listCode }
  })
  window.open(target.href, '_blank', 'noopener')
}

async function handleCopyRoute(row: LstabSummary) {
  const path = `/table?key=${encodeURIComponent(row.listCode)}`
  try {
    await navigator.clipboard.writeText(path)
    ElMessage.success(`已复制路由：${path}（可在菜单管理中直接关联）`)
  } catch {
    ElMessage.info(`通用列表路由地址：${path}`)
  }
}

async function handleCopyModel(row: LstabSummary) {
  try {
    await copyLstabApi(row.id)
    ElMessage.success('列表模型复制成功')
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '复制失败')
  }
}

let optionsLoadedPromise: Promise<void> | null = null

async function ensureOptionsLoaded() {
  if (!optionsLoadedPromise) {
    optionsLoadedPromise = loadOptions()
  }
  await optionsLoadedPromise
}

async function handleRouteEditQuery(rawEditId: unknown) {
  const editId = typeof rawEditId === 'string' ? rawEditId.trim() : ''
  if (!editId) return
  await ensureOptionsLoaded()
  await openEditById(editId)
  const restQuery = { ...route.query }
  delete restQuery.editId
  void router.replace({ path: route.path, query: restQuery })
}

watch(
  () => route.query.editId,
  (val) => {
    void handleRouteEditQuery(val)
  }
)

onMounted(async () => {
  await ensureOptionsLoaded()
  await handleRouteEditQuery(route.query.editId)
})
</script>

<template>
  <SlimPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="列表模型"
    :total="total"
    show-pager
    @page-change="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.listName"
        placeholder="列表名称..."
        clearable
        style="width: 180px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.listCode"
        placeholder="列表标识..."
        clearable
        style="width: 180px"
        @keyup.enter="handleSearch"
      />
      <el-select
        v-model="query.resId"
        placeholder="绑定资源"
        clearable
        style="width: 210px"
        @change="handleSearch"
      >
        <el-option
          v-for="r in resourceOptions"
          :key="r.id"
          :label="`${r.resName} (${r.resType})`"
          :value="r.id"
        />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button v-perm="'cmpt:lstab:add'" type="primary" @click="openCreate">+ 新增列表模型</el-button>
    </template>

    <el-table v-loading="loading" :data="list" height="100%" stripe style="width: 100%">
      <el-table-column prop="listName" label="列表名称" min-width="220">
        <template #default="{ row }">
          <strong>{{ row.listName }}</strong>
          <el-tag v-if="row.builtin" type="primary" effect="plain" style="margin-left: 6px">内置</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="listCode" label="列表标识" min-width="175">
        <template #default="{ row }">
          <span class="slim-mono">{{ row.listCode }}</span>
        </template>
      </el-table-column>
      <el-table-column label="绑定资源" min-width="200" show-overflow-tooltip>
        <template #default="{ row }">
          <el-tag
            :type="row.resType === 'SQL' ? 'warning' : 'primary'"
            effect="light"
            style="margin-right: 6px"
          >
            {{ row.resType === 'SQL' ? 'SQL' : '数据表' }}
          </el-tag>
          <span>{{ row.resName }}</span>
        </template>
      </el-table-column>
      <el-table-column label="特性" width="215">
        <template #default="{ row }">
          <div class="cap-tags">
            <el-tag v-if="row.showSearch" type="info" effect="light">查询</el-tag>
            <el-tag v-if="row.enableExport" type="success" effect="light">导出</el-tag>
            <el-tag v-if="row.allowWrite" type="primary" effect="light">增改</el-tag>
            <el-tag v-if="row.showSummary" type="warning" effect="light">合计</el-tag>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="85" align="center">
        <template #default="{ row }">
          <el-tag :type="row.disabled ? 'danger' : 'success'" effect="light">
            {{ row.disabled ? '停用' : '启用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" width="165">
        <template #default="{ row }">
          <span class="slim-mono">{{ row.createTime }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="310" fixed="right">
        <template #default="{ row }">
          <el-button link type="success" @click="openPreview(row)">预览</el-button>
          <el-button v-perm="'cmpt:lstab:edit'" link type="primary" @click="openEdit(row)">配置</el-button>
          <el-button link type="primary" @click="handleCopyRoute(row)">复制路由</el-button>
          <el-button v-perm="'cmpt:lstab:add'" link type="primary" @click="handleCopyModel(row)">
            复制
          </el-button>
          <el-button
            v-if="!row.builtin"
            v-perm="'cmpt:lstab:delete'"
            link
            type="danger"
            @click="confirmDelete(row.listName, () => deleteLstabApi(row.id))"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <template #extra>
      <el-drawer
        v-model="designerVisible"
        :title="isEdit ? `配置列表模型 · ${form.listName}` : '新增列表模型'"
        size="min(1180px, 92vw)"
        class="lstab-designer-drawer"
      >
        <el-tabs v-model="designerTab" v-loading="detailLoading" class="designer-tabs">
          <el-tab-pane name="base">
            <template #label>
              <span class="tab-label-item">基本参数</span>
            </template>
            <LsTabBaseTab
              :form="form"
              :resource-options="resourceOptions"
              :current-res-fields="currentResFields"
              @resource-change="handleResourceChange"
              @import-columns="importAllColumnsFromResource"
            />
          </el-tab-pane>

          <el-tab-pane name="columns">
            <template #label>
              <span class="tab-label-item">
                展示列
                <span class="tab-count">{{ form.columns.length }}</span>
              </span>
            </template>
            <LsTabColumnsTab
              :columns="form.columns"
              :current-res-fields="currentResFields"
              :dict-type-options="dictTypeOptions"
              @import-columns="importAllColumnsFromResource"
              @add-column="addColumnRow"
              @edit-static-options="(row) => helperDialogsRef?.openStaticOptions(row)"
            />
          </el-tab-pane>

          <el-tab-pane name="form">
            <template #label>
              <span class="tab-label-item">
                表单与详情
                <span class="tab-count">{{ formVisibleCount }}</span>
              </span>
            </template>
            <LsTabFormTab
              :columns="form.columns"
              :allow-write="form.allowWrite"
              :is-table-resource="isCurrentTableResource"
              @apply-crud-preset="applyCrudPreset"
            />
          </el-tab-pane>

          <el-tab-pane name="query">
            <template #label>
              <span class="tab-label-item">
                查询条件
                <span class="tab-count">{{ form.queryFields.length }}</span>
              </span>
            </template>
            <LsTabQueryTab
              :query-fields="form.queryFields"
              :current-res-fields="currentResFields"
              :dict-type-options="dictTypeOptions"
              @add-query="addQueryRow"
              @field-picked="onQueryFieldPicked"
              @edit-static-options="(row) => helperDialogsRef?.openStaticOptions(row)"
            />
          </el-tab-pane>

          <el-tab-pane name="filters">
            <template #label>
              <span class="tab-label-item">
                快捷筛选
                <span class="tab-count">{{ form.filters.length }}</span>
              </span>
            </template>
            <LsTabFiltersTab
              :filters="form.filters"
              @add-filter="addFilterRow"
              @edit-conditions="(row) => helperDialogsRef?.openFilterConds(row)"
            />
          </el-tab-pane>

          <el-tab-pane name="actions">
            <template #label>
              <span class="tab-label-item">
                操作按钮
                <span class="tab-count">{{ form.actions.length }}</span>
              </span>
            </template>
            <LsTabActionsTab
              :actions="form.actions"
              @add-action="addActionRow"
              @apply-crud-preset="applyCrudPreset"
            />
          </el-tab-pane>

          <el-tab-pane name="rules">
            <template #label>
              <span class="tab-label-item">
                数据权限
                <span class="tab-count">{{ (form.rules || []).length }}</span>
              </span>
            </template>
            <LsTabRulesTab
              :rules="form.rules || []"
              :has-model-id="Boolean(form.id)"
              :role-options="roleOptions"
              :current-res-fields="currentResFields"
              @add-rule="addRuleRow"
              @simulate="helperDialogsRef?.openSimulate(form.id)"
              @edit-rule-orgs="(row) => helperDialogsRef?.openRuleOrgs(row)"
              @edit-rule-conditions="(row) => helperDialogsRef?.openRuleConds(row)"
            />
          </el-tab-pane>
        </el-tabs>

        <template #footer>
          <el-button @click="designerVisible = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
        </template>
      </el-drawer>

      <LsTabHelperDialogs
        ref="helperDialogsRef"
        :current-res-fields="currentResFields"
        :org-tree-options="orgTreeOptions"
        :columns="form.columns"
      />
    </template>
  </SlimPageShell>
</template>

<style lang="scss" scoped>
.cap-tags {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.designer-tabs :deep(.el-tabs__header) {
  margin-bottom: 16px;
  padding: 5px;
  border-radius: calc(var(--slim-radius) + 2px);
  background: color-mix(in srgb, var(--slim-primary) 5%, var(--slim-bg-subtle));
  border: 1px solid color-mix(in srgb, var(--slim-primary) 12%, var(--slim-border));
}
.designer-tabs :deep(.el-tabs__nav-wrap::after),
.designer-tabs :deep(.el-tabs__active-bar) {
  display: none;
}
.designer-tabs :deep(.el-tabs__item) {
  height: 36px;
  padding: 0 16px !important;
  border-radius: var(--slim-radius);
  font-weight: 500;
  color: var(--slim-text-secondary);
  transition: all 0.16s ease;
}
.designer-tabs :deep(.el-tabs__item:hover) {
  color: var(--slim-primary);
}
.designer-tabs :deep(.el-tabs__item.is-active) {
  background: var(--slim-bg-surface);
  color: var(--slim-primary);
  font-weight: 600;
  box-shadow: 0 2px 6px rgba(15, 23, 42, 0.08);
}
.tab-label-item {
  display: inline-flex;
  align-items: center;
  gap: 7px;
}
.tab-count {
  min-width: 20px;
  height: 19px;
  padding: 0 6px;
  border-radius: 99px;
  background: color-mix(in srgb, var(--slim-primary) 12%, transparent);
  color: var(--slim-primary);
  font-size: 11.5px;
  line-height: 19px;
  text-align: center;
  font-family: Consolas, monospace;
}
</style>
