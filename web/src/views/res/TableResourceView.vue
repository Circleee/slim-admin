<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  deleteResourceApi,
  fetchDatasourceOptions,
  fetchDbTables,
  fetchResourceFields,
  fetchResourcePage,
  importTableResourceApi,
  previewSyncFieldsApi,
  saveResourceFieldsApi,
  syncResourceFieldsApi,
  updateResourceApi,
  type DatasourceOption,
  type DbTableItem,
  type ResourceFieldRecord,
  type ResourceRecord,
  type SyncDiffPreview
} from '@/api/cmpt'
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import type { TableColumnOption } from '@/components/common/SlimTableToolbar.vue'
import { useTablePage } from '@/composables/useTablePage'
import TableCodegenDialog from './components/TableCodegenDialog.vue'

const TABLE_COLUMNS: TableColumnOption[] = [
  { key: 'resName', label: '资源名称', locked: true },
  { key: 'tableName', label: '物理表 / 视图', locked: true },
  { key: 'resCode', label: '资源编码' },
  { key: 'dsName', label: '所属数据源' },
  { key: 'pkField', label: '主键字段' },
  { key: 'fieldCount', label: '字段数' },
  { key: 'createTime', label: '创建时间' }
]

const dsOptions = ref<DatasourceOption[]>([])
const codegenDialogRef = ref<InstanceType<typeof TableCodegenDialog> | null>(null)

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =
  useTablePage({
    defaultQuery: () => ({
      dsId: '',
      resName: '',
      resCode: ''
    }),
    fetcher: (q) =>
      fetchResourcePage({
        resType: 'TABLE',
        dsId: q.dsId || undefined,
        resName: q.resName || undefined,
        resCode: q.resCode || undefined,
        pageNum: q.pageNum,
        pageSize: q.pageSize
      }),
    errorText: '加载数据表资源失败'
  })

// 引用物理表弹窗
const importVisible = ref(false)
const dbTablesLoading = ref(false)
const importing = ref(false)
const dbTables = ref<DbTableItem[]>([])
const importForm = reactive({
  dsId: 'DEFAULT',
  keyword: '',
  includeViews: true,
  tableName: '',
  isView: false,
  resName: '',
  resCode: '',
  remark: ''
})

// 编辑基础信息抽屉
const editVisible = ref(false)
const editSaving = ref(false)
const editForm = reactive({
  id: '',
  resCode: '',
  resName: '',
  pkField: 'id',
  remark: ''
})

// 字段元数据管理抽屉
const fieldDrawerVisible = ref(false)
const fieldLoading = ref(false)
const fieldSaving = ref(false)
const activeRes = ref<ResourceRecord | null>(null)
const fieldList = ref<ResourceFieldRecord[]>([])

// 物理表字段差异同步弹窗
const syncDialogVisible = ref(false)
const syncLoading = ref(false)
const syncDiff = ref<SyncDiffPreview | null>(null)
const syncRemoveMissing = ref(false)

async function loadDsOptions() {
  try {
    dsOptions.value = await fetchDatasourceOptions()
  } catch {
    dsOptions.value = []
  }
}

async function openImport() {
  importForm.dsId = dsOptions.value[0]?.id || 'DEFAULT'
  importForm.keyword = ''
  importForm.tableName = ''
  importForm.resName = ''
  importForm.resCode = ''
  importForm.remark = ''
  importVisible.value = true
  await loadPhysicalTables()
}

async function loadPhysicalTables() {
  dbTablesLoading.value = true
  try {
    dbTables.value = await fetchDbTables({
      dsId: importForm.dsId,
      keyword: importForm.keyword || undefined,
      includeViews: importForm.includeViews
    })
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '读取数据表失败')
    dbTables.value = []
  } finally {
    dbTablesLoading.value = false
  }
}

function selectPhysicalTable(row: DbTableItem) {
  importForm.tableName = row.tableName
  importForm.isView = row.tableType.toUpperCase().includes('VIEW')
  importForm.resName = row.remarks || row.tableName
  const prefix = importForm.dsId === 'DEFAULT' ? 'table:' : `table:${importForm.dsId}:`
  importForm.resCode = `${prefix}${row.tableName}`
}

async function submitImport() {
  if (!importForm.tableName) {
    ElMessage.warning('请先从下方选择一张物理表或视图')
    return
  }
  importing.value = true
  try {
    await importTableResourceApi({
      dsId: importForm.dsId,
      tableName: importForm.tableName,
      resCode: importForm.resCode,
      resName: importForm.resName,
      isView: importForm.isView,
      remark: importForm.remark
    })
    ElMessage.success('数据表引用成功，已自动导入字段元数据')
    importVisible.value = false
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '引用失败')
  } finally {
    importing.value = false
  }
}

