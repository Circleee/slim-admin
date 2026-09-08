<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  deleteDialogApi,
  fetchDialogDetail,
  fetchDialogPage,
  fetchResourceFields,
  fetchResourceOptions,
  saveDialogApi,
  type DialogColumnItem,
  type DialogFullConfig,
  type DialogSearchItem,
  type DialogSummary,
  type ResourceFieldRecord,
  type ResourceRecord
} from '@/api/cmpt'
import { fetchDictTypePage, type DictTypeRecord } from '@/api/system'
import FaPageShell from '@/components/common/FaPageShell.vue'
import FaDialogPicker, { type DialogConfirmPayload } from '@/components/common/FaDialogPicker.vue'
import { useTablePage } from '@/composables/useTablePage'

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =
  useTablePage<DialogSummary, { dialogName: string; dialogCode: string; selectionMode: string }>({
    defaultQuery: () => ({ dialogName: '', dialogCode: '', selectionMode: '' }),
    fetcher: (q) => fetchDialogPage(q),
    errorText: '加载选择弹窗列表失败'
  })

const resourceOptions = ref<ResourceRecord[]>([])
const resFields = ref<ResourceFieldRecord[]>([])
const dictOptions = ref<DictTypeRecord[]>([])

// 配置抽屉
const drawerVisible = ref(false)
const activeTab = ref<'basic' | 'columns' | 'search'>('basic')
const saving = ref(false)
const detailLoading = ref(false)

const form = reactive<DialogFullConfig>({
  id: '',
  dialogCode: '',
  dialogName: '',
  resId: '',
  selectionMode: 'SINGLE',
  valueField: 'id',
  labelField: 'name',
  returnFields: [],
  displayColumns: [],
  searchFields: [],
  dialogWidth: '860px',
  pageSize: 10,
  disabled: false,
  remark: ''
})

// 实时测试弹窗
const testDialogVisible = ref(false)
const testTarget = ref<DialogSummary | null>(null)
const testValue = ref<string | string[]>('')
const testResult = ref<DialogConfirmPayload | null>(null)

async function loadMetaOptions() {
  try {
    const [resources, dicts] = await Promise.all([
      fetchResourceOptions(),
      fetchDictTypePage({ pageNum: 1, pageSize: 100 })
    ])
    resourceOptions.value = resources
    dictOptions.value = dicts.records || []
  } catch {
    // 忽略元数据加载异常
  }
}

async function loadResFields(resId: string) {
  if (!resId) {
    resFields.value = []
    return
  }
  try {
    resFields.value = await fetchResourceFields(resId)
  } catch {
    resFields.value = []
  }
}

async function onResourceChange(resId: string) {
  await loadResFields(resId)
  if (!resFields.value.length) return
  if (!form.valueField || !resFields.value.some((f) => f.fieldName === form.valueField)) {
    const pk = resFields.value.find((f) => f.isPk) || resFields.value[0]
    form.valueField = pk.fieldName
  }
  if (!form.labelField || !resFields.value.some((f) => f.fieldName === form.labelField)) {
    const lbl =
      resFields.value.find((f) => /name|title|label/i.test(f.fieldName)) ||
      resFields.value[1] ||
      resFields.value[0]
    form.labelField = lbl.fieldName
  }
  if (!form.displayColumns.length) {
    importColumnsFromResource()
  }
}

function importColumnsFromResource() {
  if (!resFields.value.length) {
    ElMessage.warning('请先绑定数据资源')
    return
  }
  const ignore = new Set(['id', 'deleted', 'password', 'update_by', 'update_time'])
  const picked = resFields.value.filter((f) => !ignore.has(f.fieldName.toLowerCase())).slice(0, 6)
  form.displayColumns = picked.map((f) => ({
    fieldName: f.fieldName,
    label: f.fieldLabel || f.fieldName,
    width: '',
    minWidth: '130',
    dictType: ''
  }))
  form.returnFields = Array.from(
    new Set([form.valueField, form.labelField, ...picked.map((f) => f.fieldName)])
  )
  ElMessage.success(`已导入 ${form.displayColumns.length} 个常用展示列`)
}

