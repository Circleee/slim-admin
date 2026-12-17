<script setup lang="ts">
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchDatasourceOptions, fetchDbTables, type DatasourceOption, type DbTableItem } from '@/api/cmpt'
import {
  fetchDictTableColumnsApi,
  saveDictTypeApi,
  updateDictTypeApi,
  type DictTypeRecord
} from '@/api/system'
import { useDictStore } from '@/stores/dict'

const emit = defineEmits<{
  saved: []
}>()

const dictStore = useDictStore()

const visible = ref(false)
const isEdit = ref(false)
const saving = ref(false)
const dsOptions = ref<DatasourceOption[]>([])
const tableOptions = ref<DbTableItem[]>([])
const tableColumns = ref<string[]>([])
const tablesLoading = ref(false)
const colsLoading = ref(false)

const form = reactive({
  id: '',
  dictName: '',
  dictType: '',
  sourceType: 'STATIC',
  isTree: false,
  dsId: 'DEFAULT',
  tableName: '',
  valueCol: '',
  labelCol: '',
  parentCol: '',
  sortCol: '',
  filterDeleted: true,
  disabled: false,
  remark: ''
})

async function ensureDsOptions() {
  if (dsOptions.value.length) return
  try {
    dsOptions.value = await fetchDatasourceOptions()
  } catch {
    dsOptions.value = [
      {
        id: 'DEFAULT',
        dsCode: 'default',
        dsName: '系统默认数据源',
        dbType: 'POSTGRESQL',
        schemaName: '',
        isDefault: true
      }
    ]
  }
}

async function loadTablesForDs(dsId: string) {
  if (!dsId) return
  tablesLoading.value = true
  try {
    tableOptions.value = await fetchDbTables({ dsId, includeViews: true })
  } catch {
    tableOptions.value = []
  } finally {
    tablesLoading.value = false
  }
}

async function loadColumnsForTable(dsId: string, tableName: string) {
  if (!dsId || !tableName) {
    tableColumns.value = []
    return
  }
  colsLoading.value = true
  try {
    tableColumns.value = await fetchDictTableColumnsApi(dsId, tableName)
  } catch {
    tableColumns.value = []
  } finally {
    colsLoading.value = false
  }
}

async function onSourceTypeChange(val: string | number | boolean | undefined) {
  if (val === 'TABLE') {
    await ensureDsOptions()
    await loadTablesForDs(form.dsId || 'DEFAULT')
    if (form.tableName) {
      await loadColumnsForTable(form.dsId || 'DEFAULT', form.tableName)
    }
  }
}

async function onDsChange(dsId: string) {
  form.tableName = ''
  form.valueCol = ''
  form.labelCol = ''
  form.parentCol = ''
  form.sortCol = ''
  tableColumns.value = []
  await loadTablesForDs(dsId)
}

async function onTableChange(tableName: string) {
  form.valueCol = ''
  form.labelCol = ''
  form.parentCol = ''
  form.sortCol = ''
  await loadColumnsForTable(form.dsId || 'DEFAULT', tableName)
  if (tableColumns.value.includes('id')) {
    form.valueCol = 'id'
  }
  const guessedLabel = tableColumns.value.find(
    (c) => c.endsWith('_name') || c === 'name' || c === 'title' || c === 'label'
  )
  if (guessedLabel) {
    form.labelCol = guessedLabel
  }
  if (tableColumns.value.includes('parent_id')) {
    form.parentCol = 'parent_id'
  } else if (tableColumns.value.includes('pid')) {
    form.parentCol = 'pid'
  }
  if (tableColumns.value.includes('sort_no')) {
    form.sortCol = 'sort_no'
  }
}

function openCreate() {
  isEdit.value = false
  Object.assign(form, {
    id: '',
    dictName: '',
    dictType: '',
    sourceType: 'STATIC',
    isTree: false,
    dsId: 'DEFAULT',
    tableName: '',
    valueCol: '',
    labelCol: '',
    parentCol: '',
    sortCol: '',
    filterDeleted: true,
    disabled: false,
    remark: ''
  })
  tableColumns.value = []
  visible.value = true
}

async function openEdit(row: DictTypeRecord) {
  isEdit.value = true
  Object.assign(form, {
    id: row.id,
    dictName: row.dictName,
    dictType: row.dictType,
    sourceType: row.sourceType || 'STATIC',
    isTree: Boolean(row.isTree),
    dsId: row.dsId || 'DEFAULT',
    tableName: row.tableName || '',
    valueCol: row.valueCol || '',
    labelCol: row.labelCol || '',
    parentCol: row.parentCol || '',
    sortCol: row.sortCol || '',
    filterDeleted: row.filterDeleted !== false,
    disabled: row.disabled,
    remark: row.remark
  })
  visible.value = true
  if (form.sourceType === 'TABLE') {
    await ensureDsOptions()
    await loadTablesForDs(form.dsId)
    if (form.tableName) {
      await loadColumnsForTable(form.dsId, form.tableName)
    }
  }
}

