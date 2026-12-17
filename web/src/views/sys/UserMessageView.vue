<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  clearReadMessagesApi,
  deleteMessageBatchApi,
  deleteMyMessageApi,
  fetchMyMessagePage,
  fetchMyMessageSummary,
  markAllMessagesReadApi,
  markMessageBatchReadApi,
  markMessageReadApi,
  type UserMessageRecord
} from '@/api/system'
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import type { TableColumnOption } from '@/components/common/SlimTableToolbar.vue'
import { useTablePage } from '@/composables/useTablePage'

const router = useRouter()

const MESSAGE_COLUMNS: TableColumnOption[] = [
  { key: 'title', label: '消息标题', locked: true },
  { key: 'category', label: '业务分类' },
  { key: 'level', label: '级别' },
  { key: 'senderName', label: '来源' },
  { key: 'read', label: '状态' },
  { key: 'createTime', label: '接收时间' }
]

const CATEGORY_TABS = [
  { key: 'ALL', label: '全部消息' },
  { key: 'FLOW', label: '审批待办' },
  { key: 'SUPERVISE', label: '数据预警' },
  { key: 'NOTICE', label: '通知公告' },
  { key: 'SYSTEM', label: '系统消息' }
]

const unreadTotal = ref(0)
const categoryUnread = ref<Record<string, number>>({})
const selectedIds = ref<string[]>([])
const detailVisible = ref(false)
const detailItem = ref<UserMessageRecord | null>(null)
const acting = ref(false)

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery } = useTablePage({
  defaultQuery: () => ({ category: 'ALL', readStatus: '', keyword: '' }),
  fetcher: async (q) => {
    const res = await fetchMyMessagePage(q)
    await refreshSummary()
    return res
  },
  errorText: '加载消息列表失败'
})

const hasSelection = computed(() => selectedIds.value.length > 0)

async function refreshSummary() {
  try {
    const summary = await fetchMyMessageSummary(5)
    unreadTotal.value = summary.unreadCount || 0
    categoryUnread.value = summary.categoryUnread || {}
  } catch {
    // 静默容错
  }
}

function notifyBell() {
  window.dispatchEvent(new CustomEvent('slim:message-updated'))
}

function switchCategory(cat: string) {
  if (query.category === cat) return
  query.category = cat
  handleSearch()
}

function handleSelectionChange(rows: UserMessageRecord[]) {
  selectedIds.value = rows.map((r) => r.id)
}

async function openDetail(row: UserMessageRecord) {
  detailItem.value = row
  detailVisible.value = true
  if (!row.read) {
    try {
      await markMessageReadApi(row.id)
      row.read = true
      await refreshSummary()
      notifyBell()
    } catch {
      // ignore
    }
  }
}

async function handleJump(row: UserMessageRecord) {
  if (!row.targetRoute) return
  if (!row.read) {
    try {
      await markMessageReadApi(row.id)
      row.read = true
      await refreshSummary()
      notifyBell()
    } catch {
      // ignore
    }
  }
  detailVisible.value = false
  router.push(row.targetRoute)
}

async function handleMarkRead(row: UserMessageRecord) {
  if (row.read) return
  try {
    await markMessageReadApi(row.id)
    row.read = true
    await refreshSummary()
    notifyBell()
    ElMessage.success('已标记已读')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '操作失败')
  }
}

async function handleBatchRead() {
  if (!selectedIds.value.length) return
  acting.value = true
  try {
    await markMessageBatchReadApi(selectedIds.value)
    ElMessage.success('已批量标为已读')
    notifyBell()
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '操作失败')
  } finally {
    acting.value = false
  }
}

async function handleMarkAllRead() {
  acting.value = true
  try {
    await markAllMessagesReadApi(query.category)
    ElMessage.success('已全部标为已读')
    notifyBell()
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '操作失败')
  } finally {
    acting.value = false
  }
}

