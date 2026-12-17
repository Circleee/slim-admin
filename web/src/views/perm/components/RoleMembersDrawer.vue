<script setup lang="ts">
import { reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  fetchRoleAssignedUsers,
  fetchRoleUnassignedUsers,
  grantRoleUsersApi,
  grantRoleUsersByOrgApi,
  revokeRoleUsersApi,
  type RoleMemberRecord,
  type RoleRecord
} from '@/api/system'
import SlimPagination from '@/components/common/SlimPagination.vue'
import SlimOrgTreeSelect from '@/components/common/SlimOrgTreeSelect.vue'

const emit = defineEmits<{
  changed: []
}>()

const visible = ref(false)
const saving = ref(false)
const role = ref<RoleRecord | null>(null)

const memberLoading = ref(false)
const memberList = ref<RoleMemberRecord[]>([])
const memberTotal = ref(0)
const memberPageNum = ref(1)
const memberPageSize = ref(20)
const memberQuery = reactive({ username: '', realName: '', orgId: '' })
const selectedMembers = ref<RoleMemberRecord[]>([])

const addMemberVisible = ref(false)
const unLoading = ref(false)
const unList = ref<RoleMemberRecord[]>([])
const unTotal = ref(0)
const unPageNum = ref(1)
const unPageSize = ref(20)
const unQuery = reactive({ username: '', realName: '', orgId: '' })
const selectedUnassigned = ref<RoleMemberRecord[]>([])

const orgGrantVisible = ref(false)
const orgGrantForm = reactive({ orgId: '', includeChildren: true })

async function open(row: RoleRecord) {
  role.value = row
  visible.value = true
  memberQuery.username = ''
  memberQuery.realName = ''
  memberQuery.orgId = ''
  memberPageNum.value = 1
  selectedMembers.value = []
  await loadAssignedMembers()
}

async function loadAssignedMembers() {
  if (!role.value) return
  memberLoading.value = true
  try {
    const res = await fetchRoleAssignedUsers(role.value.id, {
      username: memberQuery.username || undefined,
      realName: memberQuery.realName || undefined,
      orgId: memberQuery.orgId || undefined,
      pageNum: memberPageNum.value,
      pageSize: memberPageSize.value
    })
    memberList.value = res.records || []
    memberTotal.value = res.total || 0
    selectedMembers.value = []
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载已授权用户失败')
  } finally {
    memberLoading.value = false
  }
}

function searchAssignedMembers() {
  memberPageNum.value = 1
  void loadAssignedMembers()
}

function resetAssignedQuery() {
  memberQuery.username = ''
  memberQuery.realName = ''
  memberQuery.orgId = ''
  memberPageNum.value = 1
  void loadAssignedMembers()
}

async function openAddMemberDialog() {
  unQuery.username = ''
  unQuery.realName = ''
  unQuery.orgId = ''
  unPageNum.value = 1
  selectedUnassigned.value = []
  addMemberVisible.value = true
  await loadUnassignedMembers()
}

async function loadUnassignedMembers() {
  if (!role.value) return
  unLoading.value = true
  try {
    const res = await fetchRoleUnassignedUsers(role.value.id, {
      username: unQuery.username || undefined,
      realName: unQuery.realName || undefined,
      orgId: unQuery.orgId || undefined,
      pageNum: unPageNum.value,
      pageSize: unPageSize.value
    })
    unList.value = res.records || []
    unTotal.value = res.total || 0
    selectedUnassigned.value = []
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载可选用户失败')
  } finally {
    unLoading.value = false
  }
}

function searchUnassignedMembers() {
  unPageNum.value = 1
  void loadUnassignedMembers()
}

function resetUnassignedQuery() {
  unQuery.username = ''
  unQuery.realName = ''
  unQuery.orgId = ''
  unPageNum.value = 1
  void loadUnassignedMembers()
}

