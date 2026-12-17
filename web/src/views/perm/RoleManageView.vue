<script setup lang="ts">
import { ref } from 'vue'
import { deleteRoleApi, fetchRolePage, saveRoleApi, updateRoleApi, type RoleRecord } from '@/api/system'
import SlimDictTag from '@/components/common/SlimDictTag.vue'
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import type { TableColumnOption } from '@/components/common/SlimTableToolbar.vue'
import { useFormDrawer } from '@/composables/useFormDrawer'
import { useTablePage } from '@/composables/useTablePage'
import { useUserStore } from '@/stores/user'
import RoleMembersDrawer from './components/RoleMembersDrawer.vue'
import RolePermDrawer from './components/RolePermDrawer.vue'
import RoleScopeDrawer from './components/RoleScopeDrawer.vue'

const ROLE_COLUMNS: TableColumnOption[] = [
  { key: 'roleCode', label: '角色编码', locked: true },
  { key: 'roleName', label: '角色名称', locked: true },
  { key: 'dataScope', label: '数据范围' },
  { key: 'userCount', label: '成员数' },
  { key: 'sortNo', label: '排序' },
  { key: 'disabled', label: '状态' },
  { key: 'remark', label: '备注说明' },
  { key: 'createTime', label: '创建时间' }
]

const userStore = useUserStore()

const permDrawerRef = ref<InstanceType<typeof RolePermDrawer> | null>(null)
const scopeDrawerRef = ref<InstanceType<typeof RoleScopeDrawer> | null>(null)
const memberDrawerRef = ref<InstanceType<typeof RoleMembersDrawer> | null>(null)

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =
  useTablePage({
    defaultQuery: () => ({ roleCode: '', roleName: '' }),
    fetcher: (q) => fetchRolePage(q),
    errorText: '加载角色失败'
  })

const {
  visible: drawerVisible,
  isEdit,
  saving,
  form,
  openCreate,
  openEdit,
  submit: submitRole
} = useFormDrawer({
  defaultForm: () => ({
    id: '',
    roleCode: '',
    roleName: '',
    sortNo: 10,
    disabled: false,
    remark: ''
  }),
  mapEdit: (row: RoleRecord) => ({
    id: row.id,
    roleCode: row.roleCode,
    roleName: row.roleName,
    sortNo: row.sortNo,
    disabled: row.disabled,
    remark: row.remark
  }),
  validate: (f) => (!f.roleCode.trim() || !f.roleName.trim() ? '请填写角色编码与角色名称' : true),
  onSubmit: async (f, edit) => {
    if (edit) {
      await updateRoleApi({ ...f })
      return '角色已更新'
    }
    await saveRoleApi({ ...f })
    return '角色已新增'
  },
  onSuccess: loadTable
})
</script>

<template>
  <SlimPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="角色管理"
    :total="total"
    show-pager
    storage-key="sys-role"
    :columns="ROLE_COLUMNS"
    :refreshing="loading"
    @page-change="loadTable"
    @refresh="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.roleCode"
        placeholder="角色编码..."
        clearable
        style="width: 185px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.roleName"
        placeholder="角色名称..."
        clearable
        style="width: 185px"
        @keyup.enter="handleSearch"
      />
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button v-perm="'sys:role:add'" type="primary" @click="openCreate">+ 新增角色</el-button>
    </template>

    <template #default="{ tableSize, isColVisible }">
      <el-table v-loading="loading" :data="list" :size="tableSize" height="100%" style="width: 100%" stripe>
        <el-table-column v-if="isColVisible('roleCode')" prop="roleCode" label="角色编码" width="160">
          <template #default="{ row }">
            <strong class="slim-mono">{{ row.roleCode }}</strong>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('roleName')" prop="roleName" label="角色名称" width="150" />
        <el-table-column v-if="isColVisible('dataScope')" label="数据范围" width="140">
          <template #default="{ row }">
            <SlimDictTag dict-type="sys_data_scope" :value="row.dataScope || '1'" />
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('userCount')" label="成员数" width="100">
          <template #default="{ row }">
            <el-button
              v-if="userStore.hasPerm('sys:user:assignRole')"
              link
              type="primary"
              @click="memberDrawerRef?.open(row)"
            >
              <span class="slim-mono">{{ row.userCount ?? 0 }}</span>
              人
            </el-button>
            <span v-else class="slim-mono">{{ row.userCount ?? 0 }} 人</span>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('sortNo')" prop="sortNo" label="排序" width="80" />
        <el-table-column v-if="isColVisible('disabled')" label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.disabled ? 'danger' : 'success'" effect="light">
              {{ row.disabled ? '禁用' : '启用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isColVisible('remark')"
          prop="remark"
          label="备注说明"
          min-width="190"
          show-overflow-tooltip
        />
        <el-table-column v-if="isColVisible('createTime')" prop="createTime" label="创建时间" width="165">
          <template #default="{ row }">
            <span class="slim-mono">{{ row.createTime }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="350" fixed="right">
          <template #default="{ row }">
            <el-button v-perm="'sys:user:assignRole'" link type="primary" @click="memberDrawerRef?.open(row)">
              分配用户
            </el-button>
            <el-button v-perm="'sys:role:assignMenu'" link type="primary" @click="permDrawerRef?.open(row)">
              菜单授权
            </el-button>
            <el-button v-perm="'sys:role:edit'" link type="primary" @click="scopeDrawerRef?.open(row)">
              数据权限
            </el-button>
            <el-button v-perm="'sys:role:edit'" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button
              v-if="row.roleCode !== 'ROLE_ADMIN'"
              v-perm="'sys:role:delete'"
              link
              type="danger"
              @click="confirmDelete(row.roleName, () => deleteRoleApi(row.id))"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>

    <template #extra>
      <el-drawer v-model="drawerVisible" :title="isEdit ? '编辑角色' : '新增角色'" size="400px">
        <el-form label-position="top">
          <el-form-item label="角色编码" required>
            <el-input v-model="form.roleCode" :disabled="isEdit" placeholder="如：ROLE_AUDITOR" />
          </el-form-item>
          <el-form-item label="角色名称" required>
            <el-input v-model="form.roleName" placeholder="如：审计员" />
          </el-form-item>
          <el-form-item label="排序号">
            <el-input-number v-model="form.sortNo" :min="0" style="width: 100%" />
          </el-form-item>
          <el-form-item label="是否禁用">
            <el-switch v-model="form.disabled" :disabled="form.roleCode === 'ROLE_ADMIN'" />
          </el-form-item>
          <el-form-item label="备注">
            <el-input v-model="form.remark" type="textarea" :rows="3" />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="drawerVisible = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="submitRole">保存</el-button>
        </template>
      </el-drawer>

      <RolePermDrawer ref="permDrawerRef" />
      <RoleScopeDrawer ref="scopeDrawerRef" @saved="loadTable" />
      <RoleMembersDrawer ref="memberDrawerRef" @changed="loadTable" />
    </template>
  </SlimPageShell>
</template>
