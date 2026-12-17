<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  cleanCdcEventsApi,
  fetchCdcEventPage,
  type CdcEventRecord,
  type CdcSourceRecord
} from '@/api/supervise'
import SlimPagination from '@/components/common/SlimPagination.vue'

const visible = ref(false)
const eventSource = ref<CdcSourceRecord | null>(null)
const loading = ref(false)
const list = ref<CdcEventRecord[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(20)
const opFilter = ref('')

function parseDiffs(diffJson: string): { field: string; before: unknown; after: unknown }[] {
  try {
    const arr = JSON.parse(diffJson || '[]')
    return Array.isArray(arr) ? arr : []
  } catch {
    return []
  }
}

async function loadEvents() {
  loading.value = true
  try {
    const res = await fetchCdcEventPage({
      sourceId: eventSource.value?.id,
      opType: opFilter.value || undefined,
      pageNum: pageNum.value,
      pageSize: pageSize.value
    })
    list.value = res.records || []
    total.value = res.total || 0
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载事件流失败')
  } finally {
    loading.value = false
  }
}

function handleFilterChange() {
  pageNum.value = 1
  void loadEvents()
}

async function open(row: CdcSourceRecord | null) {
  eventSource.value = row
  pageNum.value = 1
  opFilter.value = ''
  visible.value = true
  await loadEvents()
}

function refreshIfOpen(sourceId: string) {
  if (visible.value && (!eventSource.value || eventSource.value.id === sourceId)) {
    void loadEvents()
  }
}

async function handleCleanEvents() {
  try {
    await ElMessageBox.confirm('确认清空当前视图对应的历史变更事件吗？', '清空确认', {
      confirmButtonText: '确认',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  await cleanCdcEventsApi(eventSource.value?.id)
  ElMessage.success('事件历史已清空')
  pageNum.value = 1
  await loadEvents()
}

defineExpose({ open, refreshIfOpen })
</script>

<template>
  <el-drawer
    v-model="visible"
    :title="eventSource ? `实时变更事件流 · ${eventSource.sourceName}` : '全局 CDC 变更事件流'"
    size="min(920px, 92vw)"
    destroy-on-close
  >
    <div class="event-drawer-body">
      <div class="event-bar">
        <div class="event-filters">
          <el-select
            v-model="opFilter"
            placeholder="操作类型"
            clearable
            style="width: 130px"
            @change="handleFilterChange"
          >
            <el-option label="新增 INSERT" value="INSERT" />
            <el-option label="修改 UPDATE" value="UPDATE" />
            <el-option label="删除 DELETE" value="DELETE" />
          </el-select>
          <el-button @click="loadEvents">刷新</el-button>
        </div>
        <el-button v-perm="'sup:cdc:edit'" type="danger" plain @click="handleCleanEvents">清空事件</el-button>
      </div>

      <div class="event-table-wrap">
        <el-table v-loading="loading" :data="list" height="100%" style="width: 100%" stripe>
          <el-table-column type="expand">
            <template #default="{ row }">
              <div class="diff-box">
                <div class="diff-title">字段级变更明细</div>
                <table v-if="parseDiffs(row.diffJson).length" class="diff-table">
                  <thead>
                    <tr>
                      <th>字段</th>
                      <th>变更前（旧值）</th>
                      <th>变更后（新值）</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="d in parseDiffs(row.diffJson)" :key="d.field">
                      <td class="slim-mono">
                        <strong>{{ d.field }}</strong>
                      </td>
                      <td class="slim-mono diff-old">{{ d.before ?? 'null' }}</td>
                      <td class="slim-mono diff-new">{{ d.after ?? 'null' }}</td>
                    </tr>
                  </tbody>
                </table>
                <div v-else class="muted-txt">无字段差异</div>
              </div>
            </template>
          </el-table-column>
          <el-table-column prop="tableName" label="数据对象" width="140" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="slim-mono">{{ row.tableName }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="95" align="center">
            <template #default="{ row }">
              <el-tag
                :type="row.opType === 'DELETE' ? 'danger' : row.opType === 'INSERT' ? 'success' : 'warning'"
                effect="light"
              >
                {{ row.opType }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="pkValue" label="主键值" width="130" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="slim-mono">{{ row.pkValue || '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="变更字段" min-width="200" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="slim-mono">{{ row.changedFields }}</span>
            </template>
          </el-table-column>
          <el-table-column label="命中规则" width="95" align="center">
            <template #default="{ row }">
              <el-tag :type="row.matchedRuleCount > 0 ? 'danger' : 'info'" effect="light">
                {{ row.matchedRuleCount }} 条
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="eventTime" label="捕获时间" width="170">
            <template #default="{ row }">
              <span class="slim-mono">{{ row.eventTime }}</span>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div class="event-pager">
        <SlimPagination
          v-model:page-num="pageNum"
          v-model:page-size="pageSize"
          :total="total"
          @change="loadEvents"
        />
      </div>
    </div>
  </el-drawer>
</template>

<style lang="scss" scoped>
.muted-txt {
  color: var(--slim-text-muted);
  font-size: 13px;
}
.event-drawer-body {
  height: 100%;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.event-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}
.event-filters {
  display: flex;
  align-items: center;
  gap: 8px;
}
.event-table-wrap {
  flex: 1;
  min-height: 0;
}
.event-pager {
  flex-shrink: 0;
  padding-top: 8px;
  border-top: 1px solid var(--slim-border);
}
.diff-box {
  padding: 8px 14px;
}
.diff-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--slim-text-secondary);
  margin-bottom: 8px;
}
.diff-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12.5px;
}
.diff-table th,
.diff-table td {
  padding: 6px 10px;
  border: 1px solid var(--slim-border);
  text-align: left;
  word-break: break-all;
}
.diff-table th {
  background: var(--slim-bg-subtle);
  color: var(--slim-text-secondary);
}
.diff-old {
  background: color-mix(in srgb, var(--slim-danger) 10%, transparent);
  color: var(--slim-danger);
}
.diff-new {
  background: color-mix(in srgb, var(--slim-success) 10%, transparent);
  color: var(--slim-success);
}
</style>
