<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  deleteResourceApi,
  fetchDatasourceOptions,
  fetchResourceDetail,
  fetchResourcePage,
  saveSqlResourceApi,
  testSqlScriptApi,
  type DatasourceOption,
  type ResourceFieldRecord,
  type ResourceRecord,
  type SqlTestResult
} from '@/api/cmpt'
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import { useTablePage } from '@/composables/useTablePage'

const dsOptions = ref<DatasourceOption[]>([])
const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =
  useTablePage({
    defaultQuery: () => ({
      dsId: '',
      resName: '',
      resCode: ''
    }),
    fetcher: (q) =>
      fetchResourcePage({
        resType: 'SQL',
        dsId: q.dsId || undefined,
        resName: q.resName || undefined,
        resCode: q.resCode || undefined,
        pageNum: q.pageNum,
        pageSize: q.pageSize
      }),
    errorText: '加载 SQL 脚本列表失败'
  })

const drawerVisible = ref(false)
const isEdit = ref(false)
const saving = ref(false)
const testing = ref(false)
const previewResult = ref<SqlTestResult | null>(null)
const activeSubTab = ref<'fields' | 'preview'>('fields')

const form = reactive({
  id: '',
  resCode: '',
  resName: '',
  dsId: 'DEFAULT',
  pkField: 'id',
  sqlText: '',
  remark: '',
  fields: [] as ResourceFieldRecord[]
})

const CONTEXT_VARS = [
  { token: '#{user.id}', label: '当前用户ID' },
  { token: '#{user.username}', label: '当前账号' },
  { token: '#{user.orgId}', label: '当前机构ID' },
  { token: '#{user.orgCode}', label: '当前机构编码' },
  { token: '#{params.keyword}', label: '透传参数' }
]

async function loadDsOptions() {
  try {
    dsOptions.value = await fetchDatasourceOptions()
  } catch {
    dsOptions.value = []
  }
}

function openCreate() {
  isEdit.value = false
  previewResult.value = null
  activeSubTab.value = 'fields'
  Object.assign(form, {
    id: '',
    resCode: '',
    resName: '',
    dsId: dsOptions.value[0]?.id || 'DEFAULT',
    pkField: 'id',
    sqlText: '',
    remark: '',
    fields: []
  })
  drawerVisible.value = true
}

const detailLoading = ref(false)

