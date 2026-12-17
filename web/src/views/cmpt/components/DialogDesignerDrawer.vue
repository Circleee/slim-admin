<script setup lang="ts">
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  fetchDialogDetail,
  fetchResourceFields,
  fetchResourceOptions,
  saveDialogApi,
  type DialogFullConfig,
  type DialogSummary,
  type ResourceFieldRecord,
  type ResourceRecord
} from '@/api/cmpt'
import { fetchDictTypePage, type DictTypeRecord } from '@/api/system'
import DialogColumnsTab from './DialogColumnsTab.vue'
import DialogSearchTab from './DialogSearchTab.vue'
import { moveItem } from './lstabDesignerUtils'
import {
  buildDialogSavePayload,
  buildImportedColumns,
  cloneDialogDetail,
  createDialogColumn,
  createDialogSearchField,
  createEmptyDialogForm,
  resolveErrorText,
  resolveLabelField,
  resolveValueField,
  validateDialogForm,
  type DialogDesignerTab
} from './dialogDesignerUtils'

const emit = defineEmits<{
  saved: []
}>()

const resourceOptions = ref<ResourceRecord[]>([])
const resFields = ref<ResourceFieldRecord[]>([])
const dictOptions = ref<DictTypeRecord[]>([])

const drawerVisible = ref(false)
const activeTab = ref<DialogDesignerTab>('basic')
const saving = ref(false)
const detailLoading = ref(false)

const form = reactive<DialogFullConfig>(createEmptyDialogForm())

async function loadMetaOptions() {
  try {
    const [resources, dicts] = await Promise.all([
      fetchResourceOptions(),
      fetchDictTypePage({ pageNum: 1, pageSize: 100 })
    ])
    resourceOptions.value = resources
    dictOptions.value = dicts.records || []
  } catch (err: unknown) {
    const text = resolveErrorText(err, '加载数据资源或字典选项失败')
    if (text) ElMessage.error(text)
  }
}

async function loadResFields(resId: string) {
  if (!resId) {
    resFields.value = []
    return
  }
  try {
    resFields.value = await fetchResourceFields(resId)
  } catch (err: unknown) {
    resFields.value = []
    const text = resolveErrorText(err, '加载数据资源字段失败')
    if (text) ElMessage.error(text)
  }
}

function handleMoveColumn(index: number, delta: -1 | 1) {
  moveItem(form.displayColumns, index, delta)
}

function handleRemoveColumn(index: number) {
  form.displayColumns.splice(index, 1)
}

function handleRemoveSearchField(index: number) {
  form.searchFields.splice(index, 1)
}

async function onResourceChange(resId: string) {
  await loadResFields(resId)
  if (!resFields.value.length) return
  form.valueField = resolveValueField(resFields.value, form.valueField)
  form.labelField = resolveLabelField(resFields.value, form.labelField)
  if (!form.displayColumns.length) {
    importColumnsFromResource()
  }
}

function importColumnsFromResource() {
  if (!resFields.value.length) {
    ElMessage.warning('请先绑定数据资源')
    return
  }
  const { displayColumns, returnFields } = buildImportedColumns(
    resFields.value,
    form.valueField,
    form.labelField
  )
  form.displayColumns = displayColumns
  form.returnFields = returnFields
  ElMessage.success(`已导入 ${form.displayColumns.length} 个常用展示列`)
}

async function openCreate() {
  await loadMetaOptions()
  Object.assign(form, createEmptyDialogForm())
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
    Object.assign(form, cloneDialogDetail(detail))
    await loadResFields(detail.resId)
  } catch (err: unknown) {
    const text = resolveErrorText(err, '加载选择弹窗详情失败')
    if (text) ElMessage.error(text)
    drawerVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

async function handleSave() {
  const invalid = validateDialogForm(form)
  if (invalid) {
    ElMessage.warning(invalid)
    activeTab.value = 'basic'
    return
  }
  saving.value = true
  try {
    await saveDialogApi(buildDialogSavePayload(form))
    ElMessage.success('保存成功')
    drawerVisible.value = false
    emit('saved')
  } catch (err: unknown) {
    const text = resolveErrorText(err, '保存失败')
    if (text) ElMessage.error(text)
  } finally {
    saving.value = false
  }
}

defineExpose({ openCreate, openEdit })
</script>

<template>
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
      <DialogColumnsTab
        v-show="activeTab === 'columns'"
        :columns="form.displayColumns"
        :res-fields="resFields"
        :dict-options="dictOptions"
        @import-columns="importColumnsFromResource"
        @add-column="form.displayColumns.push(createDialogColumn())"
        @move-column="handleMoveColumn"
        @remove-column="handleRemoveColumn"
      />

      <!-- 页签 3：查询条件 -->
      <DialogSearchTab
        v-show="activeTab === 'search'"
        :search-fields="form.searchFields"
        :res-fields="resFields"
        :dict-options="dictOptions"
        @add-search-field="form.searchFields.push(createDialogSearchField())"
        @remove-search-field="handleRemoveSearchField"
      />
    </div>

    <template #footer>
      <el-button @click="drawerVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
    </template>
  </el-drawer>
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
  background: color-mix(in srgb, var(--slim-primary) 5%, var(--slim-bg-subtle));
  border: 1px solid color-mix(in srgb, var(--slim-primary) 12%, var(--slim-border));
  align-self: flex-start;
}

.pill-tab {
  border: none;
  background: transparent;
  padding: 7px 14px;
  border-radius: 7px;
  font-size: 13.5px;
  font-weight: 500;
  color: var(--slim-text-secondary);
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  transition: all 0.18s;
  font-family: inherit;
}

.pill-tab:hover {
  color: var(--slim-primary);
}

.pill-tab.active {
  background: var(--slim-bg-surface);
  color: var(--slim-primary);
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
  background: var(--slim-primary-soft);
  color: var(--slim-primary);
  text-align: center;
}

.tab-pane {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.sec-card {
  padding: 16px 18px 6px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
}

.sec-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--slim-text-primary);
  padding-left: 9px;
  border-left: 3px solid var(--slim-primary);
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
</style>
