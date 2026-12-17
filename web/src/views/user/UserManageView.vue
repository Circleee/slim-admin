<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type TableInstance } from 'element-plus'
import {
  assignUserRolesApi,
  batchAssignUserRolesApi,
  deleteUserApi,
  downloadUserImportTemplate,
  exportUsersExcel,
  fetchPostOptions,
  fetchRoleList,
  fetchUserPage,
  importUsersExcel,
  resetUserPasswordApi,
  saveUserApi,
  updateUserApi,
  type PostOption,
  type RoleRecord,
  type UserRecord
} from '@/api/system'
import SlimDictSelect from '@/components/common/SlimDictSelect.vue'
import SlimExcelImportDialog from '@/components/common/SlimExcelImportDialog.vue'
import SlimOrgTreeSelect from '@/components/common/SlimOrgTreeSelect.vue'
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import type { TableColumnOption } from '@/components/common/SlimTableToolbar.vue'
import { disabledFilter, useTablePage } from '@/composables/useTablePage'
import { useUserStore } from '@/stores/user'

const USER_TABLE_COLUMNS: TableColumnOption[] = [
  { key: 'username', label: '登录账号', locked: true },
  { key: 'realName', label: '姓名', locked: true },
  { key: 'employeeNo', label: '工号' },
  { key: 'orgName', label: '所属机构' },
  { key: 'postNames', label: '所属岗位' },
  { key: 'roleNames', label: '已分配角色' },
  { key: 'phone', label: '手机号' },
  { key: 'disabled', label: '状态' },
  { key: 'createTime', label: '创建时间' }
]

const userStore = useUserStore()
const saving = ref(false)
const exporting = ref(false)
const importVisible = ref(false)
const roleOptions = ref<RoleRecord[]>([])
const postOptions = ref<PostOption[]>([])

const drawerVisible = ref(false)
const isEdit = ref(false)
const form = reactive({
  id: '',
  username: '',
  realName: '',
  password: '',
  employeeNo: '',
  phone: '',
  email: '',
  orgId: '',
  gender: '1',
  disabled: false,
  remark: '',
  roleIds: [] as string[],
  postIds: [] as string[]
})

// 单独分配角色弹窗
const roleDialogVisible = ref(false)
const roleTarget = ref<UserRecord | null>(null)
const selectedRoleIds = ref<string[]>([])

// 批量分配角色弹窗（方案 2：正向批量授权）
const tableRef = ref<TableInstance | null>(null)
const selectedUsers = ref<UserRecord[]>([])
const batchRoleVisible = ref(false)
const batchMode = ref<'APPEND' | 'REPLACE' | 'REMOVE'>('APPEND')
const batchRoleIds = ref<string[]>([])

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =
  useTablePage({
    defaultQuery: () => ({
      username: '',
      realName: '',
      orgId: '',
      disabled: '' as '' | 'false' | 'true'
    }),
    fetcher: (q) =>
      fetchUserPage({
        username: q.username,
        realName: q.realName,
        orgId: q.orgId || undefined,
        ...disabledFilter(q.disabled),
        pageNum: q.pageNum,
        pageSize: q.pageSize
      }),
    errorText: '加载用户列表失败'
  })

async function loadOptions() {
  const [roles, posts] = await Promise.all([
    fetchRoleList().catch(() => [] as RoleRecord[]),
    fetchPostOptions().catch(() => [] as PostOption[])
  ])
  roleOptions.value = roles
  postOptions.value = posts
}

function openCreate() {
  isEdit.value = false
  Object.assign(form, {
    id: '',
    username: '',
    realName: '',
    password: '',
    employeeNo: '',
    phone: '',
    email: '',
    orgId: '',
    gender: '1',
    disabled: false,
    remark: '',
    roleIds: [],
    postIds: []
  })
  drawerVisible.value = true
}

function openEdit(row: UserRecord) {
  isEdit.value = true
  Object.assign(form, {
    id: row.id,
    username: row.username,
    realName: row.realName,
    password: '',
    employeeNo: row.employeeNo,
    phone: row.phone,
    email: row.email,
    orgId: row.orgId,
    gender: row.gender || '1',
    disabled: row.disabled,
    remark: row.remark,
    roleIds: [...row.roleIds],
    postIds: [...(row.postIds || [])]
  })
  drawerVisible.value = true
}

