<script setup lang="ts">
import { ElMessage } from 'element-plus'
import {
  deleteConfigApi,
  fetchConfigPage,
  refreshConfigCacheApi,
  saveConfigApi,
  updateConfigApi,
  type ConfigRecord
} from '@/api/system'
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import type { TableColumnOption } from '@/components/common/SlimTableToolbar.vue'
import { useFormDrawer } from '@/composables/useFormDrawer'
import { useTablePage } from '@/composables/useTablePage'

const CONFIG_COLUMNS: TableColumnOption[] = [
  { key: 'configName', label: '参数名称', locked: true },
  { key: 'configKey', label: '参数键名', locked: true },
  { key: 'configValue', label: '参数键值' },
  { key: 'isBuiltin', label: '系统内置' },
  { key: 'remark', label: '说明' },
  { key: 'createTime', label: '创建时间' }
]

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =
  useTablePage({
    defaultQuery: () => ({ configName: '', configKey: '' }),
    fetcher: (q) => fetchConfigPage(q),
    errorText: '加载参数配置失败'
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
    configName: '',
    configKey: '',
    configValue: '',
    isBuiltin: false,
    remark: ''
  }),
  mapEdit: (row: ConfigRecord) => ({ ...row }),
  validate: (f) =>
    !f.configName.trim() || !f.configKey.trim() || !f.configValue.trim()
      ? '请填写参数名称、键名和键值'
      : true,
  onSubmit: async (f, edit) => {
    if (edit) {
      await updateConfigApi({ ...f })
    } else {
      await saveConfigApi({ ...f })
    }
  },
  onSuccess: loadTable
})

async function handleRefreshCache() {
  try {
    await refreshConfigCacheApi()
    ElMessage.success('参数缓存已刷新')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '刷新失败')
  }
}
</script>

<template>
  <SlimPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="参数配置"
    :total="total"
    show-pager
    storage-key="sys-config"
    :columns="CONFIG_COLUMNS"
    :refreshing="loading"
    @page-change="loadTable"
    @refresh="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.configName"
        placeholder="参数名称..."
        clearable
        style="width: 190px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.configKey"
        placeholder="参数键名..."
        clearable
        style="width: 210px"
        @keyup.enter="handleSearch"
      />
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button v-perm="'sys:config:edit'" @click="handleRefreshCache">刷新缓存</el-button>
      <el-button v-perm="'sys:config:add'" type="primary" @click="openCreate">+ 新增参数</el-button>
    </template>

    <template #default="{ tableSize, isColVisible }">
      <el-table v-loading="loading" :data="list" :size="tableSize" height="100%" style="width: 100%" stripe>
        <el-table-column
          v-if="isColVisible('configName')"
          prop="configName"
          label="参数名称"
          min-width="160"
        />
        <el-table-column v-if="isColVisible('configKey')" prop="configKey" label="参数键名" min-width="200">
          <template #default="{ row }">
            <span class="slim-mono">{{ row.configKey }}</span>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isColVisible('configValue')"
          prop="configValue"
          label="参数键值"
          min-width="180"
          show-overflow-tooltip
        />
        <el-table-column v-if="isColVisible('isBuiltin')" label="系统内置" width="100">
          <template #default="{ row }">
            <el-tag :type="row.isBuiltin ? 'warning' : 'info'" effect="light">
              {{ row.isBuiltin ? '是' : '否' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isColVisible('remark')"
          prop="remark"
          label="说明"
          min-width="200"
          show-overflow-tooltip
        />
        <el-table-column v-if="isColVisible('createTime')" prop="createTime" label="创建时间" width="170">
          <template #default="{ row }">
            <span class="slim-mono">{{ row.createTime }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-button v-perm="'sys:config:edit'" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button
              v-if="!row.isBuiltin"
              v-perm="'sys:config:delete'"
              link
              type="danger"
              @click="confirmDelete(row.configName, () => deleteConfigApi(row.id))"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>

    <template #extra>
      <el-drawer v-model="drawerVisible" :title="isEdit ? '编辑参数配置' : '新增参数配置'" size="430px">
        <el-form label-position="top">
          <el-form-item label="参数名称" required>
            <el-input v-model="form.configName" placeholder="如：平台名称" />
          </el-form-item>
          <el-form-item label="参数键名" required>
            <el-input
              v-model="form.configKey"
              :disabled="isEdit && form.isBuiltin"
              placeholder="如：sys.site.name"
            />
          </el-form-item>
          <el-form-item label="参数键值" required>
            <el-input v-model="form.configValue" placeholder="请输入参数值" />
          </el-form-item>
          <el-form-item label="系统内置">
            <el-switch v-model="form.isBuiltin" :disabled="isEdit && form.isBuiltin" />
          </el-form-item>
          <el-form-item label="备注说明">
            <el-input v-model="form.remark" type="textarea" :rows="3" />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="drawerVisible = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
        </template>
      </el-drawer>
    </template>
  </SlimPageShell>
</template>
