<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  deleteDatasourceApi,
  fetchDatasourcePage,
  saveDatasourceApi,
  testDatasourceApi,
  updateDatasourceApi,
  type DatasourceRecord
} from '@/api/cmpt'
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import { useFormDrawer } from '@/composables/useFormDrawer'
import { useTablePage } from '@/composables/useTablePage'

const testingId = ref('')
const testingForm = ref(false)
const isEditingDefault = ref(false)

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =
  useTablePage({
    defaultQuery: () => ({
      dsName: '',
      dbType: ''
    }),
    fetcher: (q) =>
      fetchDatasourcePage({
        dsName: q.dsName || undefined,
        dbType: q.dbType || undefined,
        pageNum: q.pageNum,
        pageSize: q.pageSize
      }),
    errorText: '加载数据源列表失败'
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
    dsCode: '',
    dsName: '',
    dbType: 'POSTGRESQL',
    jdbcUrl: 'jdbc:postgresql://127.0.0.1:5432/demo?currentSchema=public',
    schemaName: 'public',
    username: 'postgres',
    password: '',
    disabled: false,
    remark: ''
  }),
  mapEdit: (row: DatasourceRecord) => ({
    id: row.id,
    dsCode: row.dsCode,
    dsName: row.dsName,
    dbType: row.dbType,
    jdbcUrl: row.jdbcUrl,
    schemaName: row.schemaName,
    username: row.username,
    password: '',
    disabled: row.disabled,
    remark: row.remark
  }),
  onOpenCreate: () => {
    isEditingDefault.value = false
  },
  onOpenEdit: (row) => {
    isEditingDefault.value = row.isDefault
  },
  validate: (f) =>
    !f.dsCode.trim() || !f.dsName.trim() || !f.jdbcUrl.trim() ? '请填写数据源编码、名称和连接地址' : true,
  onSubmit: async (f, edit) => {
    if (edit) {
      await updateDatasourceApi({ ...f })
      return '数据源已更新'
    }
    await saveDatasourceApi({ ...f })
    return '数据源新增成功'
  },
  onSuccess: loadTable
})

function handleDbTypeChange(val: string) {
  if (isEdit.value) return
  if (val === 'MYSQL') {
    form.jdbcUrl =
      'jdbc:mysql://127.0.0.1:3306/demo?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai'
    form.schemaName = ''
    form.username = 'root'
  } else {
    form.jdbcUrl = 'jdbc:postgresql://127.0.0.1:5432/demo?currentSchema=public'
    form.schemaName = 'public'
    form.username = 'postgres'
  }
}

async function handleTestRow(row: DatasourceRecord) {
  testingId.value = row.id
  try {
    const res = await testDatasourceApi({ id: row.id })
    if (res.ok) {
      ElMessage.success(`连接成功：${res.dbProduct} ${res.dbVersion}（耗时 ${res.costMs}ms）`)
    } else {
      ElMessage.error(`连接失败：${res.message}`)
    }
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '测试连接失败')
  } finally {
    testingId.value = ''
  }
}

async function handleTestForm() {
  testingForm.value = true
  try {
    const res = await testDatasourceApi({
      id: isEdit.value ? form.id : undefined,
      dbType: form.dbType,
      jdbcUrl: form.jdbcUrl,
      username: form.username,
      password: form.password
    })
    if (res.ok) {
      ElMessage.success(`连接成功：${res.dbProduct} ${res.dbVersion}（耗时 ${res.costMs}ms）`)
    } else {
      ElMessage.error(`连接失败：${res.message}`)
    }
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '测试连接失败')
  } finally {
    testingForm.value = false
  }
}
</script>

