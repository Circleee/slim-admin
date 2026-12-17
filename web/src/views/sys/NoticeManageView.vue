<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  deleteNoticeApi,
  fetchNoticePage,
  publishNoticeApi,
  revokeNoticeApi,
  saveNoticeApi,
  updateNoticeApi,
  type NoticeRecord
} from '@/api/system'
import SlimDialogPicker from '@/components/common/SlimDialogPicker.vue'
import SlimDictSelect from '@/components/common/SlimDictSelect.vue'
import SlimDictTag from '@/components/common/SlimDictTag.vue'
import SlimOrgTreeSelect from '@/components/common/SlimOrgTreeSelect.vue'
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import type { TableColumnOption } from '@/components/common/SlimTableToolbar.vue'
import { useFormDrawer } from '@/composables/useFormDrawer'
import { useTablePage } from '@/composables/useTablePage'

const NOTICE_COLUMNS: TableColumnOption[] = [
  { key: 'title', label: '标题', locked: true },
  { key: 'noticeType', label: '类型' },
  { key: 'status', label: '发布状态' },
  { key: 'targetScope', label: '接收范围' },
  { key: 'publishTime', label: '发布时间' }
]

const actingId = ref('')
const selectedOrgIds = ref<string[]>([])
const selectedUserIds = ref<string[]>([])

const previewVisible = ref(false)
const previewItem = ref<NoticeRecord | null>(null)

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =
  useTablePage({
    defaultQuery: () => ({ title: '', noticeType: '', status: '' }),
    fetcher: (q) => fetchNoticePage(q),
    errorText: '加载通知公告失败'
  })

function parseIdList(raw?: string): string[] {
  if (!raw || !raw.trim()) return []
  return raw
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean)
}

function resolveNoticeTargetIds(scope: string): string {
  if (scope === 'ORG') return selectedOrgIds.value.join(',')
  if (scope === 'USER') return selectedUserIds.value.join(',')
  return ''
}

const {
  visible: drawerVisible,
  isEdit,
  saving,
  form,
  openCreate,
  openEdit,
  submit: submitForm
} = useFormDrawer({
  defaultForm: () => ({
    id: '',
    title: '',
    noticeType: '1',
    content: '',
    targetScope: 'ALL',
    targetIds: '',
    publishNow: true
  }),
  mapEdit: (row: NoticeRecord) => ({
    id: row.id,
    title: row.title,
    noticeType: row.noticeType || '1',
    content: row.content,
    targetScope: row.targetScope || 'ALL',
    targetIds: row.targetIds || '',
    publishNow: row.status === 'PUBLISHED'
  }),
  onOpenCreate: () => {
    selectedOrgIds.value = []
    selectedUserIds.value = []
  },
  onOpenEdit: (row) => {
    selectedOrgIds.value = row.targetScope === 'ORG' ? parseIdList(row.targetIds) : []
    selectedUserIds.value = row.targetScope === 'USER' ? parseIdList(row.targetIds) : []
  },
  validate: (f) => {
    if (!f.title.trim() || !f.content.trim()) {
      return '请填写公告标题和正文内容'
    }
    if (f.targetScope !== 'ALL' && !resolveNoticeTargetIds(f.targetScope)) {
      return f.targetScope === 'ORG' ? '请选择接收机构' : '请选择接收用户'
    }
    return true
  },
  onSubmit: async (f, edit) => {
    const payload = { ...f, targetIds: resolveNoticeTargetIds(f.targetScope) }
    if (edit) {
      await updateNoticeApi(payload)
    } else {
      await saveNoticeApi(payload)
    }
  },
  onSuccess: async () => {
    window.dispatchEvent(new CustomEvent('slim:notice-updated'))
    await loadTable()
  }
})

function onTargetScopeChange(scope: string | number | boolean | undefined) {
  if (scope === 'ALL') {
    form.targetIds = ''
  } else if (scope === 'ORG') {
    form.targetIds = selectedOrgIds.value.join(',')
  } else if (scope === 'USER') {
    form.targetIds = selectedUserIds.value.join(',')
  }
}

function openPreview(row: NoticeRecord) {
  previewItem.value = row
  previewVisible.value = true
}

async function handlePublish(row: NoticeRecord) {
  try {
    await ElMessageBox.confirm(`确认立即发布公告「${row.title}」吗？`, '发布确认', {
      confirmButtonText: '确认发布',
      cancelButtonText: '取消',
      type: 'info'
    })
  } catch {
    return
  }
  actingId.value = row.id
  try {
    await publishNoticeApi(row.id)
    window.dispatchEvent(new CustomEvent('slim:notice-updated'))
    ElMessage.success('已发布')
    await loadTable()
  } catch (err: unknown) {
    const msg = err instanceof Error ? err.message : '发布失败'
    if (msg) ElMessage.error(msg)
  } finally {
    actingId.value = ''
  }
}