async function submitForm() {
  if (!form.username.trim() || !form.realName.trim()) {
    ElMessage.warning('请填写登录账号和姓名')
    return
  }
  saving.value = true
  try {
    if (isEdit.value) {
      await updateUserApi({ ...form })
      ElMessage.success('用户信息已更新')
    } else {
      await saveUserApi({ ...form })
      ElMessage.success('用户新增成功（未填写密码时默认为 1）')
    }
    drawerVisible.value = false
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  } finally {
    saving.value = false
  }
}

function openAssignRole(row: UserRecord) {
  roleTarget.value = row
  selectedRoleIds.value = [...row.roleIds]
  roleDialogVisible.value = true
}

async function submitAssignRole() {
  if (!roleTarget.value) return
  saving.value = true
  try {
    await assignUserRolesApi(roleTarget.value.id, selectedRoleIds.value)
    ElMessage.success(`已更新「${roleTarget.value.realName}」的角色授权`)
    roleDialogVisible.value = false
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '分配角色失败')
  } finally {
    saving.value = false
  }
}

function openBatchAssignRole() {
  if (!selectedUsers.value.length) {
    ElMessage.warning('请先在表格中勾选要批量授权的用户')
    return
  }
  batchMode.value = 'APPEND'
  batchRoleIds.value = []
  batchRoleVisible.value = true
}

async function submitBatchAssignRole() {
  if (!selectedUsers.value.length) return
  if (batchMode.value !== 'REPLACE' && !batchRoleIds.value.length) {
    ElMessage.warning('请至少选择一个角色')
    return
  }
  saving.value = true
  try {
    const res = await batchAssignUserRolesApi({
      userIds: selectedUsers.value.map((u) => u.id),
      roleIds: batchRoleIds.value,
      mode: batchMode.value
    })
    ElMessage.success(res.message || '批量分配角色成功')
    batchRoleVisible.value = false
    tableRef.value?.clearSelection()
    selectedUsers.value = []
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '批量分配角色失败')
  } finally {
    saving.value = false
  }
}

async function handleResetPwd(row: UserRecord) {
  try {
    await ElMessageBox.confirm(
      `确认将「${row.realName} (${row.username})」的登录密码重置为默认密码吗？`,
      '重置密码',
      {
        confirmButtonText: '确认重置',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )
  } catch {
    return
  }
  try {
    await resetUserPasswordApi(row.id)
    ElMessage.success('密码已重置')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '重置密码失败')
  }
}

async function handleExport() {
  exporting.value = true
  try {
    await exportUsersExcel({
      username: query.username || undefined,
      realName: query.realName || undefined,
      orgId: query.orgId || undefined,
      ...disabledFilter(query.disabled)
    })
    ElMessage.success('导出文件已开始下载')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '导出失败')
  } finally {
    exporting.value = false
  }
}

onMounted(loadOptions)
</script>

