<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  deleteDictDataApi,
  deleteDictTypeApi,
  fetchDictDataList,
  fetchDictTypePage,
  refreshDictCacheApi,
  type DictDataRecord,
  type DictTypeRecord
} from '@/api/system'
import SlimPagination from '@/components/common/SlimPagination.vue'
import SlimTableToolbar, {
  type TableColumnOption,
  type TableDensitySize
} from '@/components/common/SlimTableToolbar.vue'
import { buildDictTree, useDictStore } from '@/stores/dict'
import DictDataDrawer from './components/DictDataDrawer.vue'
import DictTypeDrawer from './components/DictTypeDrawer.vue'

const DICT_DATA_COLUMNS: TableColumnOption[] = [
  { key: 'dictLabel', label: '显示标签', locked: true },
  { key: 'dictValue', label: '字典键值', locked: true },
  { key: 'sortNo', label: '排序' },
  { key: 'disabled', label: '状态' },
  { key: 'remark', label: '备注' }
]

const dictStore = useDictStore()

const typeList = ref<DictTypeRecord[]>([])
const typeTotal = ref(0)
const typePageNum = ref(1)
const typePageSize = ref(20)
const typeLoading = ref(false)
const activeType = ref<DictTypeRecord | null>(null)
let typeSeq = 0
let dataSeq = 0

const dataList = ref<DictDataRecord[]>([])
const dataLoading = ref(false)
const dataReady = ref(false)
const dataTableSize = ref<TableDensitySize>('default')
const dataFullscreen = ref(false)
const dataVisibleCols = ref<string[]>(DICT_DATA_COLUMNS.map((c) => c.key))
const query = reactive({ dictName: '', dictType: '' })

function isDataColVisible(key: string): boolean {
  return dataVisibleCols.value.includes(key)
}

function handleEscKey(e: KeyboardEvent) {
  if (e.key === 'Escape' && dataFullscreen.value) {
    dataFullscreen.value = false
  }
}

const typeDrawerRef = ref<InstanceType<typeof DictTypeDrawer> | null>(null)
const dataDrawerRef = ref<InstanceType<typeof DictDataDrawer> | null>(null)

const isDynamicActive = computed(() => activeType.value?.sourceType === 'TABLE')
const canEditData = computed(() => dataReady.value && !isDynamicActive.value)
const isTreeActive = computed(() => Boolean(activeType.value?.isTree))
const tableRows = computed(() => (isTreeActive.value ? buildDictTree(dataList.value) : dataList.value))

function resolveTagType(val?: string): 'primary' | 'success' | 'warning' | 'danger' | 'info' {
  if (val === 'primary' || val === 'success' || val === 'warning' || val === 'danger' || val === 'info') {
    return val
  }
  return 'info'
}

async function loadTypes() {
  const seq = ++typeSeq
  const keepId = activeType.value?.id
  typeList.value = []
  resetData(null)
  typeLoading.value = true
  try {
    const res = await fetchDictTypePage({
      dictName: query.dictName,
      dictType: query.dictType,
      pageNum: typePageNum.value,
      pageSize: typePageSize.value
    })
    if (seq !== typeSeq) return
    typeList.value = res.records
    typeTotal.value = res.total
    const current = typeList.value.find((row) => row.id === keepId) || typeList.value[0]
    if (current) void selectType(current)
  } catch (err: unknown) {
    if (seq !== typeSeq) return
    typeTotal.value = 0
    const msg = err instanceof Error ? err.message : '加载字典类型失败'
    if (msg) ElMessage.error(msg)
  } finally {
    if (seq === typeSeq) typeLoading.value = false
  }
}

function handleSearchTypes() {
  typePageNum.value = 1
  void loadTypes()
}

function handleCurrentTypeChange(row: DictTypeRecord | null) {
  if (!row || !typeList.value.includes(row)) return
  if (activeType.value?.id === row.id) return
  void selectType(row)
}

function resetData(row: DictTypeRecord | null) {
  dataSeq++
  activeType.value = row
  dataList.value = []
  dataReady.value = false
  dataLoading.value = false
}