async function handleRevoke(row: NoticeRecord) {
  try {
    await ElMessageBox.confirm(`确认撤回公告「${row.title}」吗？撤回后前端用户将不再可见。`, '撤回确认', {
      confirmButtonText: '确认撤回',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  actingId.value = row.id
  try {
    await revokeNoticeApi(row.id)
    window.dispatchEvent(new CustomEvent('slim:notice-updated'))
    ElMessage.success('已撤回')
    await loadTable()
  } catch (err: unknown) {
    const msg = err instanceof Error ? err.message : '撤回失败'
    if (msg) ElMessage.error(msg)
  } finally {
    actingId.value = ''
  }
}

function handleDelete(row: NoticeRecord) {
  confirmDelete(row.title, async () => {
    await deleteNoticeApi(row.id)
    window.dispatchEvent(new CustomEvent('slim:notice-updated'))
  })
}

function statusLabel(s: string) {
  if (s === 'PUBLISHED') return '已发布'
  if (s === 'REVOKED') return '已撤回'
  return '草稿'
}

function statusType(s: string) {
  if (s === 'PUBLISHED') return 'success'
  if (s === 'REVOKED') return 'danger'
  return 'info'
}
</script>

<template>
  <SlimPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="通知公告"
    :total="total"
    show-pager
    storage-key="sys-notice"
    :columns="NOTICE_COLUMNS"
    :refreshing="loading"
    @page-change="loadTable"
    @refresh="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.title"
        placeholder="公告标题..."
        clearable
        style="width: 210px"
        @keyup.enter="handleSearch"
      />
      <SlimDictSelect
        v-model="query.noticeType"
        dict-type="sys_notice_type"
        placeholder="公告类型"
        width="135px"
      />
      <el-select v-model="query.status" placeholder="发布状态" clearable style="width: 130px">
        <el-option label="草稿" value="DRAFT" />
        <el-option label="已发布" value="PUBLISHED" />
        <el-option label="已撤回" value="REVOKED" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button v-perm="'sys:notice:add'" type="primary" @click="openCreate">+ 新增公告</el-button>
    </template>

    <template #default="{ tableSize, isColVisible }">
      <el-table v-loading="loading" :data="list" :size="tableSize" height="100%" style="width: 100%" stripe>
        <el-table-column
          v-if="isColVisible('title')"
          prop="title"
          label="标题"
          min-width="240"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            <el-button link type="primary" @click="openPreview(row)">{{ row.title }}</el-button>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('noticeType')" label="类型" width="120">
          <template #default="{ row }">
            <SlimDictTag dict-type="sys_notice_type" :value="row.noticeType" />
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('status')" label="发布状态" width="110">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" effect="light">{{ statusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('targetScope')" label="接收范围" width="110">
          <template #default="{ row }">
            <span>
              {{
                row.targetScope === 'ORG' ? '指定机构' : row.targetScope === 'USER' ? '指定用户' : '全体用户'
              }}
            </span>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('publishTime')" prop="publishTime" label="发布时间" width="170">
          <template #default="{ row }">
            <span class="slim-mono">{{ row.publishTime || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="230" fixed="right">
          <template #default="{ row }">
            <el-button v-perm="'sys:notice:edit'" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button
              v-if="row.status !== 'PUBLISHED'"
              v-perm="'sys:notice:publish'"
              link
              type="success"
              :loading="actingId === row.id"
              @click="handlePublish(row)"
            >
              发布
            </el-button>
            <el-button
              v-if="row.status === 'PUBLISHED'"
              v-perm="'sys:notice:publish'"
              link
              type="warning"
              :loading="actingId === row.id"
              @click="handleRevoke(row)"
            >
              撤回
            </el-button>
            <el-button v-perm="'sys:notice:delete'" link type="danger" @click="handleDelete(row)">
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>

    <template #extra>
      <el-drawer v-model="drawerVisible" :title="isEdit ? '编辑通知公告' : '新增通知公告'" size="520px">
        <el-form label-position="top">
          <el-form-item label="公告标题" required>
            <el-input v-model="form.title" placeholder="请输入简洁明确的标题" />
          </el-form-item>
          <el-form-item label="分类">
            <SlimDictSelect v-model="form.noticeType" dict-type="sys_notice_type" mode="radio" />
          </el-form-item>
          <el-form-item label="接收范围">
            <el-radio-group v-model="form.targetScope" @change="onTargetScopeChange">
              <el-radio value="ALL">全体用户</el-radio>
              <el-radio value="ORG">指定机构</el-radio>
              <el-radio value="USER">指定用户</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item v-if="form.targetScope === 'ORG'" label="选择接收机构" required>
            <SlimOrgTreeSelect v-model="selectedOrgIds" multiple placeholder="请选择一个或多个接收机构" />
          </el-form-item>
          <el-form-item v-if="form.targetScope === 'USER'" label="选择接收用户" required>
            <SlimDialogPicker
              v-model="selectedUserIds"
              code="picker:user-multi"
              placeholder="点击选择接收用户"
            />
          </el-form-item>
          <el-form-item label="正文内容" required>
            <el-input
              v-model="form.content"
              type="textarea"
              :rows="7"
              placeholder="请输入通知公告正文内容..."
            />
          </el-form-item>
          <el-form-item v-if="!isEdit" label="保存后立即发布">
            <el-switch v-model="form.publishNow" />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="drawerVisible = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
        </template>
      </el-drawer>

      <el-dialog v-model="previewVisible" :title="previewItem?.title || '公告详情'" width="560px">
        <div class="preview-meta">
          <SlimDictTag v-if="previewItem" dict-type="sys_notice_type" :value="previewItem.noticeType" />
          <span class="slim-mono">{{ previewItem?.publishTime || previewItem?.createTime }}</span>
        </div>
        <div class="preview-body">{{ previewItem?.content }}</div>
        <template #footer>
          <el-button type="primary" @click="previewVisible = false">关闭</el-button>
        </template>
      </el-dialog>
    </template>
  </SlimPageShell>
</template>

<style lang="scss" scoped>
.preview-meta {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
  color: var(--slim-text-muted);
  font-size: 13px;
}
.preview-body {
  white-space: pre-wrap;
  line-height: 1.75;
  color: var(--slim-text-primary);
  font-size: 14px;
}
</style>
