<script setup lang="ts">
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  deleteNotifyChannelApi,
  fetchNotifyChannelPage,
  saveNotifyChannelApi,
  testNotifyChannelApi,
  toggleNotifyChannelStatusApi,
  updateNotifyChannelApi,
  type NotifyChannelRecord
} from '@/api/system'
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import type { TableColumnOption } from '@/components/common/SlimTableToolbar.vue'
import { useFormDrawer } from '@/composables/useFormDrawer'
import { useTablePage } from '@/composables/useTablePage'

const CHANNEL_COLUMNS: TableColumnOption[] = [
  { key: 'channelName', label: '通道名称', locked: true },
  { key: 'channelCode', label: '通道编码' },
  { key: 'channelType', label: '通道类型' },
  { key: 'isDefault', label: '默认投递' },
  { key: 'enabled', label: '状态' },
  { key: 'remark', label: '说明' },
  { key: 'updateTime', label: '更新时间' }
]

const togglingId = ref('')
const testDialogVisible = ref(false)
const testSending = ref(false)
const testTarget = ref<NotifyChannelRecord | null>(null)
const testForm = reactive({
  title: '',
  content: ''
})

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =
  useTablePage({
    defaultQuery: () => ({ keyword: '', channelType: '', enabled: undefined as boolean | undefined }),
    fetcher: (q) => fetchNotifyChannelPage(q),
    errorText: '加载通知通道失败'
  })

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
    channelCode: '',
    channelName: '',
    channelType: 'IN_APP',
    webhookUrl: '',
    webhookSecret: '',
    clearSecret: false,
    enabled: true,
    isDefault: false,
    builtin: false,
    hasSecret: false,
    remark: ''
  }),
  mapEdit: (row: NotifyChannelRecord) => ({
    id: row.id,
    channelCode: row.channelCode,
    channelName: row.channelName,
    channelType: row.channelType || 'IN_APP',
    webhookUrl: row.webhookUrl || '',
    webhookSecret: '',
    clearSecret: false,
    enabled: row.enabled,
    isDefault: row.isDefault,
    builtin: row.builtin,
    hasSecret: row.hasSecret,
    remark: row.remark || ''
  }),
  validate: (f) => {
    if (!f.channelName.trim() || !f.channelCode.trim()) {
      return '请填写通道名称与通道编码'
    }
    if (f.channelType === 'WEBHOOK') {
      const url = f.webhookUrl.trim()
      if (!(url.startsWith('http://') || url.startsWith('https://'))) {
        return '通用回调通道必须填写有效的回调地址'
      }
    }
    return true
  },
  onSubmit: async (f, edit) => {
    const payload = {
      id: f.id || undefined,
      channelCode: f.channelCode.trim(),
      channelName: f.channelName.trim(),
      channelType: f.channelType,
      webhookUrl: f.channelType === 'WEBHOOK' ? f.webhookUrl.trim() : '',
      webhookSecret: f.channelType === 'WEBHOOK' ? f.webhookSecret.trim() : '',
      clearSecret: f.clearSecret,
      enabled: f.enabled,
      isDefault: f.isDefault,
      remark: f.remark.trim()
    }
    if (edit) {
      await updateNotifyChannelApi(payload)
    } else {
      await saveNotifyChannelApi(payload)
    }
  },
  onSuccess: () => loadTable()
})

async function handleToggle(row: NotifyChannelRecord, val: boolean) {
  togglingId.value = row.id
  try {
    await toggleNotifyChannelStatusApi(row.id, val)
    row.enabled = val
    ElMessage.success(val ? '已启用通道' : '已停用通道')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '状态切换失败')
    await loadTable()
  } finally {
    togglingId.value = ''
  }
}

function handleDelete(row: NotifyChannelRecord) {
  confirmDelete(row.channelName, async () => {
    await deleteNotifyChannelApi(row.id)
  })
}

function openTestDialog(row: NotifyChannelRecord) {
  testTarget.value = row
  testForm.title = `${row.channelName}连通性测试`
  testForm.content = `这是一条发往「${row.channelName}」的测试消息，收到即说明通道配置可用。`
  testDialogVisible.value = true
}

async function submitTest() {
  if (!testTarget.value) return
  testSending.value = true
  try {
    const res = await testNotifyChannelApi(testTarget.value.id, {
      title: testForm.title.trim(),
      content: testForm.content.trim()
    })
    ElMessage.success(res.message || '测试消息已发送')
    testDialogVisible.value = false
    window.dispatchEvent(new CustomEvent('slim:message-updated'))
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '发送测试失败')
  } finally {
    testSending.value = false
  }
}

function typeLabel(type: string) {
  if (type === 'WEBHOOK') return '通用回调'
  return '站内信'
}
</script>