async function submitAddMembers() {
  if (!role.value) return
  if (!selectedUnassigned.value.length) {
    ElMessage.warning('请至少勾选一名用户')
    return
  }
  saving.value = true
  try {
    const res = await grantRoleUsersApi(
      role.value.id,
      selectedUnassigned.value.map((u) => u.id)
    )
    ElMessage.success(res.message || '批量添加成功')
    addMemberVisible.value = false
    await loadAssignedMembers()
    emit('changed')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '批量添加失败')
  } finally {
    saving.value = false
  }
}

function openOrgGrantDialog() {
  orgGrantForm.orgId = ''
  orgGrantForm.includeChildren = true
  orgGrantVisible.value = true
}

async function submitOrgGrant() {
  if (!role.value) return
  if (!orgGrantForm.orgId) {
    ElMessage.warning('请选择目标机构')
    return
  }
  saving.value = true
  try {
    const res = await grantRoleUsersByOrgApi(role.value.id, orgGrantForm.orgId, orgGrantForm.includeChildren)
    ElMessage.success(res.message || '按机构授权成功')
    orgGrantVisible.value = false
    await loadAssignedMembers()
    emit('changed')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '按机构授权失败')
  } finally {
    saving.value = false
  }
}

async function handleRevokeMembers(users: RoleMemberRecord[]) {
  if (!role.value || !users.length) return
  const desc =
    users.length === 1 ? `「${users[0].realName} (${users[0].username})」` : `已勾选的 ${users.length} 名成员`
  try {
    await ElMessageBox.confirm(`确认将 ${desc} 从角色「${role.value.roleName}」移除吗？`, '移除角色成员', {
      confirmButtonText: '确认移除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    const res = await revokeRoleUsersApi(
      role.value.id,
      users.map((u) => u.id)
    )
    ElMessage.success(res.message || '已移除成员')
    await loadAssignedMembers()
    emit('changed')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '移除成员失败')
  }
}

defineExpose({ open })
</script>