async function selectType(row: DictTypeRecord) {
  if (!typeList.value.includes(row)) return
  resetData(row)
  const seq = dataSeq
  dataLoading.value = true
  try {
    const data = await fetchDictDataList(row.dictType)
    if (seq !== dataSeq) return
    dataList.value = data
    dataReady.value = true
  } catch (err: unknown) {
    if (seq !== dataSeq) return
    const msg = err instanceof Error ? err.message : '加载字典项失败'
    if (msg) ElMessage.error(msg)
  } finally {
    if (seq === dataSeq) dataLoading.value = false
  }
}

function resetQuery() {
  query.dictName = ''
  query.dictType = ''
  typePageNum.value = 1
  void loadTypes()
}

async function handleDeleteType(row: DictTypeRecord) {
  if (!typeList.value.includes(row)) return
  const seq = dataSeq
  const page = typeSeq
  try {
    await ElMessageBox.confirm(`确认删除字典类型「${row.dictName}」及其下全部字典项吗？`, '删除确认', {
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  if (seq !== dataSeq || !typeList.value.includes(row)) return
  try {
    await deleteDictTypeApi(row.id)
    dictStore.clearCache(row.dictType)
    if (page !== typeSeq) return
    ElMessage.success('删除成功')
    await loadTypes()
  } catch (err: unknown) {
    if (page !== typeSeq) return
    ElMessage.error(err instanceof Error ? err.message : '删除失败')
  }
}

function openCreateData(parentId = '0') {
  if (!activeType.value || !canEditData.value) return
  if (parentId !== '0' && !dataList.value.some((item) => item.id === parentId)) return
  dataDrawerRef.value?.openCreate(activeType.value, dataList.value, parentId)
}

function isCurrentData(row: DictDataRecord) {
  return (
    canEditData.value &&
    row.dictType === activeType.value?.dictType &&
    dataList.value.some((item) => item.id === row.id && item.dictType === row.dictType)
  )
}

function openEditData(row: DictDataRecord) {
  if (!activeType.value || !isCurrentData(row)) return
  dataDrawerRef.value?.openEdit(activeType.value, dataList.value, row)
}

async function handleDeleteData(row: DictDataRecord) {
  if (!isCurrentData(row)) return
  const seq = dataSeq
  try {
    await ElMessageBox.confirm(`确认删除字典项「${row.dictLabel}」吗？`, '删除确认', {
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  if (seq !== dataSeq || !isCurrentData(row)) return
  try {
    await deleteDictDataApi(row.id)
    dictStore.clearCache(row.dictType)
    if (seq !== dataSeq) return
    ElMessage.success('删除成功')
    if (activeType.value) await selectType(activeType.value)
  } catch (err: unknown) {
    if (seq !== dataSeq) return
    ElMessage.error(err instanceof Error ? err.message : '删除失败')
  }
}

async function handleRefreshCache() {
  const seq = dataSeq
  try {
    await refreshDictCacheApi()
    dictStore.clearCache()
    if (seq === dataSeq && activeType.value) {
      await selectType(activeType.value)
    }
    ElMessage.success('字典缓存已刷新')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '刷新失败')
  }
}

onMounted(() => {
  loadTypes()
  window.addEventListener('keydown', handleEscKey)
})

onBeforeUnmount(() => {
  typeSeq++
  dataSeq++
  window.removeEventListener('keydown', handleEscKey)
})
</script>

<template>
  <div class="page-stack">
    <div class="slim-card filter-bar">
      <el-input
        v-model="query.dictName"
        placeholder="字典名称..."
        clearable
        style="width: 180px"
        @keyup.enter="handleSearchTypes"
      />
      <el-input
        v-model="query.dictType"
        placeholder="类型编码..."
        clearable
        style="width: 190px"
        @keyup.enter="handleSearchTypes"
      />
      <el-button type="primary" @click="handleSearchTypes">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
      <div class="toolbar-right">
        <el-button v-perm="'sys:dict:edit'" @click="handleRefreshCache">刷新缓存</el-button>
        <el-button v-perm="'sys:dict:add'" type="primary" @click="typeDrawerRef?.openCreate()">
          + 新增字典类型
        </el-button>
      </div>
    </div>

    <div class="dict-split">
      <!-- 左侧字典类型列表 -->
      <div class="slim-card panel">
        <div class="panel-head">
          <div class="panel-head-left">
            <span class="panel-bar" />
            <span class="slim-display-title panel-title">字典类型</span>
          </div>
          <span class="panel-sub">共 {{ typeTotal }} 条</span>
        </div>
        <div class="table-body">
          <el-table
            v-loading="typeLoading"
            :data="typeList"
            highlight-current-row
            :current-row-key="activeType?.id"
            row-key="id"
            height="100%"
            style="width: 100%"
            @current-change="handleCurrentTypeChange"
          >
            <el-table-column prop="dictName" label="字典名称" min-width="110" show-overflow-tooltip />
            <el-table-column prop="dictType" label="类型编码" min-width="135" show-overflow-tooltip>
              <template #default="{ row }">
                <span class="slim-mono">{{ row.dictType }}</span>
              </template>
            </el-table-column>
            <el-table-column label="特性" width="124" align="center">
              <template #default="{ row }">
                <div class="type-badges">
                  <el-tag :type="row.sourceType === 'TABLE' ? 'primary' : 'info'" effect="light">
                    {{ row.sourceType === 'TABLE' ? '动态表' : '静态' }}
                  </el-tag>
                  <el-tag v-if="row.isTree" type="success" effect="light">树形</el-tag>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="108" fixed="right">
              <template #default="{ row }">
                <el-button
                  v-perm="'sys:dict:edit'"
                  link
                  type="primary"
                  @click.stop="typeList.includes(row) && typeDrawerRef?.openEdit(row)"
                >
                  编辑
                </el-button>
                <el-button v-perm="'sys:dict:delete'" link type="danger" @click.stop="handleDeleteType(row)">
                  删除
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>
        <div class="table-pager">
          <SlimPagination
            v-model:page-num="typePageNum"
            v-model:page-size="typePageSize"
            :total="typeTotal"
            @change="loadTypes"
          />
        </div>
      </div>

      <!-- 右侧字典项列表 -->
      <div class="slim-card panel" :class="{ 'is-fullscreen': dataFullscreen }">
        <div class="panel-head">
          <div class="panel-head-left">
            <span class="panel-bar" />
            <span class="slim-display-title panel-title">
              {{ isDynamicActive ? '动态字典实时预览' : '字典项明细'
              }}{{ activeType ? ` · ${activeType.dictName}` : '' }}
            </span>
          </div>
          <div class="panel-head-actions">
            <el-button v-if="isDynamicActive && activeType" @click="selectType(activeType)">
              刷新预览
            </el-button>
            <el-button
              v-else
              v-perm="'sys:dict:add'"
              type="primary"
              :disabled="!canEditData"
              @click="openCreateData()"
            >
              + 新增字典项
            </el-button>
            <SlimTableToolbar
              v-model:size="dataTableSize"
              v-model:fullscreen="dataFullscreen"
              :columns="DICT_DATA_COLUMNS"
              storage-key="sys-dict-data"
              :refreshing="dataLoading"
              @update:visible-keys="(keys) => (dataVisibleCols = keys)"
              @refresh="activeType && selectType(activeType)"
            />
          </div>
        </div>

        <div v-if="isDynamicActive && activeType" class="dyn-banner">
          <span>
            当前字典动态读取数据表
            <strong>{{ activeType.tableName }}</strong>
            （键值列
            <code>{{ activeType.valueCol }}</code>
            ，标签列
            <code>{{ activeType.labelCol }}</code>
            <template v-if="activeType.isTree && activeType.parentCol">
              ，上级列
              <code>{{ activeType.parentCol }}</code>
            </template>
            ），可直接在下拉框、标签与列表模型中使用，无需手工维护字典项。
          </span>
        </div>

        <div class="table-body">
          <el-table
            :key="activeType?.id || 'empty'"
            v-loading="dataLoading"
            :data="tableRows"
            :size="dataTableSize"
            row-key="id"
            :tree-props="{ children: 'children' }"
            default-expand-all
            height="100%"
            style="width: 100%"
            stripe
          >
            <el-table-column
              v-if="isDataColVisible('dictLabel')"
              prop="dictLabel"
              label="显示标签"
              min-width="180"
            >
              <template #default="{ row }">
                <el-tag :type="resolveTagType(row.tagType)" effect="light">{{ row.dictLabel }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column
              v-if="isDataColVisible('dictValue')"
              prop="dictValue"
              label="字典键值"
              min-width="120"
            >
              <template #default="{ row }">
                <span class="slim-mono">{{ row.dictValue }}</span>
              </template>
            </el-table-column>
            <el-table-column v-if="isDataColVisible('sortNo')" prop="sortNo" label="排序" width="80" />
            <el-table-column v-if="isDataColVisible('disabled')" label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.disabled ? 'danger' : 'success'" effect="light">
                  {{ row.disabled ? '停用' : '正常' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column
              v-if="isDataColVisible('remark')"
              prop="remark"
              label="备注"
              min-width="140"
              show-overflow-tooltip
            />
            <el-table-column
              v-if="!isDynamicActive"
              label="操作"
              :width="isTreeActive ? 176 : 120"
              fixed="right"
            >
              <template #default="{ row }">
                <el-button
                  v-if="isTreeActive"
                  v-perm="'sys:dict:add'"
                  link
                  type="primary"
                  @click="openCreateData(row.id)"
                >
                  加子项
                </el-button>
                <el-button v-perm="'sys:dict:edit'" link type="primary" @click="openEditData(row)">
                  编辑
                </el-button>
                <el-button v-perm="'sys:dict:delete'" link type="danger" @click="handleDeleteData(row)">
                  删除
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </div>
    </div>

    <DictTypeDrawer ref="typeDrawerRef" @saved="loadTypes" />
    <DictDataDrawer :key="activeType?.id" ref="dataDrawerRef" @saved="activeType && selectType(activeType)" />
  </div>
</template>

<style lang="scss" scoped>
.page-stack {
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.filter-bar {
  flex-shrink: 0;
  padding: 14px 18px;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.toolbar-right {
  margin-left: auto;
  display: flex;
  gap: 8px;
}
.dict-split {
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-columns: 510px 1fr;
  gap: 12px;
  align-items: stretch;
}
.type-badges {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  flex-wrap: wrap;
}
.panel {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;

  &.is-fullscreen {
    position: fixed;
    inset: 14px;
    z-index: 1500;
    box-shadow: 0 24px 64px rgba(15, 23, 42, 0.24);
  }
}
.panel-head-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
.panel-head {
  flex-shrink: 0;
  height: 54px;
  padding: 0 18px;
  border-bottom: 1px solid var(--slim-border);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}
.panel-head-left {
  display: flex;
  align-items: center;
  gap: 9px;
}
.panel-bar {
  width: 3px;
  height: 14px;
  border-radius: 2px;
  background: var(--slim-primary);
}
.dyn-banner {
  flex-shrink: 0;
  padding: 10px 18px;
  background: var(--slim-primary-soft);
  border-bottom: 1px solid color-mix(in srgb, var(--slim-primary) 20%, var(--slim-border));
  font-size: 13px;
  color: var(--slim-text-secondary);
  line-height: 1.5;
}
.dyn-banner code {
  padding: 1px 5px;
  border-radius: 4px;
  background: var(--slim-bg-surface);
  color: var(--slim-primary);
  font-family: ui-monospace, Consolas, monospace;
}
.table-body {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}
.table-pager {
  flex-shrink: 0;
  padding: 8px 14px;
  border-top: 1px solid var(--slim-border);
}
.panel-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--slim-text-primary);
}
.panel-sub {
  font-size: 13px;
  color: var(--slim-text-muted);
}
@media (max-width: 1120px) {
  .dict-split {
    grid-template-columns: 1fr;
  }
}
</style>