async function openEdit(row: ResourceRecord) {
  isEdit.value = true
  previewResult.value = null
  activeSubTab.value = 'fields'
  Object.assign(form, {
    id: row.id,
    resCode: '',
    resName: '',
    dsId: dsOptions.value[0]?.id || 'DEFAULT',
    pkField: 'id',
    sqlText: '',
    remark: '',
    fields: []
  })
  drawerVisible.value = true
  detailLoading.value = true
  try {
    const detail = await fetchResourceDetail(row.id)
    Object.assign(form, {
      id: detail.resource.id,
      resCode: detail.resource.resCode,
      resName: detail.resource.resName,
      dsId: detail.resource.dsId,
      pkField: detail.resource.pkField,
      sqlText: detail.resource.sqlText,
      remark: detail.resource.remark,
      fields: detail.fields
    })
  } catch (err: unknown) {
    const msg = err instanceof Error ? err.message : '加载脚本详情失败'
    if (msg) ElMessage.error(msg)
    drawerVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

function insertVar(token: string) {
  form.sqlText = (form.sqlText ? form.sqlText + ' ' : '') + token
}

async function handleTestAndParse() {
  if (!form.sqlText.trim()) {
    ElMessage.warning('请先输入只读 SELECT 查询语句')
    return
  }
  testing.value = true
  try {
    const res = await testSqlScriptApi({
      dsId: form.dsId,
      sqlText: form.sqlText
    })
    previewResult.value = res
    // 保留已有字段中文名与运算符配置，仅合并新增或类型变更列
    const oldMap = new Map(form.fields.map((f) => [f.fieldName.toLowerCase(), f]))
    form.fields = res.columns.map((c, idx) => {
      const prev = oldMap.get(c.fieldName.toLowerCase())
      return {
        fieldName: c.fieldName,
        fieldLabel: prev?.fieldLabel || c.fieldLabel,
        dataType: prev?.dataType || c.dataType,
        jdbcType: c.jdbcType,
        fieldLength: c.fieldLength,
        isPk: prev ? prev.isPk : c.fieldName.toLowerCase() === form.pkField.toLowerCase(),
        defaultOp: prev?.defaultOp || c.defaultOp,
        sortNo: idx + 1
      }
    })
    ElMessage.success(
      `解析成功：共 ${res.columns.length} 列，返回预览 ${res.rows.length} 条（耗时 ${res.costMs}ms）`
    )
    activeSubTab.value = 'fields'
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '测试 SQL 失败')
  } finally {
    testing.value = false
  }
}

async function submitForm() {
  if (!form.resCode.trim() || !form.resName.trim() || !form.sqlText.trim()) {
    ElMessage.warning('请填写脚本名称、脚本编码和 SQL 查询语句')
    return
  }
  saving.value = true
  try {
    await saveSqlResourceApi({
      id: isEdit.value ? form.id : undefined,
      resCode: form.resCode,
      resName: form.resName,
      dsId: form.dsId,
      sqlText: form.sqlText,
      pkField: form.pkField,
      remark: form.remark,
      fields: form.fields
    })
    ElMessage.success('SQL 脚本资源已保存')
    drawerVisible.value = false
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  } finally {
    saving.value = false
  }
}

onMounted(loadDsOptions)
</script>

<template>
  <SlimPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="SQL脚本管理"
    :total="total"
    show-pager
    @page-change="loadTable"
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
        placeholder="脚本名称..."
        clearable
        style="width: 180px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.resCode"
        placeholder="脚本编码..."
        clearable
        style="width: 180px"
        @keyup.enter="handleSearch"
      />
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button v-perm="'cmpt:res:add'" type="primary" @click="openCreate">+ 新增 SQL 脚本</el-button>
    </template>

    <el-table v-loading="loading" :data="list" height="100%" stripe style="width: 100%">
      <el-table-column prop="resName" label="脚本名称" min-width="180">
        <template #default="{ row }">
          <strong>{{ row.resName }}</strong>
        </template>
      </el-table-column>
      <el-table-column prop="resCode" label="脚本编码" min-width="170">
        <template #default="{ row }">
          <span class="slim-mono">{{ row.resCode }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="dsName" label="所属数据源" width="165" show-overflow-tooltip />
      <el-table-column prop="fieldCount" label="输出列数" width="95" align="center">
        <template #default="{ row }">
          <el-tag type="primary" effect="light">{{ row.fieldCount }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="说明" min-width="200" show-overflow-tooltip>
        <template #default="{ row }">{{ row.remark || '-' }}</template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" width="165">
        <template #default="{ row }">
          <span class="slim-mono">{{ row.createTime }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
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

    <template #extra>
      <el-drawer
        v-model="drawerVisible"
        :title="isEdit ? '编辑 SQL 脚本' : '新增 SQL 脚本'"
        size="min(960px, 92vw)"
      >
        <div v-loading="detailLoading" class="sql-drawer-stack">
          <!-- 1. 基础信息 -->
          <section class="sql-section-card">
            <div class="section-head">
              <span class="section-bar" />
              <span class="section-title">基础信息</span>
            </div>
            <el-form label-width="116px" class="sql-meta-form">
              <div class="sql-meta-grid">
                <el-form-item label="脚本名称" required>
                  <el-input v-model="form.resName" placeholder="例如：机构人员联合查询" />
                </el-form-item>
                <el-form-item label="脚本编码" required>
                  <el-input v-model="form.resCode" placeholder="唯一编码，如 sql:org_user_view" />
                </el-form-item>
                <el-form-item label="所属数据源" required>
                  <el-select v-model="form.dsId" style="width: 100%">
                    <el-option v-for="ds in dsOptions" :key="ds.id" :label="ds.dsName" :value="ds.id" />
                  </el-select>
                </el-form-item>
                <el-form-item label="主键字段">
                  <el-input v-model="form.pkField" placeholder="默认 id" />
                </el-form-item>
              </div>
              <el-form-item label="脚本说明" class="remark-item">
                <el-input v-model="form.remark" placeholder="选填：简要描述该查询脚本的业务用途" />
              </el-form-item>
            </el-form>
          </section>

          <!-- 2. SQL 编写区 -->
          <section class="sql-section-card">
            <div class="section-head">
              <span class="section-bar" />
              <span class="section-title">
                SQL 查询语句
                <em class="req-star">*</em>
              </span>
              <span class="section-hint">仅支持只读 SELECT / WITH 查询</span>
              <el-button
                type="primary"
                plain
                :loading="testing"
                style="margin-left: auto"
                @click="handleTestAndParse"
              >
                测试并解析字段
              </el-button>
            </div>
            <div class="sql-editor-panel">
              <div class="sql-var-toolbar">
                <span class="var-tip">插入变量：</span>
                <el-tooltip
                  v-for="v in CONTEXT_VARS"
                  :key="v.token"
                  :content="`点击插入 ${v.token}`"
                  placement="top"
                >
                  <button type="button" class="var-chip" @click="insertVar(v.token)">
                    <span>{{ v.label }}</span>
                    <code class="var-token">{{ v.token }}</code>
                  </button>
                </el-tooltip>
              </div>
              <el-input
                v-model="form.sqlText"
                type="textarea"
                :rows="7"
                resize="none"
                class="sql-textarea"
                placeholder="请输入 SELECT 查询语句，支持多表关联、列别名与 #{user.orgId} / #{params.keyword} 等参数占位符"
              />
            </div>
          </section>

          <!-- 3. 输出字段与数据预览 -->
          <section class="sql-section-card">
            <el-tabs v-model="activeSubTab" class="result-tabs">
              <el-tab-pane :label="`输出字段元数据 (${form.fields.length})`" name="fields">
                <el-table v-if="form.fields.length" :data="form.fields" stripe style="width: 100%">
                  <el-table-column prop="fieldName" label="输出列名" width="175" show-overflow-tooltip>
                    <template #default="{ row }">
                      <span class="slim-mono">{{ row.fieldName }}</span>
                    </template>
                  </el-table-column>
                  <el-table-column label="中文名称" min-width="180">
                    <template #default="{ row }">
                      <el-input v-model="row.fieldLabel" placeholder="字段显示名" />
                    </template>
                  </el-table-column>
                  <el-table-column label="语义类型" width="145">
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
                  <el-table-column label="默认查询符" width="155">
                    <template #default="{ row }">
                      <el-select v-model="row.defaultOp" style="width: 100%">
                        <el-option label="包含 (LIKE)" value="LIKE" />
                        <el-option label="等于 (=)" value="EQ" />
                        <el-option label="区间 (BETWEEN)" value="BETWEEN" />
                        <el-option label="多选 (IN)" value="IN" />
                      </el-select>
                    </template>
                  </el-table-column>
                  <el-table-column label="主键" width="72" align="center">
                    <template #default="{ row }">
                      <el-checkbox v-model="row.isPk" />
                    </template>
                  </el-table-column>
                </el-table>
                <el-empty
                  v-else
                  :image-size="64"
                  description="编写 SQL 后点击上方「测试并解析字段」，自动提取输出列元数据"
                />
              </el-tab-pane>

              <el-tab-pane
                :label="`预览数据${previewResult ? ` (前 ${previewResult.rows.length} 条 · ${previewResult.costMs}ms)` : ''}`"
                name="preview"
              >
                <el-table v-if="previewResult" :data="previewResult.rows" stripe style="width: 100%">
                  <el-table-column
                    v-for="col in previewResult.columns"
                    :key="col.fieldName"
                    :prop="col.fieldName"
                    :label="col.fieldName"
                    min-width="130"
                    show-overflow-tooltip
                  />
                </el-table>
                <el-empty
                  v-else
                  :image-size="64"
                  description="点击上方「测试并解析字段」即可实时预览前 10 条查询结果"
                />
              </el-tab-pane>
            </el-tabs>
          </section>
        </div>

        <template #footer>
          <el-button @click="drawerVisible = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
        </template>
      </el-drawer>
    </template>
  </SlimPageShell>
</template>

<style lang="scss" scoped>
.sql-drawer-stack {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.sql-section-card {
  padding: 16px 18px;
  border-radius: var(--slim-radius);
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-surface);
}
.section-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 14px;
}
.section-bar {
  width: 3px;
  height: 14px;
  border-radius: 2px;
  background: var(--slim-primary);
}
.section-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--slim-text-primary);
}
.req-star {
  font-style: normal;
  color: var(--el-color-danger);
  margin-left: 2px;
}
.section-hint {
  font-size: 12.5px;
  color: var(--slim-text-muted);
}
.sql-meta-form :deep(.el-form-item__label) {
  white-space: nowrap;
}
.sql-meta-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 20px;
}
.remark-item {
  margin-bottom: 0;
}
.sql-editor-panel {
  border: 1px solid var(--slim-border);
  border-radius: var(--slim-radius);
  overflow: hidden;
  transition: border-color 0.16s ease;
}
.sql-editor-panel:focus-within {
  border-color: var(--slim-primary);
}
.sql-var-toolbar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  padding: 8px 12px;
  background: var(--slim-bg-subtle);
  border-bottom: 1px solid var(--slim-border);
}
.var-tip {
  font-size: 12.5px;
  color: var(--slim-text-muted);
  margin-right: 2px;
}
.var-chip {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 9px;
  border-radius: 5px;
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-surface);
  color: var(--slim-text-secondary);
  font-size: 12px;
  line-height: 1.4;
  cursor: pointer;
  transition: all 0.14s ease;
}
.var-chip:hover {
  border-color: var(--slim-primary);
  background: var(--slim-primary-soft);
  color: var(--slim-primary);
}
.var-token {
  font-family: Consolas, 'Courier New', monospace;
  font-size: 11.5px;
  color: var(--slim-text-muted);
}
.var-chip:hover .var-token {
  color: var(--slim-primary);
}
.sql-textarea :deep(.el-textarea__inner) {
  border: none !important;
  box-shadow: none !important;
  border-radius: 0 !important;
  padding: 12px 14px;
  background: #fafbfd;
  font-family: Consolas, 'Courier New', monospace;
  font-size: 13.5px;
  line-height: 1.65;
  color: var(--slim-text-primary);
}
.result-tabs :deep(.el-tabs__header) {
  margin-bottom: 12px;
}
</style>