<template>
  <SlimPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="数据源管理"
    :total="total"
    show-pager
    @page-change="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.dsName"
        placeholder="数据源名称..."
        clearable
        style="width: 190px"
        @keyup.enter="handleSearch"
      />
      <el-select
        v-model="query.dbType"
        placeholder="数据库类型"
        clearable
        style="width: 150px"
        @change="handleSearch"
      >
        <el-option label="PostgreSQL" value="POSTGRESQL" />
        <el-option label="MySQL" value="MYSQL" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button v-perm="'cmpt:ds:add'" type="primary" @click="openCreate">+ 新增数据源</el-button>
    </template>

    <el-table v-loading="loading" :data="list" height="100%" stripe style="width: 100%">
      <el-table-column prop="dsName" label="数据源名称" min-width="170">
        <template #default="{ row }">
          <div class="name-cell">
            <strong>{{ row.dsName }}</strong>
            <el-tag v-if="row.isDefault" type="primary" effect="light">内置主库</el-tag>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="dsCode" label="编码" width="130">
        <template #default="{ row }">
          <span class="slim-mono">{{ row.dsCode }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="dbType" label="数据库类型" width="120" align="center">
        <template #default="{ row }">
          <el-tag :type="row.dbType === 'MYSQL' ? 'warning' : 'info'" effect="light">{{ row.dbType }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="schemaName" label="默认模式" width="125" show-overflow-tooltip>
        <template #default="{ row }">{{ row.schemaName || '-' }}</template>
      </el-table-column>
      <el-table-column prop="jdbcUrl" label="连接地址" min-width="240" show-overflow-tooltip>
        <template #default="{ row }">
          <span class="slim-mono">{{ row.isDefault ? '复用平台默认主数据库连接' : row.jdbcUrl }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="row.disabled ? 'danger' : 'success'" effect="light">
            {{ row.disabled ? '停用' : '正常' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" width="165">
        <template #default="{ row }">
          <span class="slim-mono">{{ row.createTime }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="210" fixed="right">
        <template #default="{ row }">
          <el-button link type="success" :loading="testingId === row.id" @click="handleTestRow(row)">
            测试连接
          </el-button>
          <el-button v-perm="'cmpt:ds:edit'" link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button
            v-if="!row.isDefault"
            v-perm="'cmpt:ds:delete'"
            link
            type="danger"
            @click="confirmDelete(row.dsName, () => deleteDatasourceApi(row.id))"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <template #extra>
      <el-drawer v-model="drawerVisible" :title="isEdit ? '编辑数据源' : '新增数据源'" size="540px">
        <el-form label-width="116px">
          <el-form-item label="数据源名称" required>
            <el-input v-model="form.dsName" placeholder="例如：业务分析库" />
          </el-form-item>
          <el-form-item label="数据源编码" required>
            <el-input v-model="form.dsCode" :disabled="isEditingDefault" placeholder="例如：biz_pg" />
          </el-form-item>
          <el-form-item label="数据库类型" required>
            <el-select
              v-model="form.dbType"
              :disabled="isEditingDefault"
              style="width: 100%"
              @change="handleDbTypeChange"
            >
              <el-option label="PostgreSQL" value="POSTGRESQL" />
              <el-option label="MySQL" value="MYSQL" />
            </el-select>
          </el-form-item>
          <el-form-item v-if="!isEditingDefault" label="连接地址" required>
            <el-input
              v-model="form.jdbcUrl"
              type="textarea"
              :rows="2"
              placeholder="jdbc:postgresql://host:port/db"
            />
          </el-form-item>
          <el-form-item label="默认模式">
            <el-input v-model="form.schemaName" placeholder="如 public 或自定义模式名（MySQL 可留空）" />
          </el-form-item>
          <template v-if="!isEditingDefault">
            <el-form-item label="用户名">
              <el-input v-model="form.username" placeholder="数据库账号" />
            </el-form-item>
            <el-form-item label="密码">
              <el-input
                v-model="form.password"
                type="password"
                show-password
                :placeholder="isEdit ? '留空则保持原密码不变' : '请输入数据库密码'"
              />
            </el-form-item>
            <el-form-item label="状态">
              <el-switch v-model="form.disabled" active-text="停用" inactive-text="正常" />
            </el-form-item>
          </template>
          <el-form-item label="备注">
            <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="用途说明" />
          </el-form-item>
        </el-form>

        <template #footer>
          <div class="drawer-footer">
            <el-button :loading="testingForm" @click="handleTestForm">测试连接</el-button>
            <div class="footer-right">
              <el-button @click="drawerVisible = false">取消</el-button>
              <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
            </div>
          </div>
        </template>
      </el-drawer>
    </template>
  </SlimPageShell>
</template>

<style lang="scss" scoped>
.name-cell {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}
.drawer-footer {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.footer-right {
  display: flex;
  gap: 10px;
}
</style>
