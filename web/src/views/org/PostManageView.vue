<script setup lang="ts">
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { deletePostApi, fetchPostPage, savePostApi, updatePostApi, type PostRecord } from '@/api/system'
import FaPageShell from '@/components/common/FaPageShell.vue'
import type { TableColumnOption } from '@/components/common/FaTableToolbar.vue'
import { useTablePage } from '@/composables/useTablePage'

const POST_COLUMNS: TableColumnOption[] = [
  { key: 'postCode', label: '岗位编码', locked: true },
  { key: 'postName', label: '岗位名称', locked: true },
  { key: 'sortNo', label: '排序' },
  { key: 'userCount', label: '关联人数' },
  { key: 'disabled', label: '状态' },
  { key: 'remark', label: '职责说明' },
  { key: 'createTime', label: '创建时间' }
]

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =
  useTablePage({
    defaultQuery: () => ({
      postCode: '',
      postName: '',
      disabled: '' as '' | 'false' | 'true'
    }),
    fetcher: (q) =>
      fetchPostPage({
        postCode: q.postCode || undefined,
        postName: q.postName || undefined,
        disabled: q.disabled === '' ? undefined : q.disabled === 'true',
        pageNum: q.pageNum,
        pageSize: q.pageSize
      }),
    errorText: '加载岗位列表失败'
  })

const drawerVisible = ref(false)
const isEdit = ref(false)
const saving = ref(false)

const form = reactive({
  id: '',
  postCode: '',
  postName: '',
  sortNo: 10,
  disabled: false,
  remark: ''
})

function openCreate() {
  isEdit.value = false
  form.id = ''
  form.postCode = ''
  form.postName = ''
  form.sortNo = (total.value + 1) * 10
  form.disabled = false
  form.remark = ''
  drawerVisible.value = true
}

function openEdit(row: PostRecord) {
  isEdit.value = true
  form.id = row.id
  form.postCode = row.postCode
  form.postName = row.postName
  form.sortNo = row.sortNo
  form.disabled = row.disabled
  form.remark = row.remark
  drawerVisible.value = true
}

async function handleSave() {
  if (!form.postCode.trim() || !form.postName.trim()) {
    ElMessage.warning('请填写岗位编码和岗位名称')
    return
  }
  saving.value = true
  try {
    const payload = {
      id: isEdit.value ? form.id : undefined,
      postCode: form.postCode.trim(),
      postName: form.postName.trim(),
      sortNo: form.sortNo,
      disabled: form.disabled,
      remark: form.remark.trim()
    }
    if (isEdit.value) {
      await updatePostApi(payload)
      ElMessage.success('岗位已更新')
    } else {
      await savePostApi(payload)
      ElMessage.success('岗位新增成功')
    }
    drawerVisible.value = false
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  } finally {
    saving.value = false
  }
}

function handleDelete(row: PostRecord) {
  confirmDelete(`${row.postName} (${row.postCode})`, () => deletePostApi(row.id))
}
</script>

<template>
  <FaPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="岗位管理"
    :total="total"
    show-pager
    :columns="POST_COLUMNS"
    storage-key="sys-post-list"
    :refreshing="loading"
    @page-change="loadTable"
    @refresh="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.postCode"
        placeholder="岗位编码..."
        clearable
        style="width: 170px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.postName"
        placeholder="岗位名称..."
        clearable
        style="width: 170px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.disabled" placeholder="岗位状态" clearable style="width: 130px">
        <el-option label="正常" value="false" />
        <el-option label="停用" value="true" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button v-perm="'sys:post:add'" type="primary" @click="openCreate">+ 新增岗位</el-button>
    </template>

    <template #default="{ tableSize, isColVisible }">
      <el-table v-loading="loading" :data="list" :size="tableSize" height="100%" stripe>
        <el-table-column v-if="isColVisible('postCode')" prop="postCode" label="岗位编码" width="160">
          <template #default="{ row }">
            <span v-copy="row.postCode" class="fa-mono post-code" title="点击复制编码">
              {{ row.postCode }}
            </span>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('postName')" prop="postName" label="岗位名称" min-width="150" />
        <el-table-column v-if="isColVisible('sortNo')" prop="sortNo" label="排序" width="90" align="center" />
        <el-table-column
          v-if="isColVisible('userCount')"
          prop="userCount"
          label="关联人数"
          width="110"
          align="center"
        >
          <template #default="{ row }">
            <el-tag size="small" :type="row.userCount > 0 ? 'primary' : 'info'" effect="light">
              {{ row.userCount }} 人
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('disabled')" label="状态" width="96" align="center">
          <template #default="{ row }">
            <el-tag :type="row.disabled ? 'danger' : 'success'" effect="light">
              {{ row.disabled ? '停用' : '正常' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isColVisible('remark')"
          prop="remark"
          label="职责说明"
          min-width="200"
          show-overflow-tooltip
        />
        <el-table-column v-if="isColVisible('createTime')" prop="createTime" label="创建时间" width="175" />
        <el-table-column label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-button v-perm="'sys:post:edit'" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-perm="'sys:post:delete'" link type="danger" @click="handleDelete(row)">
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>

    <template #extra>
      <el-drawer v-model="drawerVisible" :title="isEdit ? '编辑岗位' : '新增岗位'" size="440px">
        <el-form label-position="top">
          <el-form-item label="岗位编码" required>
            <el-input v-model="form.postCode" placeholder="如：DEPT_MGR / TECH_LEAD" />
          </el-form-item>
          <el-form-item label="岗位名称" required>
            <el-input v-model="form.postName" placeholder="如：部门经理 / 技术负责人" />
          </el-form-item>
          <el-form-item label="排序号">
            <el-input-number v-model="form.sortNo" :min="0" :max="9999" style="width: 100%" />
          </el-form-item>
          <el-form-item label="状态">
            <el-switch v-model="form.disabled" active-text="停用" inactive-text="正常" />
          </el-form-item>
          <el-form-item label="职责说明">
            <el-input v-model="form.remark" type="textarea" :rows="3" placeholder="岗位职责与审批场景备注" />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="drawerVisible = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
        </template>
      </el-drawer>
    </template>
  </FaPageShell>
</template>

<style lang="scss" scoped>
.post-code {
  cursor: pointer;
  font-weight: 600;
  color: var(--fa-primary);
}
</style>