<template>
  <el-drawer v-model="visible" :title="`分配用户 · ${role?.roleName || ''}`" size="820px">
    <div class="member-bar">
      <el-input
        v-model="memberQuery.username"
        placeholder="登录账号..."
        clearable
        style="width: 150px"
        @keyup.enter="searchAssignedMembers"
      />
      <el-input
        v-model="memberQuery.realName"
        placeholder="姓名..."
        clearable
        style="width: 150px"
        @keyup.enter="searchAssignedMembers"
      />
      <SlimOrgTreeSelect
        v-model="memberQuery.orgId"
        placeholder="按机构筛选"
        width="180px"
        @change="searchAssignedMembers"
      />
      <el-button type="primary" @click="searchAssignedMembers">查询</el-button>
      <el-button @click="resetAssignedQuery">重置</el-button>
    </div>
    <div class="member-actions">
      <el-button v-perm="'sys:user:assignRole'" type="primary" @click="openAddMemberDialog">
        + 添加用户
      </el-button>
      <el-button v-perm="'sys:user:assignRole'" @click="openOrgGrantDialog">按机构批量授权</el-button>
      <el-button
        v-perm="'sys:user:assignRole'"
        type="danger"
        plain
        :disabled="!selectedMembers.length"
        @click="handleRevokeMembers(selectedMembers)"
      >
        批量移除{{ selectedMembers.length ? ` (${selectedMembers.length})` : '' }}
      </el-button>
    </div>

    <el-table
      v-loading="memberLoading"
      :data="memberList"
      style="width: 100%"
      stripe
      @selection-change="(rows: RoleMemberRecord[]) => (selectedMembers = rows)"
    >
      <el-table-column type="selection" width="46" />
      <el-table-column prop="username" label="登录账号" width="120">
        <template #default="{ row }">
          <strong class="slim-mono">{{ row.username }}</strong>
        </template>
      </el-table-column>
      <el-table-column prop="realName" label="姓名" width="105" />
      <el-table-column prop="orgName" label="所属机构" min-width="150" show-overflow-tooltip />
      <el-table-column prop="phone" label="手机号" width="125">
        <template #default="{ row }">
          <span class="slim-mono">{{ row.phone || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="80">
        <template #default="{ row }">
          <el-tag :type="row.disabled ? 'danger' : 'success'" effect="light">
            {{ row.disabled ? '禁用' : '正常' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="80" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="!(role?.roleCode === 'ROLE_ADMIN' && row.username === 'admin')"
            v-perm="'sys:user:assignRole'"
            link
            type="danger"
            @click="handleRevokeMembers([row])"
          >
            移除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="drawer-pager">
      <SlimPagination
        v-model:page-num="memberPageNum"
        v-model:page-size="memberPageSize"
        :total="memberTotal"
        @change="loadAssignedMembers"
      />
    </div>
  </el-drawer>

  <el-dialog v-model="addMemberVisible" :title="`添加用户到「${role?.roleName || ''}」`" width="780px">
    <div class="member-bar">
      <el-input
        v-model="unQuery.username"
        placeholder="登录账号..."
        clearable
        style="width: 150px"
        @keyup.enter="searchUnassignedMembers"
      />
      <el-input
        v-model="unQuery.realName"
        placeholder="姓名..."
        clearable
        style="width: 150px"
        @keyup.enter="searchUnassignedMembers"
      />
      <SlimOrgTreeSelect
        v-model="unQuery.orgId"
        placeholder="按机构筛选"
        width="180px"
        @change="searchUnassignedMembers"
      />
      <el-button type="primary" @click="searchUnassignedMembers">查询</el-button>
      <el-button @click="resetUnassignedQuery">重置</el-button>
    </div>

    <el-table
      v-loading="unLoading"
      :data="unList"
      max-height="380"
      style="width: 100%"
      stripe
      @selection-change="(rows: RoleMemberRecord[]) => (selectedUnassigned = rows)"
    >
      <el-table-column type="selection" width="46" />
      <el-table-column prop="username" label="登录账号" width="125">
        <template #default="{ row }">
          <strong class="slim-mono">{{ row.username }}</strong>
        </template>
      </el-table-column>
      <el-table-column prop="realName" label="姓名" width="110" />
      <el-table-column prop="orgName" label="所属机构" min-width="150" show-overflow-tooltip />
      <el-table-column prop="phone" label="手机号" width="125">
        <template #default="{ row }">
          <span class="slim-mono">{{ row.phone || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="80">
        <template #default="{ row }">
          <el-tag :type="row.disabled ? 'danger' : 'success'" effect="light">
            {{ row.disabled ? '禁用' : '正常' }}
          </el-tag>
        </template>
      </el-table-column>
    </el-table>

    <div class="drawer-pager">
      <SlimPagination
        v-model:page-num="unPageNum"
        v-model:page-size="unPageSize"
        :total="unTotal"
        @change="loadUnassignedMembers"
      />
    </div>

    <template #footer>
      <span class="dialog-selected-tip">已勾选 {{ selectedUnassigned.length }} 人</span>
      <el-button @click="addMemberVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submitAddMembers">保存</el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="orgGrantVisible" :title="`按机构批量授权 · ${role?.roleName || ''}`" width="460px">
    <el-form label-position="top">
      <el-form-item label="目标机构" required>
        <SlimOrgTreeSelect v-model="orgGrantForm.orgId" placeholder="请选择要批量授权的机构" width="100%" />
      </el-form-item>
      <el-form-item label="向下包含子机构">
        <el-switch v-model="orgGrantForm.includeChildren" />
        <span class="switch-tip">开启后将自动包含所选机构下的所有下属子部门成员</span>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="orgGrantVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submitOrgGrant">保存</el-button>
    </template>
  </el-dialog>
</template>

<style lang="scss" scoped>
.member-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}
.member-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}
.drawer-pager {
  margin-top: 12px;
  display: flex;
  justify-content: flex-end;
}
.dialog-selected-tip {
  float: left;
  line-height: 32px;
  font-size: 13px;
  color: var(--slim-text-muted);
}
.switch-tip {
  margin-left: 10px;
  font-size: 12.5px;
  color: var(--slim-text-muted);
}
</style>