async function handleDeleteOne(row: UserMessageRecord) {
  try {
    await ElMessageBox.confirm(`确认删除消息「${row.title}」吗？`, '删除确认', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await deleteMyMessageApi(row.id)
    ElMessage.success('删除成功')
    notifyBell()
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '删除失败')
  }
}

async function handleBatchDelete() {
  if (!selectedIds.value.length) return
  try {
    await ElMessageBox.confirm(`确认删除已选中的 ${selectedIds.value.length} 条消息吗？`, '批量删除', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  acting.value = true
  try {
    await deleteMessageBatchApi(selectedIds.value)
    selectedIds.value = []
    ElMessage.success('批量删除成功')
    notifyBell()
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '删除失败')
  } finally {
    acting.value = false
  }
}

async function handleClearRead() {
  try {
    await ElMessageBox.confirm('确认清空全部已读消息吗？未读消息将保留。', '清空已读', {
      confirmButtonText: '清空',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  acting.value = true
  try {
    await clearReadMessagesApi()
    ElMessage.success('已清空已读消息')
    notifyBell()
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '操作失败')
  } finally {
    acting.value = false
  }
}

function categoryLabel(cat: string) {
  if (cat === 'FLOW') return '审批待办'
  if (cat === 'SUPERVISE') return '数据预警'
  if (cat === 'NOTICE') return '通知公告'
  return '系统消息'
}

function categoryTagType(cat: string) {
  if (cat === 'FLOW') return 'primary'
  if (cat === 'SUPERVISE') return 'danger'
  if (cat === 'NOTICE') return 'success'
  return 'info'
}

function levelLabel(lvl: string) {
  if (lvl === 'URGENT') return '紧急'
  if (lvl === 'WARN') return '提醒'
  return '普通'
}

function levelTagType(lvl: string) {
  if (lvl === 'URGENT') return 'danger'
  if (lvl === 'WARN') return 'warning'
  return 'info'
}

function tabUnread(key: string): number {
  if (key === 'ALL') return unreadTotal.value
  return categoryUnread.value[key] || 0
}

function handleExternalUpdate() {
  loadTable()
}

onMounted(() => {
  window.addEventListener('slim:message-updated', handleExternalUpdate)
})

onBeforeUnmount(() => {
  window.removeEventListener('slim:message-updated', handleExternalUpdate)
})
</script>

<template>
  <SlimPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="我的消息"
    :total="total"
    show-pager
    storage-key="sys-user-message"
    :columns="MESSAGE_COLUMNS"
    :refreshing="loading"
    @page-change="loadTable"
    @refresh="loadTable"
  >
    <template #filter>
      <div class="cat-tabs" role="tablist">
        <button
          v-for="tab in CATEGORY_TABS"
          :key="tab.key"
          type="button"
          role="tab"
          class="cat-tab"
          :class="{ active: query.category === tab.key }"
          @click="switchCategory(tab.key)"
        >
          <span>{{ tab.label }}</span>
          <span v-if="tabUnread(tab.key) > 0" class="cat-badge">{{ tabUnread(tab.key) }}</span>
        </button>
      </div>
      <el-input
        v-model="query.keyword"
        placeholder="搜索标题或正文..."
        clearable
        style="width: 220px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.readStatus" placeholder="阅读状态" clearable style="width: 130px">
        <el-option label="未读" value="UNREAD" />
        <el-option label="已读" value="READ" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button type="primary" :loading="acting" :disabled="unreadTotal === 0" @click="handleMarkAllRead">
        全部标为已读
      </el-button>
      <el-button :loading="acting" :disabled="!hasSelection" @click="handleBatchRead">批量已读</el-button>
      <el-button :loading="acting" :disabled="!hasSelection" @click="handleBatchDelete">批量删除</el-button>
      <el-button :loading="acting" @click="handleClearRead">清空已读</el-button>
    </template>

    <template #default="{ tableSize, isColVisible }">
      <el-table
        v-loading="loading"
        :data="list"
        :size="tableSize"
        height="100%"
        style="width: 100%"
        stripe
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="48" />
        <el-table-column
          v-if="isColVisible('title')"
          prop="title"
          label="消息标题"
          min-width="260"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            <div class="msg-title-cell">
              <span class="unread-dot" :class="{ hidden: row.read }" aria-hidden="true" />
              <el-button
                link
                type="primary"
                :class="{ 'is-unread-title': !row.read }"
                @click="openDetail(row)"
              >
                {{ row.title }}
              </el-button>
            </div>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('category')" label="业务分类" width="120">
          <template #default="{ row }">
            <el-tag :type="categoryTagType(row.category)" effect="light">
              {{ categoryLabel(row.category) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('level')" label="级别" width="95">
          <template #default="{ row }">
            <el-tag :type="levelTagType(row.level)" effect="plain">{{ levelLabel(row.level) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('senderName')" prop="senderName" label="来源" width="120" />
        <el-table-column v-if="isColVisible('read')" label="状态" width="95">
          <template #default="{ row }">
            <el-tag :type="row.read ? 'info' : 'warning'" effect="light">
              {{ row.read ? '已读' : '未读' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('createTime')" prop="createTime" label="接收时间" width="175">
          <template #default="{ row }">
            <span class="slim-mono">{{ row.createTime || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.targetRoute" link type="primary" @click="handleJump(row)">
              前往处理
            </el-button>
            <el-button v-if="!row.read" link type="success" @click="handleMarkRead(row)">标为已读</el-button>
            <el-button link type="danger" @click="handleDeleteOne(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>

    <template #extra>
      <el-drawer v-model="detailVisible" :title="detailItem?.title || '消息详情'" size="520px">
        <template v-if="detailItem">
          <div class="detail-meta">
            <el-tag :type="categoryTagType(detailItem.category)" effect="light">
              {{ categoryLabel(detailItem.category) }}
            </el-tag>
            <el-tag :type="levelTagType(detailItem.level)" effect="plain">
              {{ levelLabel(detailItem.level) }}
            </el-tag>
            <span>来源：{{ detailItem.senderName || '系统消息' }}</span>
            <span class="slim-mono">{{ detailItem.createTime }}</span>
          </div>
          <div class="detail-body">{{ detailItem.content || '（无正文内容）' }}</div>
        </template>
        <template #footer>
          <el-button @click="detailVisible = false">取消</el-button>
          <el-button
            v-if="detailItem?.targetRoute"
            type="primary"
            @click="detailItem && handleJump(detailItem)"
          >
            前往处理
          </el-button>
        </template>
      </el-drawer>
    </template>
  </SlimPageShell>
</template>

<style lang="scss" scoped>
.cat-tabs {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 2px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
}

.cat-tab {
  border: 0;
  background: transparent;
  padding: 5px 12px;
  border-radius: calc(var(--slim-radius) - 2px);
  font-family: var(--slim-font-sans);
  font-size: 13.5px;
  color: var(--slim-text-secondary);
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  transition:
    background-color 0.15s ease,
    color 0.15s ease;

  &.active {
    background: var(--slim-bg-surface);
    color: var(--slim-primary);
    font-weight: 600;
    box-shadow: 0 1px 2px rgba(15, 23, 42, 0.06);
  }
}

.cat-badge {
  min-width: 18px;
  padding: 0 5px;
  border-radius: 999px;
  background: #dc2626;
  color: #ffffff;
  font-size: 11px;
  line-height: 17px;
  text-align: center;
}

.msg-title-cell {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  max-width: 100%;
}

.unread-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--slim-primary);
  flex-shrink: 0;

  &.hidden {
    opacity: 0;
  }
}

.is-unread-title {
  font-weight: 600;
}

.detail-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  padding-bottom: 14px;
  margin-bottom: 16px;
  border-bottom: 1px solid var(--slim-border);
  font-size: 13px;
  color: var(--slim-text-muted);
}

.detail-body {
  white-space: pre-wrap;
  line-height: 1.8;
  font-size: 14px;
  color: var(--slim-text-primary);
}
</style>