function openEdit(row: ResourceRecord) {
  Object.assign(editForm, {
    id: row.id,
    resCode: row.resCode,
    resName: row.resName,
    pkField: row.pkField,
    remark: row.remark
  })
  editVisible.value = true
}

async function submitEdit() {
  if (!editForm.resCode.trim() || !editForm.resName.trim()) {
    ElMessage.warning('请填写资源名称与资源编码')
    return
  }
  editSaving.value = true
  try {
    await updateResourceApi({ ...editForm })
    ElMessage.success('保存成功')
    editVisible.value = false
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  } finally {
    editSaving.value = false
  }
}

async function openFields(row: ResourceRecord) {
  activeRes.value = row
  fieldDrawerVisible.value = true
  fieldLoading.value = true
  try {
    fieldList.value = await fetchResourceFields(row.id)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载字段失败')
  } finally {
    fieldLoading.value = false
  }
}

async function submitFields() {
  if (!activeRes.value) return
  fieldSaving.value = true
  try {
    fieldList.value = await saveResourceFieldsApi(activeRes.value.id, fieldList.value)
    ElMessage.success('字段元数据已保存')
    fieldDrawerVisible.value = false
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  } finally {
    fieldSaving.value = false
  }
}

async function openSyncDiff() {
  if (!activeRes.value) return
  syncRemoveMissing.value = false
  syncLoading.value = true
  syncDialogVisible.value = true
  try {
    syncDiff.value = await previewSyncFieldsApi(activeRes.value.id)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '检查字段差异失败')
    syncDialogVisible.value = false
  } finally {
    syncLoading.value = false
  }
}

async function confirmSyncFields() {
  if (!activeRes.value) return
  syncLoading.value = true
  try {
    fieldList.value = await syncResourceFieldsApi(activeRes.value.id, syncRemoveMissing.value)
    ElMessage.success('物理表字段同步完成')
    syncDialogVisible.value = false
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '同步失败')
  } finally {
    syncLoading.value = false
  }
}

onMounted(loadDsOptions)
</script>