function addColumn() {
  const col: DialogColumnItem = { fieldName: '', label: '', width: '', minWidth: '120', dictType: '' }
  form.displayColumns.push(col)
}

function moveColumn(idx: number, delta: number) {
  const next = idx + delta
  if (next < 0 || next >= form.displayColumns.length) return
  const arr = [...form.displayColumns]
  const [item] = arr.splice(idx, 1)
  arr.splice(next, 0, item)
  form.displayColumns = arr
}

function addSearchField() {
  const item: DialogSearchItem = {
    fieldName: '',
    label: '',
    queryOp: 'LIKE',
    controlType: 'INPUT',
    dictType: '',
    placeholder: ''
  }
  form.searchFields.push(item)
}

function onColFieldPick(col: DialogColumnItem) {
  const hit = resFields.value.find((f) => f.fieldName === col.fieldName)
  if (hit && !col.label) {
    col.label = hit.fieldLabel || hit.fieldName
  }
}

function onSearchFieldPick(sf: DialogSearchItem) {
  const hit = resFields.value.find((f) => f.fieldName === sf.fieldName)
  if (hit && !sf.label) {
    sf.label = hit.fieldLabel || hit.fieldName
    sf.placeholder = `请输入${sf.label}`
  }
}

async function openCreate() {
  await loadMetaOptions()
  Object.assign(form, {
    id: '',
    dialogCode: '',
    dialogName: '',
    resId: '',
    selectionMode: 'SINGLE',
    valueField: 'id',
    labelField: '',
    returnFields: [],
    displayColumns: [],
    searchFields: [],
    dialogWidth: '860px',
    pageSize: 10,
    disabled: false,
    remark: ''
  })
  resFields.value = []
  activeTab.value = 'basic'
  drawerVisible.value = true
}