async function submit() {
  if (!form.dictName.trim() || !form.dictType.trim()) {
    ElMessage.warning('请填写字典名称和类型编码')
    return
  }
  if (form.sourceType === 'TABLE' && (!form.tableName || !form.valueCol || !form.labelCol)) {
    ElMessage.warning('动态表字典必须选择物理表、键值列和标签列')
    return
  }
  if (form.sourceType === 'TABLE' && form.isTree && !form.parentCol) {
    ElMessage.warning('动态表树形字典必须选择上级关联列')
    return
  }
  saving.value = true
  try {
    if (isEdit.value) {
      await updateDictTypeApi({ ...form })
    } else {
      await saveDictTypeApi({ ...form })
    }
    dictStore.clearCache(form.dictType)
    ElMessage.success('保存成功')
    visible.value = false
    emit('saved')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  } finally {
    saving.value = false
  }
}

defineExpose({ openCreate, openEdit })
</script>

<template>
  <el-drawer v-model="visible" :title="isEdit ? '编辑字典类型' : '新增字典类型'" size="500px">
    <el-form label-position="top">
      <el-form-item label="字典名称" required>
        <el-input v-model="form.dictName" placeholder="如：组织机构字典" />
      </el-form-item>
      <el-form-item label="类型编码" required>
        <el-input v-model="form.dictType" placeholder="如：dyn_org_list 或 sys_user_gender" />
      </el-form-item>
      <el-form-item label="数据来源">
        <el-radio-group v-model="form.sourceType" @change="onSourceTypeChange">
          <el-radio-button value="STATIC">静态维护</el-radio-button>
          <el-radio-button value="TABLE">引用数据表</el-radio-button>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="字典结构">
        <el-radio-group v-model="form.isTree">
          <el-radio-button :value="false">列表字典</el-radio-button>
          <el-radio-button :value="true">树形字典</el-radio-button>
        </el-radio-group>
      </el-form-item>

      <div v-if="form.sourceType === 'TABLE'" class="dyn-config-card">
        <div class="dyn-config-title">动态表映射配置</div>
        <el-form-item label="数据源" required>
          <el-select v-model="form.dsId" style="width: 100%" @change="onDsChange">
            <el-option v-for="ds in dsOptions" :key="ds.id" :label="ds.dsName" :value="ds.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="引用数据表" required>
          <el-select
            v-model="form.tableName"
            filterable
            :loading="tablesLoading"
            placeholder="请选择数据表或视图"
            style="width: 100%"
            @change="onTableChange"
          >
            <el-option
              v-for="t in tableOptions"
              :key="t.tableName"
              :label="t.remarks ? `${t.tableName}（${t.remarks}）` : t.tableName"
              :value="t.tableName"
            />
          </el-select>
        </el-form-item>
        <div class="dyn-cols-grid">
          <el-form-item label="键值列" required>
            <el-select
              v-model="form.valueCol"
              filterable
              :loading="colsLoading"
              placeholder="如：id"
              style="width: 100%"
            >
              <el-option v-for="col in tableColumns" :key="col" :label="col" :value="col" />
            </el-select>
          </el-form-item>
          <el-form-item label="标签列" required>
            <el-select
              v-model="form.labelCol"
              filterable
              :loading="colsLoading"
              placeholder="如：org_name"
              style="width: 100%"
            >
              <el-option v-for="col in tableColumns" :key="col" :label="col" :value="col" />
            </el-select>
          </el-form-item>
        </div>
        <div class="dyn-cols-grid">
          <el-form-item v-if="form.isTree" label="上级关联列" required>
            <el-select
              v-model="form.parentCol"
              filterable
              :loading="colsLoading"
              placeholder="如：parent_id"
              style="width: 100%"
            >
              <el-option v-for="col in tableColumns" :key="col" :label="col" :value="col" />
            </el-select>
          </el-form-item>
          <el-form-item label="排序列（可选）">
            <el-select
              v-model="form.sortCol"
              filterable
              clearable
              :loading="colsLoading"
              placeholder="默认按标签列排序"
              style="width: 100%"
            >
              <el-option v-for="col in tableColumns" :key="col" :label="col" :value="col" />
            </el-select>
          </el-form-item>
          <el-form-item label="自动过滤已删除/停用记录">
            <el-switch v-model="form.filterDeleted" />
          </el-form-item>
        </div>
      </div>

      <el-form-item label="是否停用">
        <el-switch v-model="form.disabled" />
      </el-form-item>
      <el-form-item label="备注">
        <el-input v-model="form.remark" type="textarea" :rows="3" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </el-drawer>
</template>

<style lang="scss" scoped>
.dyn-config-card {
  margin-bottom: 16px;
  padding: 14px 16px 4px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
}
.dyn-config-title {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--slim-text-primary);
  margin-bottom: 12px;
  padding-left: 8px;
  border-left: 3px solid var(--slim-primary);
}
.dyn-cols-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
</style>