<template>
  <SlimPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="数据表管理"
    :total="total"
    show-pager
    storage-key="res-table"
    :columns="TABLE_COLUMNS"
    :refreshing="loading"
    @page-change="loadTable"
    @refresh="loadTable"
  >
    <template #filter>
      <el-select
        v-model="query.dsId"
        placeholder="所属数据源"
        clearable
        style="width: 190px"
        @change="handleSearch"
      >
        <el-option v-for="ds in dsOptions" :key="ds.id" :label="ds.dsName" :value="ds.id" />
      </el-select>
      <el-input
        v-model="query.resName"
        placeholder="资源名称..."
        clearable
        style="width: 175px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.resCode"
        placeholder="资源编码..."
        clearable
        style="width: 175px"
        @keyup.enter="handleSearch"
      />
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button v-perm="'cmpt:res:add'" type="primary" @click="openImport">+ 引用数据表</el-button>
    </template>

    <template #default="{ tableSize, isColVisible }">
      <el-table v-loading="loading" :data="list" :size="tableSize" height="100%" stripe style="width: 100%">
        <el-table-column v-if="isColVisible('resName')" prop="resName" label="资源名称" min-width="170">
          <template #default="{ row }">
            <strong>{{ row.resName }}</strong>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isColVisible('tableName')"
          prop="tableName"
          label="物理表 / 视图"
          min-width="160"
        >
          <template #default="{ row }">
            <span class="slim-mono">{{ row.tableName }}</span>
            <el-tag v-if="row.isView" type="info" effect="light" style="margin-left: 6px">视图</el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('resCode')" prop="resCode" label="资源编码" min-width="170">
          <template #default="{ row }">
            <span class="slim-mono">{{ row.resCode }}</span>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isColVisible('dsName')"
          prop="dsName"
          label="所属数据源"
          width="165"
          show-overflow-tooltip
        />
        <el-table-column
          v-if="isColVisible('pkField')"
          prop="pkField"
          label="主键字段"
          width="105"
          align="center"
        >
          <template #default="{ row }">
            <span class="slim-mono">{{ row.pkField }}</span>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isColVisible('fieldCount')"
          prop="fieldCount"
          label="字段数"
          width="85"
          align="center"
        >
          <template #default="{ row }">
            <el-tag type="primary" effect="light">{{ row.fieldCount }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('createTime')" prop="createTime" label="创建时间" width="165">
          <template #default="{ row }">
            <span class="slim-mono">{{ row.createTime }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="270" fixed="right">
          <template #default="{ row }">
            <el-button v-perm="'cmpt:res:edit'" link type="primary" @click="openFields(row)">
              字段管理
            </el-button>
            <el-button v-perm="'cmpt:res:list'" link type="primary" @click="codegenDialogRef?.open(row)">
              代码生成
            </el-button>
            <el-button v-perm="'cmpt:res:edit'" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button
              v-perm="'cmpt:res:delete'"
              link
              type="danger"
              @click="confirmDelete(row.resName, () => deleteResourceApi(row.id))"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>

    <template #extra>
      <!-- 引用物理表弹窗 -->
      <el-dialog v-model="importVisible" title="引用数据表 / 视图" width="820px">
        <div class="import-toolbar">
          <el-select v-model="importForm.dsId" style="width: 220px" @change="loadPhysicalTables">
            <el-option v-for="ds in dsOptions" :key="ds.id" :label="ds.dsName" :value="ds.id" />
          </el-select>
          <el-input
            v-model="importForm.keyword"
            placeholder="搜索表名或注释..."
            clearable
            style="width: 220px"
            @keyup.enter="loadPhysicalTables"
          />
          <el-checkbox v-model="importForm.includeViews" @change="loadPhysicalTables">包含视图</el-checkbox>
          <el-button type="primary" @click="loadPhysicalTables">刷新表列表</el-button>
        </div>

        <el-table
          v-loading="dbTablesLoading"
          :data="dbTables"
          height="260"
          highlight-current-row
          style="width: 100%; margin: 12px 0"
          @current-change="(r: DbTableItem | null) => r && selectPhysicalTable(r)"
        >
          <el-table-column prop="tableName" label="表 / 视图名称" min-width="200">
            <template #default="{ row }">
              <span class="slim-mono">{{ row.tableName }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="tableType" label="类型" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="row.tableType.includes('VIEW') ? 'warning' : 'info'" effect="light">
                {{ row.tableType.includes('VIEW') ? '视图' : '数据表' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="remarks" label="表注释" min-width="200" show-overflow-tooltip>
            <template #default="{ row }">{{ row.remarks || '-' }}</template>
          </el-table-column>
          <el-table-column label="引用状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag v-if="row.imported" type="success" effect="light">已引用</el-tag>
              <span v-else class="muted-txt">未引用</span>
            </template>
          </el-table-column>
        </el-table>

        <el-form label-width="104px" class="import-meta-form">
          <div class="meta-grid">
            <el-form-item label="已选表名" required>
              <el-input v-model="importForm.tableName" readonly placeholder="请点击上方列表选择" />
            </el-form-item>
            <el-form-item label="资源名称" required>
              <el-input v-model="importForm.resName" placeholder="中文展示名称" />
            </el-form-item>
            <el-form-item label="资源编码" required>
              <el-input v-model="importForm.resCode" placeholder="唯一编码，如 table:sys_user" />
            </el-form-item>
            <el-form-item label="备注">
              <el-input v-model="importForm.remark" placeholder="选填说明" />
            </el-form-item>
          </div>
        </el-form>

        <template #footer>
          <el-button @click="importVisible = false">取消</el-button>
          <el-button type="primary" :loading="importing" @click="submitImport">保存</el-button>
        </template>
      </el-dialog>

      <!-- 编辑资源基础信息抽屉 -->
      <el-drawer v-model="editVisible" title="编辑数据表资源" size="500px">
        <el-form label-width="104px">
          <el-form-item label="资源名称" required>
            <el-input v-model="editForm.resName" />
          </el-form-item>
          <el-form-item label="资源编码" required>
            <el-input v-model="editForm.resCode" />
          </el-form-item>
          <el-form-item label="主键字段">
            <el-input v-model="editForm.pkField" />
          </el-form-item>
          <el-form-item label="备注">
            <el-input v-model="editForm.remark" type="textarea" :rows="3" />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="editVisible = false">取消</el-button>
          <el-button type="primary" :loading="editSaving" @click="submitEdit">保存</el-button>
        </template>
      </el-drawer>

      <!-- 字段元数据管理抽屉 -->
      <el-drawer
        v-model="fieldDrawerVisible"
        :title="`字段管理 · ${activeRes?.resName || ''}`"
        size="min(1020px, 90vw)"
      >
        <div class="field-toolbar">
          <span class="field-tip">维护字段中文名、语义类型与默认查询运算符，供列表模型直接引用。</span>
          <el-button type="primary" plain @click="openSyncDiff">同步物理表字段</el-button>
        </div>

        <el-table v-loading="fieldLoading" :data="fieldList" stripe style="width: 100%">
          <el-table-column prop="fieldName" label="字段名" width="160">
            <template #default="{ row }">
              <span class="slim-mono">{{ row.fieldName }}</span>
            </template>
          </el-table-column>
          <el-table-column label="中文名称" min-width="160">
            <template #default="{ row }">
              <el-input v-model="row.fieldLabel" />
            </template>
          </el-table-column>
          <el-table-column label="语义类型" width="140">
            <template #default="{ row }">
              <el-select v-model="row.dataType" style="width: 100%">
                <el-option label="字符串" value="STRING" />
                <el-option label="数值" value="NUMBER" />
                <el-option label="日期" value="DATE" />
                <el-option label="日期时间" value="DATETIME" />
                <el-option label="布尔" value="BOOLEAN" />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column prop="jdbcType" label="原生类型" width="120" show-overflow-tooltip />
          <el-table-column label="默认查询符" width="140">
            <template #default="{ row }">
              <el-select v-model="row.defaultOp" style="width: 100%">
                <el-option label="包含 (LIKE)" value="LIKE" />
                <el-option label="等于 (=)" value="EQ" />
                <el-option label="区间 (BETWEEN)" value="BETWEEN" />
                <el-option label="多选 (IN)" value="IN" />
                <el-option label="大于等于 (>=)" value="GTE" />
                <el-option label="小于等于 (<=)" value="LTE" />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="主键" width="75" align="center">
            <template #default="{ row }">
              <el-checkbox v-model="row.isPk" />
            </template>
          </el-table-column>
          <el-table-column label="排序" width="105">
            <template #default="{ row }">
              <el-input-number v-model="row.sortNo" :min="0" :controls="false" style="width: 100%" />
            </template>
          </el-table-column>
        </el-table>

        <template #footer>
          <el-button @click="fieldDrawerVisible = false">取消</el-button>
          <el-button type="primary" :loading="fieldSaving" @click="submitFields">保存</el-button>
        </template>
      </el-drawer>

      <!-- 字段同步差异确认弹窗 -->
      <el-dialog v-model="syncDialogVisible" title="物理表字段同步对比" width="560px">
        <div v-loading="syncLoading" class="sync-body">
          <template v-if="syncDiff">
            <div class="sync-group">
              <div class="sync-title">新增字段（{{ syncDiff.added.length }}）</div>
              <div v-if="syncDiff.added.length" class="sync-tags">
                <el-tag v-for="f in syncDiff.added" :key="f.fieldName" type="success" effect="light">
                  {{ f.fieldName }} ({{ f.dataType }})
                </el-tag>
              </div>
              <span v-else class="muted-txt">无新增字段</span>
            </div>

            <div class="sync-group">
              <div class="sync-title">结构变更字段（{{ syncDiff.updated.length }}）</div>
              <div v-if="syncDiff.updated.length" class="sync-tags">
                <el-tag v-for="f in syncDiff.updated" :key="f.fieldName" type="warning" effect="light">
                  {{ f.fieldName }} ({{ f.jdbcType }})
                </el-tag>
              </div>
              <span v-else class="muted-txt">无结构变更</span>
            </div>

            <div class="sync-group">
              <div class="sync-title">物理表已移除字段（{{ syncDiff.removed.length }}）</div>
              <div v-if="syncDiff.removed.length" class="sync-tags">
                <el-tag v-for="f in syncDiff.removed" :key="f.fieldName" type="danger" effect="light">
                  {{ f.fieldName }}
                </el-tag>
              </div>
              <span v-else class="muted-txt">无移除字段</span>
              <div v-if="syncDiff.removed.length" style="margin-top: 8px">
                <el-checkbox v-model="syncRemoveMissing">同步时一并删除已移除字段</el-checkbox>
              </div>
            </div>
          </template>
        </div>
        <template #footer>
          <el-button @click="syncDialogVisible = false">取消</el-button>
          <el-button type="primary" :loading="syncLoading" @click="confirmSyncFields">保存</el-button>
        </template>
      </el-dialog>

      <TableCodegenDialog ref="codegenDialogRef" />
    </template>
  </SlimPageShell>
</template>

<style lang="scss" scoped>
.import-toolbar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}
.meta-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 16px;
}
.field-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}
.field-tip,
.muted-txt {
  font-size: 13px;
  color: var(--slim-text-muted);
}
.sync-body {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.sync-title {
  font-weight: 600;
  margin-bottom: 8px;
  color: var(--slim-text-primary);
}
.sync-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
</style>