async function openEdit(row: DialogSummary) {
  await loadMetaOptions()
  drawerVisible.value = true
  detailLoading.value = true
  activeTab.value = 'basic'
  try {
    const detail = await fetchDialogDetail(row.id)
    Object.assign(form, {
      ...detail,
      returnFields: [...(detail.returnFields || [])],
      displayColumns: (detail.displayColumns || []).map((c) => ({ ...c })),
      searchFields: (detail.searchFields || []).map((s) => ({ ...s }))
    })
    await loadResFields(detail.resId)
  } catch (err: any) {
    if (err?.message) ElMessage.error(err.message)
    else if (err?.code !== 401) ElMessage.error('加载选择弹窗详情失败')
    drawerVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

async function handleSave() {
  if (!form.dialogName.trim() || !form.dialogCode.trim() || !form.resId) {
    ElMessage.warning('请完善弹窗名称、弹窗标识和绑定的数据资源')
    activeTab.value = 'basic'
    return
  }
  if (!form.valueField.trim() || !form.labelField.trim()) {
    ElMessage.warning('请指定键值字段与显示名字段')
    activeTab.value = 'basic'
    return
  }
  saving.value = true
  try {
    await saveDialogApi({
      ...form,
      displayColumns: form.displayColumns.filter((c) => c.fieldName && c.fieldName.trim()),
      searchFields: form.searchFields.filter((s) => s.fieldName && s.fieldName.trim())
    })
    ElMessage.success('保存成功')
    drawerVisible.value = false
    await loadTable()
  } catch (err: any) {
    if (err?.message) ElMessage.error(err.message)
    else if (err?.code !== 401) ElMessage.error('保存失败')
  } finally {
    saving.value = false
  }
}

function openTestDialog(row: DialogSummary) {
  testTarget.value = row
  testValue.value = row.selectionMode === 'MULTIPLE' ? [] : ''
  testResult.value = null
  testDialogVisible.value = true
}

onMounted(loadMetaOptions)
</script>

<template>
  <FaPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="自定义选择弹窗"
    :total="total"
    show-pager
    @page-change="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.dialogName"
        placeholder="弹窗名称..."
        clearable
        style="width: 190px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.dialogCode"
        placeholder="弹窗标识..."
        clearable
        style="width: 190px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.selectionMode" placeholder="选择模式" clearable style="width: 130px">
        <el-option label="单选" value="SINGLE" />
        <el-option label="多选" value="MULTIPLE" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button v-perm="'cmpt:dialog:add'" type="primary" @click="openCreate">+ 新增选择弹窗</el-button>
    </template>

    <el-table v-loading="loading" :data="list" height="100%" style="width: 100%" stripe>
      <el-table-column prop="dialogName" label="弹窗名称" min-width="180" show-overflow-tooltip />
      <el-table-column prop="dialogCode" label="弹窗标识" min-width="170" show-overflow-tooltip>
        <template #default="{ row }">
          <span class="fa-mono">{{ row.dialogCode }}</span>
        </template>
      </el-table-column>
      <el-table-column label="关联数据资源" min-width="170" show-overflow-tooltip>
        <template #default="{ row }">
          <el-tag :type="row.resType === 'SQL' ? 'warning' : 'info'" effect="light" style="margin-right: 6px">
            {{ row.resType === 'SQL' ? 'SQL' : '表' }}
          </el-tag>
          <span>{{ row.resName }}</span>
        </template>
      </el-table-column>
      <el-table-column label="选择模式" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="row.selectionMode === 'MULTIPLE' ? 'primary' : 'success'" effect="light">
            {{ row.selectionMode === 'MULTIPLE' ? '多选' : '单选' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="键值 / 显示字段" width="170">
        <template #default="{ row }">
          <span class="fa-mono">{{ row.valueField }} / {{ row.labelField }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="row.disabled ? 'danger' : 'success'" effect="light">
            {{ row.disabled ? '停用' : '启用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="说明" min-width="180" show-overflow-tooltip />
      <el-table-column label="操作" width="190" fixed="right">
        <template #default="{ row }">
          <el-button link type="success" :disabled="row.disabled" @click="openTestDialog(row)">
            测试弹窗
          </el-button>
          <el-button v-perm="'cmpt:dialog:edit'" link type="primary" @click="openEdit(row)">配置</el-button>
          <el-button
            v-perm="'cmpt:dialog:delete'"
            link
            type="danger"
            @click="confirmDelete(row.dialogName, () => deleteDialogApi(row.id))"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <template #extra>
      <!-- 选择弹窗设计抽屉 -->
      <el-drawer
        v-model="drawerVisible"
        :title="form.id ? `配置选择弹窗 · ${form.dialogName}` : '新增选择弹窗'"
        size="960px"
        append-to-body
        destroy-on-close
      >
        <div v-loading="detailLoading" class="dlg-designer">
          <div class="pill-tabs">
            <button
              type="button"
              class="pill-tab"
              :class="{ active: activeTab === 'basic' }"
              @click="activeTab = 'basic'"
            >
              基本参数
            </button>
            <button
              type="button"
              class="pill-tab"
              :class="{ active: activeTab === 'columns' }"
              @click="activeTab = 'columns'"
            >
              展示列
              <span class="tab-badge">{{ form.displayColumns.length }}</span>
            </button>
            <button
              type="button"
              class="pill-tab"
              :class="{ active: activeTab === 'search' }"
              @click="activeTab = 'search'"
            >
              查询条件
              <span class="tab-badge">{{ form.searchFields.length }}</span>
            </button>
          </div>

          <!-- 页签 1：基本参数 -->
          <div v-show="activeTab === 'basic'" class="tab-pane">
            <div class="sec-card">
              <div class="sec-title">基础标识与数据源绑定</div>
              <el-form label-position="top">
                <div class="grid-2">
                  <el-form-item label="弹窗名称" required>
                    <el-input v-model="form.dialogName" placeholder="如：人员选择器（单选）" />
                  </el-form-item>
                  <el-form-item label="弹窗标识" required>
                    <el-input v-model="form.dialogCode" placeholder="如：picker:user" />
                  </el-form-item>
                </div>
                <div class="grid-2">
                  <el-form-item label="绑定数据资源" required>
                    <el-select
                      v-model="form.resId"
                      filterable
                      placeholder="请选择数据表或 SQL 脚本"
                      style="width: 100%"
                      @change="onResourceChange"
                    >
                      <el-option
                        v-for="r in resourceOptions"
                        :key="r.id"
                        :label="`[${r.resType === 'SQL' ? 'SQL' : '表'}] ${r.resName} (${r.resCode})`"
                        :value="r.id"
                      />
                    </el-select>
                  </el-form-item>
                  <el-form-item label="选择模式">
                    <el-radio-group v-model="form.selectionMode">
                      <el-radio-button value="SINGLE">单选模式</el-radio-button>
                      <el-radio-button value="MULTIPLE">多选模式</el-radio-button>
                    </el-radio-group>
                  </el-form-item>
                </div>
              </el-form>
            </div>

            <div class="sec-card">
              <div class="sec-title">字段映射与窗口规格</div>
              <el-form label-position="top">
                <div class="grid-2">
                  <el-form-item label="键值字段（绑定值）" required>
                    <el-select
                      v-model="form.valueField"
                      filterable
                      allow-create
                      placeholder="如：id"
                      style="width: 100%"
                    >
                      <el-option
                        v-for="f in resFields"
                        :key="f.fieldName"
                        :label="`${f.fieldName}（${f.fieldLabel || f.fieldName}）`"
                        :value="f.fieldName"
                      />
                    </el-select>
                  </el-form-item>
                  <el-form-item label="显示名字段（输入框回显）" required>
                    <el-select
                      v-model="form.labelField"
                      filterable
                      allow-create
                      placeholder="如：real_name"
                      style="width: 100%"
                    >
                      <el-option
                        v-for="f in resFields"
                        :key="f.fieldName"
                        :label="`${f.fieldName}（${f.fieldLabel || f.fieldName}）`"
                        :value="f.fieldName"
                      />
                    </el-select>
                  </el-form-item>
                </div>
                <el-form-item label="附加返回字段（选中回调中返回的行字段）">
                  <el-select
                    v-model="form.returnFields"
                    multiple
                    filterable
                    clearable
                    placeholder="可多选字段"
                    style="width: 100%"
                  >
                    <el-option
                      v-for="f in resFields"
                      :key="f.fieldName"
                      :label="`${f.fieldName}（${f.fieldLabel || f.fieldName}）`"
                      :value="f.fieldName"
                    />
                  </el-select>
                </el-form-item>
                <div class="grid-3">
                  <el-form-item label="弹窗宽度">
                    <el-input v-model="form.dialogWidth" placeholder="如：860px" />
                  </el-form-item>
                  <el-form-item label="每页条数">
                    <el-input-number v-model="form.pageSize" :min="5" :max="100" style="width: 100%" />
                  </el-form-item>
                  <el-form-item label="是否停用">
                    <el-switch v-model="form.disabled" />
                  </el-form-item>
                </div>
                <el-form-item label="说明">
                  <el-input
                    v-model="form.remark"
                    type="textarea"
                    :rows="2"
                    placeholder="描述该选择弹窗的适用场景"
                  />
                </el-form-item>
              </el-form>
            </div>
          </div>

          <!-- 页签 2：展示列 -->
          <div v-show="activeTab === 'columns'" class="tab-pane">
            <div class="pane-toolbar">
              <span class="pane-tip">配置弹窗内数据表格展示的列，可绑定字典自动翻译为标签。</span>
              <div class="pane-actions">
                <el-button @click="importColumnsFromResource">从资源导入常用列</el-button>
                <el-button type="primary" @click="addColumn">+ 新增展示列</el-button>
              </div>
            </div>
            <el-table :data="form.displayColumns" border stripe style="width: 100%">
              <el-table-column label="字段名" width="180">
                <template #default="{ row }">
                  <el-select
                    v-model="row.fieldName"
                    filterable
                    allow-create
                    placeholder="选择字段"
                    style="width: 100%"
                    @change="onColFieldPick(row)"
                  >
                    <el-option
                      v-for="f in resFields"
                      :key="f.fieldName"
                      :label="f.fieldName"
                      :value="f.fieldName"
                    />
                  </el-select>
                </template>
              </el-table-column>
              <el-table-column label="列标题" width="150">
                <template #default="{ row }">
                  <el-input v-model="row.label" placeholder="列标题" />
                </template>
              </el-table-column>
              <el-table-column label="固定宽" width="105">
                <template #default="{ row }">
                  <el-input v-model="row.width" placeholder="如 120" />
                </template>
              </el-table-column>
              <el-table-column label="最小宽" width="105">
                <template #default="{ row }">
                  <el-input v-model="row.minWidth" placeholder="如 150" />
                </template>
              </el-table-column>
              <el-table-column label="绑定字典（可选）" min-width="170">
                <template #default="{ row }">
                  <el-select
                    v-model="row.dictType"
                    clearable
                    filterable
                    placeholder="不绑定"
                    style="width: 100%"
                  >
                    <el-option
                      v-for="d in dictOptions"
                      :key="d.dictType"
                      :label="`${d.dictName} (${d.dictType})`"
                      :value="d.dictType"
                    />
                  </el-select>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="135" fixed="right">
                <template #default="{ $index }">
                  <el-button link type="primary" :disabled="$index === 0" @click="moveColumn($index, -1)">
                    上移
                  </el-button>
                  <el-button
                    link
                    type="primary"
                    :disabled="$index === form.displayColumns.length - 1"
                    @click="moveColumn($index, 1)"
                  >
                    下移
                  </el-button>
                  <el-button link type="danger" @click="form.displayColumns.splice($index, 1)">
                    删除
                  </el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>

          <!-- 页签 3：查询条件 -->
          <div v-show="activeTab === 'search'" class="tab-pane">
            <div class="pane-toolbar">
              <span class="pane-tip">配置弹窗顶部的快捷筛选条件，支持模糊搜索与字典下拉。</span>
              <el-button type="primary" @click="addSearchField">+ 新增查询条件</el-button>
            </div>
            <el-table :data="form.searchFields" border stripe style="width: 100%">
              <el-table-column label="字段名" width="165">
                <template #default="{ row }">
                  <el-select
                    v-model="row.fieldName"
                    filterable
                    allow-create
                    placeholder="选择字段"
                    style="width: 100%"
                    @change="onSearchFieldPick(row)"
                  >
                    <el-option
                      v-for="f in resFields"
                      :key="f.fieldName"
                      :label="f.fieldName"
                      :value="f.fieldName"
                    />
                  </el-select>
                </template>
              </el-table-column>
              <el-table-column label="标签" width="130">
                <template #default="{ row }">
                  <el-input v-model="row.label" placeholder="如：姓名" />
                </template>
              </el-table-column>
              <el-table-column label="匹配方式" width="110">
                <template #default="{ row }">
                  <el-select v-model="row.queryOp" style="width: 100%">
                    <el-option label="模糊" value="LIKE" />
                    <el-option label="精确" value="EQ" />
                  </el-select>
                </template>
              </el-table-column>
              <el-table-column label="控件类型" width="130">
                <template #default="{ row }">
                  <el-select v-model="row.controlType" style="width: 100%">
                    <el-option label="文本框" value="INPUT" />
                    <el-option label="字典下拉" value="DICT_SELECT" />
                  </el-select>
                </template>
              </el-table-column>
              <el-table-column label="字典类型" min-width="160">
                <template #default="{ row }">
                  <el-select
                    v-model="row.dictType"
                    clearable
                    filterable
                    :disabled="row.controlType !== 'DICT_SELECT'"
                    placeholder="仅字典下拉可用"
                    style="width: 100%"
                  >
                    <el-option
                      v-for="d in dictOptions"
                      :key="d.dictType"
                      :label="d.dictName"
                      :value="d.dictType"
                    />
                  </el-select>
                </template>
              </el-table-column>
              <el-table-column label="占位提示" min-width="140">
                <template #default="{ row }">
                  <el-input v-model="row.placeholder" placeholder="占位文字" />
                </template>
              </el-table-column>
              <el-table-column label="操作" width="76" fixed="right">
                <template #default="{ $index }">
                  <el-button link type="danger" @click="form.searchFields.splice($index, 1)">删除</el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </div>

        <template #footer>
          <el-button @click="drawerVisible = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
        </template>
      </el-drawer>

      <!-- 实时测试弹窗 -->
      <el-dialog
        v-model="testDialogVisible"
        :title="`测试选择弹窗 · ${testTarget?.dialogName || ''}`"
        width="560px"
        append-to-body
        destroy-on-close
      >
        <div v-if="testTarget" class="test-box">
          <div class="test-label">点击下方选择器体验实际业务表单中的弹窗效果：</div>
          <FaDialogPicker
            v-model="testValue"
            :code="testTarget.dialogCode"
            :placeholder="`点击选择${testTarget.dialogName}`"
            @confirm="(p) => (testResult = p)"
          />
          <div class="test-kv">
            <span class="test-k">当前绑定值：</span>
            <code class="fa-mono">{{ JSON.stringify(testValue) }}</code>
          </div>
          <div v-if="testResult" class="test-json-wrap">
            <div class="test-label">回调返回数据（共 {{ testResult.rows.length }} 条）：</div>
            <pre class="test-pre">{{ JSON.stringify(testResult, null, 2) }}</pre>
          </div>
        </div>
        <template #footer>
          <el-button @click="testDialogVisible = false">关闭</el-button>
        </template>
      </el-dialog>
    </template>
  </FaPageShell>
</template>

<style lang="scss" scoped>
.dlg-designer {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.pill-tabs {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px;
  border-radius: 10px;
  background: color-mix(in srgb, var(--fa-primary) 5%, var(--fa-bg-subtle));
  border: 1px solid color-mix(in srgb, var(--fa-primary) 12%, var(--fa-border));
  align-self: flex-start;
}

.pill-tab {
  border: none;
  background: transparent;
  padding: 7px 14px;
  border-radius: 7px;
  font-size: 13.5px;
  font-weight: 500;
  color: var(--fa-text-secondary);
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  transition: all 0.18s;
  font-family: inherit;
}

.pill-tab:hover {
  color: var(--fa-primary);
}

.pill-tab.active {
  background: var(--fa-bg-surface);
  color: var(--fa-primary);
  font-weight: 600;
  box-shadow: 0 2px 6px rgba(15, 23, 42, 0.08);
}

.tab-badge {
  padding: 0 6px;
  min-width: 18px;
  height: 18px;
  line-height: 18px;
  border-radius: 99px;
  font-size: 11.5px;
  background: var(--fa-primary-soft);
  color: var(--fa-primary);
  text-align: center;
}

.tab-pane {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.sec-card {
  padding: 16px 18px 6px;
  border-radius: var(--fa-radius);
  background: var(--fa-bg-subtle);
  border: 1px solid var(--fa-border);
}

.sec-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--fa-text-primary);
  padding-left: 9px;
  border-left: 3px solid var(--fa-primary);
  margin-bottom: 14px;
}

.grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}

.grid-3 {
  display: grid;
  grid-template-columns: 1fr 1fr 1fr;
  gap: 14px;
}

.pane-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 14px;
  border-radius: var(--fa-radius);
  border: 1px solid color-mix(in srgb, var(--fa-primary) 16%, var(--fa-border));
  border-left: 3px solid var(--fa-primary);
  background: linear-gradient(
    90deg,
    color-mix(in srgb, var(--fa-primary) 6%, var(--fa-bg-surface)),
    var(--fa-bg-subtle)
  );
}

.pane-tip {
  font-size: 13px;
  color: var(--fa-text-secondary);
}

.pane-actions {
  display: flex;
  gap: 8px;
}

.test-box {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.test-label {
  font-size: 13.5px;
  color: var(--fa-text-secondary);
}

.test-kv {
  padding: 10px 12px;
  border-radius: var(--fa-radius);
  background: var(--fa-bg-subtle);
  border: 1px solid var(--fa-border);
  font-size: 13px;
}

.test-k {
  color: var(--fa-text-muted);
  margin-right: 6px;
}

.test-pre {
  margin: 6px 0 0;
  padding: 10px 12px;
  max-height: 220px;
  overflow: auto;
  border-radius: var(--fa-radius);
  background: var(--fa-bg-subtle);
  border: 1px solid var(--fa-border);
  font-size: 12px;
  line-height: 1.5;
}
</style>