<template>
  <SlimPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="用户管理"
    :total="total"
    show-pager
    storage-key="sys-user"
    :columns="USER_TABLE_COLUMNS"
    :refreshing="loading"
    @page-change="loadTable"
    @refresh="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.username"
        placeholder="登录账号..."
        clearable
        style="width: 170px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.realName"
        placeholder="用户姓名..."
        clearable
        style="width: 170px"
        @keyup.enter="handleSearch"
      />
      <SlimOrgTreeSelect
        v-model="query.orgId"
        placeholder="按机构筛选"
        width="180px"
        @change="handleSearch"
      />
      <el-select v-model="query.disabled" placeholder="账号状态" clearable style="width: 120px">
        <el-option label="正常" value="false" />
        <el-option label="已禁用" value="true" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button
        v-perm="'sys:user:assignRole'"
        :disabled="!selectedUsers.length"
        @click="openBatchAssignRole"
      >
        批量分配角色{{ selectedUsers.length ? ` (${selectedUsers.length})` : '' }}
      </el-button>
      <el-button v-perm="'sys:user:list'" :loading="exporting" @click="handleExport">导出</el-button>
      <el-button v-perm="'sys:user:add'" @click="importVisible = true">导入</el-button>
      <el-button v-perm="'sys:user:add'" type="primary" @click="openCreate">+ 新增用户</el-button>
    </template>

    <template #default="{ tableSize, isColVisible }">
      <el-table
        ref="tableRef"
        v-loading="loading"
        :data="list"
        :size="tableSize"
        height="100%"
        style="width: 100%"
        stripe
        @selection-change="(rows: UserRecord[]) => (selectedUsers = rows)"
      >
        <el-table-column type="selection" width="46" />
        <el-table-column v-if="isColVisible('username')" prop="username" label="登录账号" width="125">
          <template #default="{ row }">
            <strong class="slim-mono">{{ row.username }}</strong>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('realName')" prop="realName" label="姓名" width="110" />
        <el-table-column v-if="isColVisible('employeeNo')" prop="employeeNo" label="工号" width="105">
          <template #default="{ row }">
            <span class="slim-mono">{{ row.employeeNo || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isColVisible('orgName')"
          prop="orgName"
          label="所属机构"
          min-width="160"
          show-overflow-tooltip
        />
        <el-table-column v-if="isColVisible('postNames')" label="所属岗位" min-width="140">
          <template #default="{ row }">
            <div class="role-tags">
              <el-tag v-for="name in row.postNames || []" :key="name" type="info" effect="light">
                {{ name }}
              </el-tag>
              <span v-if="!(row.postNames && row.postNames.length)" class="muted-txt">-</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('roleNames')" label="已分配角色" min-width="160">
          <template #default="{ row }">
            <div class="role-tags">
              <el-tag v-for="name in row.roleNames" :key="name" effect="light">{{ name }}</el-tag>
              <span v-if="!row.roleNames.length" class="muted-txt">未分配</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('phone')" prop="phone" label="手机号" width="125">
          <template #default="{ row }">
            <span class="slim-mono">{{ row.phone || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('disabled')" label="状态" width="85">
          <template #default="{ row }">
            <el-tag :type="row.disabled ? 'danger' : 'success'" effect="light">
              {{ row.disabled ? '禁用' : '正常' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('createTime')" prop="createTime" label="创建时间" width="160">
          <template #default="{ row }">
            <span class="slim-mono">{{ row.createTime }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="275" fixed="right">
          <template #default="{ row }">
            <el-button v-perm="'sys:user:edit'" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-perm="'sys:user:assignRole'" link type="primary" @click="openAssignRole(row)">
              分配角色
            </el-button>
            <el-button v-perm="'sys:user:resetPwd'" link type="warning" @click="handleResetPwd(row)">
              重置密码
            </el-button>
            <el-button
              v-if="row.username !== 'admin'"
              v-perm="'sys:user:delete'"
              link
              type="danger"
              @click="confirmDelete(`${row.realName} (${row.username})`, () => deleteUserApi(row.id))"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>

    <template #extra>
      <el-drawer v-model="drawerVisible" :title="isEdit ? '编辑用户' : '新增用户'" size="440px">
        <el-form label-position="top">
          <el-form-item label="登录账号" required>
            <el-input v-model="form.username" :disabled="isEdit" placeholder="请输入唯一登录账号" />
          </el-form-item>
          <el-form-item label="姓名" required>
            <el-input v-model="form.realName" placeholder="请输入用户姓名" />
          </el-form-item>
          <el-form-item label="工号">
            <el-input v-model="form.employeeNo" placeholder="选填，如：E0001" />
          </el-form-item>
          <el-form-item v-if="!isEdit" label="初始密码（留空使用系统默认密码）">
            <el-input v-model="form.password" type="password" show-password placeholder="留空使用默认密码" />
          </el-form-item>
          <el-form-item label="性别">
            <SlimDictSelect v-model="form.gender" dict-type="sys_user_gender" mode="radio" />
          </el-form-item>
          <el-form-item label="所属机构">
            <SlimOrgTreeSelect v-model="form.orgId" placeholder="请选择所属机构" />
          </el-form-item>
          <el-form-item label="所属岗位">
            <el-select v-model="form.postIds" multiple clearable placeholder="请选择岗位" style="width: 100%">
              <el-option
                v-for="p in postOptions"
                :key="p.id"
                :label="`${p.postName} (${p.postCode})`"
                :value="p.id"
                :disabled="p.disabled"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="分配角色">
            <el-select v-model="form.roleIds" multiple placeholder="请选择角色" style="width: 100%">
              <el-option
                v-for="r in roleOptions"
                :key="r.id"
                :label="`${r.roleName} (${r.roleCode})`"
                :value="r.id"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="手机号">
            <el-input v-model="form.phone" placeholder="选填" />
          </el-form-item>
          <el-form-item label="邮箱">
            <el-input v-model="form.email" placeholder="选填" />
          </el-form-item>
          <el-form-item label="是否禁用">
            <el-switch v-model="form.disabled" :disabled="form.username === 'admin'" />
          </el-form-item>
          <el-form-item label="备注">
            <el-input v-model="form.remark" type="textarea" :rows="2" />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="drawerVisible = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
        </template>
      </el-drawer>

      <el-dialog
        v-model="roleDialogVisible"
        :title="`分配角色 · ${roleTarget?.realName || ''}`"
        width="440px"
      >
        <el-checkbox-group v-model="selectedRoleIds" class="role-checks">
          <el-checkbox v-for="r in roleOptions" :key="r.id" :value="r.id">
            <strong>{{ r.roleName }}</strong>
            <span class="slim-mono" style="margin-left: 6px; font-size: 11px; color: var(--slim-text-muted)">
              {{ r.roleCode }}
            </span>
          </el-checkbox>
        </el-checkbox-group>
        <template #footer>
          <el-button @click="roleDialogVisible = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="submitAssignRole">保存</el-button>
        </template>
      </el-dialog>

      <el-dialog v-model="batchRoleVisible" title="批量分配角色" width="480px">
        <div class="batch-summary">
          已勾选
          <strong>{{ selectedUsers.length }}</strong>
          名用户：
          <span class="batch-names">
            {{
              selectedUsers
                .slice(0, 6)
                .map((u) => u.realName)
                .join('、')
            }}{{ selectedUsers.length > 6 ? ' 等' : '' }}
          </span>
        </div>
        <el-form label-position="top">
          <el-form-item label="操作方式">
            <el-radio-group v-model="batchMode">
              <el-radio-button value="APPEND">追加角色</el-radio-button>
              <el-radio-button value="REPLACE">覆盖角色</el-radio-button>
              <el-radio-button value="REMOVE">移除角色</el-radio-button>
            </el-radio-group>
            <div class="mode-hint">
              {{
                batchMode === 'APPEND'
                  ? '保留这些用户原有角色，统一补充勾选的新角色'
                  : batchMode === 'REPLACE'
                    ? '清空原有角色，统一替换为下方勾选的角色（留空则清空全部）'
                    : '仅收回下方勾选的角色，不影响其他已有角色'
              }}
            </div>
          </el-form-item>
          <el-form-item label="选择角色">
            <el-checkbox-group v-model="batchRoleIds" class="role-checks">
              <el-checkbox v-for="r in roleOptions" :key="r.id" :value="r.id">
                <strong>{{ r.roleName }}</strong>
                <span
                  class="slim-mono"
                  style="margin-left: 6px; font-size: 11px; color: var(--slim-text-muted)"
                >
                  {{ r.roleCode }}
                </span>
              </el-checkbox>
            </el-checkbox-group>
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="batchRoleVisible = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="submitBatchAssignRole">保存</el-button>
        </template>
      </el-dialog>

      <SlimExcelImportDialog
        v-model="importVisible"
        title="批量导入用户"
        hint="下载标准模板按列填写，新增用户初始密码默认为 1，支持按机构编号和角色编码自动关联。"
        :allow-update="userStore.hasPerm('sys:user:edit')"
        :download-template="downloadUserImportTemplate"
        :upload-file="importUsersExcel"
        @success="loadTable"
      />
    </template>
  </SlimPageShell>
</template>

<style lang="scss" scoped>
.role-tags {
  display: flex;
  gap: 4px;
  flex-wrap: wrap;
}
.muted-txt {
  font-size: 11.5px;
  color: var(--slim-text-muted);
}
.role-checks {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.batch-summary {
  margin-bottom: 14px;
  padding: 10px 12px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  font-size: 13px;
}
.batch-names {
  color: var(--slim-text-muted);
}
.mode-hint {
  margin-top: 6px;
  font-size: 12px;
  color: var(--slim-text-muted);
  line-height: 1.4;
}
</style>