<template>
  <SlimPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="通知通道"
    :total="total"
    show-pager
    storage-key="sys-notify-channel"
    :columns="CHANNEL_COLUMNS"
    :refreshing="loading"
    @page-change="loadTable"
    @refresh="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.keyword"
        placeholder="通道名称或编码..."
        clearable
        style="width: 210px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.channelType" placeholder="通道类型" clearable style="width: 140px">
        <el-option label="站内信" value="IN_APP" />
        <el-option label="通用回调" value="WEBHOOK" />
      </el-select>
      <el-select v-model="query.enabled" placeholder="启停状态" clearable style="width: 130px">
        <el-option label="已启用" :value="true" />
        <el-option label="已停用" :value="false" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button v-perm="'sys:notify:channel:add'" type="primary" @click="openCreate">+ 新增通道</el-button>
    </template>

    <template #default="{ tableSize, isColVisible }">
      <el-table v-loading="loading" :data="list" :size="tableSize" height="100%" style="width: 100%" stripe>
        <el-table-column
          v-if="isColVisible('channelName')"
          prop="channelName"
          label="通道名称"
          min-width="170"
        >
          <template #default="{ row }">
            <span>{{ row.channelName }}</span>
            <el-tag v-if="row.builtin" type="info" effect="plain" style="margin-left: 8px">内置</el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('channelCode')" prop="channelCode" label="通道编码" width="160">
          <template #default="{ row }">
            <span class="slim-mono">{{ row.channelCode }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('channelType')" label="通道类型" width="120">
          <template #default="{ row }">
            <el-tag :type="row.channelType === 'WEBHOOK' ? 'warning' : 'primary'" effect="light">
              {{ typeLabel(row.channelType) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('isDefault')" label="默认投递" width="110">
          <template #default="{ row }">
            <el-tag :type="row.isDefault ? 'success' : 'info'" effect="plain">
              {{ row.isDefault ? '默认' : '按需' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('enabled')" label="状态" width="100">
          <template #default="{ row }">
            <el-switch
              :model-value="row.enabled"
              :loading="togglingId === row.id"
              @change="(val: string | number | boolean) => handleToggle(row, Boolean(val))"
            />
          </template>
        </el-table-column>
        <el-table-column
          v-if="isColVisible('remark')"
          prop="remark"
          label="说明"
          min-width="220"
          show-overflow-tooltip
        />
        <el-table-column v-if="isColVisible('updateTime')" prop="updateTime" label="更新时间" width="175">
          <template #default="{ row }">
            <span class="slim-mono">{{ row.updateTime || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button v-perm="'sys:notify:channel:test'" link type="success" @click="openTestDialog(row)">
              测试
            </el-button>
            <el-button v-perm="'sys:notify:channel:edit'" link type="primary" @click="openEdit(row)">
              编辑
            </el-button>
            <el-button
              v-if="!row.builtin"
              v-perm="'sys:notify:channel:delete'"
              link
              type="danger"
              @click="handleDelete(row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>

    <template #extra>
      <el-drawer v-model="drawerVisible" :title="isEdit ? '编辑通知通道' : '新增通知通道'" size="520px">
        <el-form label-position="top">
          <el-form-item label="通道名称" required>
            <el-input v-model="form.channelName" placeholder="例如：业务系统回调通知" />
          </el-form-item>
          <el-form-item label="通道编码" required>
            <el-input
              v-model="form.channelCode"
              :disabled="form.builtin"
              placeholder="英文、数字或下划线组合，例如 biz_callback"
            />
          </el-form-item>
          <el-form-item label="通道类型" required>
            <el-radio-group v-model="form.channelType" :disabled="form.builtin">
              <el-radio value="IN_APP">站内信</el-radio>
              <el-radio value="WEBHOOK">通用回调</el-radio>
            </el-radio-group>
          </el-form-item>
          <template v-if="form.channelType === 'WEBHOOK'">
            <el-form-item label="回调地址" required>
              <el-input v-model="form.webhookUrl" placeholder="https://example.com/notify/receive" />
            </el-form-item>
            <el-form-item label="签名密钥（可选）">
              <el-input
                v-model="form.webhookSecret"
                type="password"
                show-password
                :placeholder="form.hasSecret ? '已配置密钥，留空表示保持不变' : '填写后请求头附带签名校验'"
              />
            </el-form-item>
            <el-form-item v-if="form.hasSecret" label="清除已有密钥">
              <el-switch v-model="form.clearSecret" />
            </el-form-item>
          </template>
          <el-form-item label="作为默认投递通道">
            <el-switch v-model="form.isDefault" />
          </el-form-item>
          <el-form-item label="启用状态">
            <el-switch v-model="form.enabled" />
          </el-form-item>
          <el-form-item label="备注说明">
            <el-input v-model="form.remark" type="textarea" :rows="3" placeholder="请输入通道用途说明..." />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="drawerVisible = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
        </template>
      </el-drawer>

      <el-dialog v-model="testDialogVisible" title="发送测试消息" width="480px">
        <el-form label-position="top">
          <el-form-item label="目标通道">
            <el-input :model-value="testTarget?.channelName || ''" disabled />
          </el-form-item>
          <el-form-item label="测试标题">
            <el-input v-model="testForm.title" placeholder="请输入测试消息标题" />
          </el-form-item>
          <el-form-item label="测试内容">
            <el-input v-model="testForm.content" type="textarea" :rows="4" placeholder="请输入测试正文..." />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="testDialogVisible = false">取消</el-button>
          <el-button type="primary" :loading="testSending" @click="submitTest">保存</el-button>
        </template>
      </el-dialog>
    </template>
  </SlimPageShell>
</template>
