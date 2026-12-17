<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  deleteOrgApi,
  downloadOrgImportTemplate,
  exportOrgsExcel,
  fetchAreaTree,
  fetchOrgPage,
  importOrgsExcel,
  saveOrgApi,
  updateOrgApi,
  type AreaNode,
  type OrgRecord
} from '@/api/system'
import SlimDictSelect from '@/components/common/SlimDictSelect.vue'
import SlimExcelImportDialog from '@/components/common/SlimExcelImportDialog.vue'
import SlimPagination from '@/components/common/SlimPagination.vue'
import SlimOrgTreeSelect from '@/components/common/SlimOrgTreeSelect.vue'
import { useTablePage } from '@/composables/useTablePage'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()
const areaTree = ref<AreaNode[]>([])
const treeLoading = ref(false)
let treeSeq = 0
const saving = ref(false)
const exporting = ref(false)
const importVisible = ref(false)
const activeArea = ref({ id: 'ALL', code: '', name: '全部区域' })

const flatAreaOptions = computed(() => {
  const result: { code: string; name: string }[] = []
  const walk = (nodes: AreaNode[]) => {
    for (const n of nodes) {
      if (n.code) {
        result.push({ code: n.code, name: n.name })
      }
      if (n.children && n.children.length) walk(n.children)
    }
  }
  walk(areaTree.value)
  return result
})

const {
  list: orgList,
  total,
  loading,
  query,
  pageNum,
  pageSize,
  loadTable,
  handleSearch,
  resetQuery
} = useTablePage({
  defaultQuery: () => ({ orgCode: '', orgName: '' }),
  fetcher: (params) => fetchOrgPage({ ...params, areaCode: activeArea.value.code }),
  errorText: '加载机构列表失败'
})

const drawerVisible = ref(false)
const isEdit = ref(false)
const form = reactive({
  id: '',
  parentId: '',
  orgCode: '',
  orgName: '',
  areaCode: '',
  areaName: '',
  orgType: '部门',
  shortName: '',
  disabled: false
})

async function loadTree() {
  const seq = ++treeSeq
  treeLoading.value = true
  try {
    const tree = await fetchAreaTree()
    if (seq === treeSeq) areaTree.value = tree
  } catch (err: unknown) {
    if (seq !== treeSeq) return
    const msg = err instanceof Error ? err.message : '加载行政区划树失败'
    if (msg) ElMessage.error(msg)
  } finally {
    if (seq === treeSeq) treeLoading.value = false
  }
}

function handleNodeClick(node: AreaNode) {
  activeArea.value = { id: node.id, code: node.code, name: node.name }
  orgList.value = []
  total.value = 0
  void handleSearch()
}

function openCreate() {
  isEdit.value = false
  form.id = ''
  form.parentId = ''
  form.orgCode = ''
  form.orgName = ''
  const defaultArea =
    flatAreaOptions.value.find((a) => a.code === activeArea.value.code) || flatAreaOptions.value[0]
  form.areaCode = defaultArea?.code || ''
  form.areaName = defaultArea?.name || ''
  form.orgType = '部门'
  form.shortName = ''
  form.disabled = false
  drawerVisible.value = true
}

function openEdit(row: OrgRecord) {
  isEdit.value = true
  form.id = row.id
  form.parentId = row.parentId && row.parentId !== '0' ? row.parentId : ''
  form.orgCode = row.orgCode
  form.orgName = row.orgName
  form.areaCode = row.areaCode
  form.areaName = row.areaName
  form.orgType = row.orgType || ''
  form.shortName = row.shortName || ''
  form.disabled = row.disabled
  drawerVisible.value = true
}

function onAreaChange(code: string) {
  form.areaName = flatAreaOptions.value.find((a) => a.code === code)?.name || ''
}

async function submitForm() {
  if (!form.orgCode.trim() || !form.orgName.trim()) {
    ElMessage.warning('请填写机构编号与机构名称')
    return
  }
  saving.value = true
  try {
    const payload = {
      ...form,
      parentId: form.parentId || '0'
    }
    if (isEdit.value) {
      await updateOrgApi(payload)
      ElMessage.success('保存成功')
    } else {
      await saveOrgApi(payload)
      ElMessage.success('保存成功')
    }
    drawerVisible.value = false
    await Promise.all([loadTree(), loadTable()])
  } catch (err: unknown) {
    const msg = err instanceof Error ? err.message : '保存失败'
    if (msg) ElMessage.error(msg)
  } finally {
    saving.value = false
  }
}

async function handleDelete(row: OrgRecord) {
  try {
    await ElMessageBox.confirm(`确认删除机构「${row.orgName}」吗？`, '删除确认', {
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await deleteOrgApi(row.id)
    ElMessage.success('已删除')
    if (orgList.value.length === 1 && pageNum.value > 1) {
      pageNum.value -= 1
    }
    await Promise.all([loadTree(), loadTable()])
  } catch (err: unknown) {
    const msg = err instanceof Error ? err.message : '删除失败'
    if (msg) ElMessage.error(msg)
  }
}

async function handleExport() {
  exporting.value = true
  try {
    await exportOrgsExcel({
      areaCode: activeArea.value.code || undefined,
      orgCode: query.orgCode || undefined,
      orgName: query.orgName || undefined
    })
    ElMessage.success('导出文件已开始下载')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '导出失败')
  } finally {
    exporting.value = false
  }
}

async function handleImportSuccess() {
  await Promise.all([loadTree(), loadTable()])
}

function handleRefresh() {
  void Promise.all([loadTree(), loadTable()])
}

onMounted(loadTree)
</script>

<template>
  <div class="org-split">
    <div class="slim-card tree-panel">
      <div class="panel-head">
        <span class="slim-display-title panel-title">行政区划树</span>
      </div>
      <div v-loading="treeLoading" class="tree-body">
        <el-tree
          :data="areaTree"
          node-key="id"
          :current-node-key="activeArea.id"
          default-expand-all
          highlight-current
          :props="{ label: 'name', children: 'children' }"
          @node-click="handleNodeClick"
        >
          <template #default="{ data }">
            <div class="tree-node">
              <span>{{ data.name }}</span>
              <span class="slim-mono tree-cnt">{{ data.orgCount }}</span>
            </div>
          </template>
        </el-tree>
      </div>
    </div>

    <div class="right-col">
      <div class="slim-card filter-bar">
        <el-input
          v-model="query.orgCode"
          placeholder="机构编号..."
          clearable
          style="width: 185px"
          @keyup.enter="handleSearch"
        />
        <el-input
          v-model="query.orgName"
          placeholder="机构名称检索..."
          clearable
          style="width: 205px"
          @keyup.enter="handleSearch"
        />
        <el-button type="primary" @click="handleSearch">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <div class="toolbar-right">
          <el-button v-perm="'sys:org:list'" :loading="exporting" @click="handleExport">导出</el-button>
          <el-button v-perm="'sys:org:add'" @click="importVisible = true">导入</el-button>
          <el-button @click="handleRefresh">刷新数据</el-button>
          <el-button v-perm="'sys:org:add'" type="primary" @click="openCreate">+ 新增机构</el-button>
        </div>
      </div>

      <div class="slim-card table-wrap">
        <div class="panel-head">
          <span class="slim-display-title panel-title">组织机构 · {{ activeArea.name }}</span>
          <span class="panel-sub">共 {{ total }} 条</span>
        </div>
        <div class="table-body">
          <el-table v-loading="loading" :data="orgList" height="100%" style="width: 100%" stripe>
            <el-table-column prop="orgCode" label="机构编号" width="150">
              <template #default="{ row }">
                <span class="slim-mono">{{ row.orgCode }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="orgName" label="机构名称" min-width="200">
              <template #default="{ row }">
                <strong>{{ row.orgName }}</strong>
              </template>
            </el-table-column>
            <el-table-column prop="areaName" label="所属区域" width="120" />
            <el-table-column prop="orgType" label="机构类型" width="120" />
            <el-table-column prop="shortName" label="机构简称" width="120">
              <template #default="{ row }">
                <span>{{ row.shortName || '-' }}</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.disabled ? 'danger' : 'success'" effect="light">
                  {{ row.disabled ? '停用' : '正常' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="createTime" label="创建时间" width="160">
              <template #default="{ row }">
                <span class="slim-mono">{{ row.createTime }}</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="136" fixed="right">
              <template #default="{ row }">
                <el-button v-perm="'sys:org:edit'" link type="primary" @click="openEdit(row)">编辑</el-button>
                <el-button v-perm="'sys:org:delete'" link type="danger" @click="handleDelete(row)">
                  删除
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>
        <div class="table-pager">
          <SlimPagination
            v-model:page-num="pageNum"
            v-model:page-size="pageSize"
            :total="total"
            @change="loadTable"
          />
        </div>
      </div>
    </div>

    <el-drawer
      v-model="drawerVisible"
      :title="isEdit ? '编辑组织机构' : '新增组织机构'"
      size="440px"
      append-to-body
    >
      <el-form label-position="top">
        <el-form-item label="上级机构">
          <SlimOrgTreeSelect v-model="form.parentId" placeholder="留空表示顶级机构" />
        </el-form-item>
        <el-form-item label="机构编号" required>
          <el-input v-model="form.orgCode" :disabled="isEdit" placeholder="如：ORG-SZ-001" />
        </el-form-item>
        <el-form-item label="机构名称" required>
          <el-input v-model="form.orgName" placeholder="如：华南研发中心" />
        </el-form-item>
        <el-form-item label="所属区域">
          <el-select
            v-model="form.areaCode"
            clearable
            style="width: 100%"
            placeholder="请选择所属区域"
            @change="onAreaChange"
          >
            <el-option v-for="a in flatAreaOptions" :key="a.code" :label="a.name" :value="a.code" />
          </el-select>
        </el-form-item>
        <el-form-item label="机构类型">
          <SlimDictSelect v-model="form.orgType" dict-type="sys_org_type" placeholder="请选择机构类型" />
        </el-form-item>
        <el-form-item label="机构简称">
          <el-input v-model="form.shortName" placeholder="如：华南研发" />
        </el-form-item>
        <el-form-item v-if="isEdit" label="是否停用">
          <el-switch v-model="form.disabled" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="drawerVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
      </template>
    </el-drawer>

    <SlimExcelImportDialog
      v-model="importVisible"
      title="批量导入组织机构"
      hint="支持按「上级机构编号」自动建立层级关系；同一文件中请将上级机构排在子机构之前。"
      :allow-update="userStore.hasPerm('sys:org:edit')"
      :download-template="downloadOrgImportTemplate"
      :upload-file="importOrgsExcel"
      @success="handleImportSuccess"
    />
  </div>
</template>

<style lang="scss" scoped>
.org-split {
  display: grid;
  grid-template-columns: 240px 1fr;
  gap: 12px;
  height: 100%;
  min-height: 0;
}
.tree-panel {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
}
.panel-head {
  flex-shrink: 0;
  padding: 14px 18px;
  border-bottom: 1px solid var(--slim-border);
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.panel-title {
  font-size: 15.5px;
  font-weight: 600;
}
.panel-sub {
  font-size: 13px;
  color: var(--slim-text-muted);
}
.tree-body {
  padding: 8px;
  flex: 1;
  min-height: 0;
  overflow-y: auto;
}
.tree-node {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-right: 6px;
  font-size: 14px;
}
.tree-cnt {
  font-size: 13px;
  color: var(--slim-text-muted);
}
.right-col {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
  min-height: 0;
}
.filter-bar {
  flex-shrink: 0;
  padding: 14px 18px;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.toolbar-right {
  margin-left: auto;
  display: flex;
  gap: 8px;
}
.table-wrap {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.table-body {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}
.table-pager {
  flex-shrink: 0;
  padding: 10px 16px;
  border-top: 1px solid var(--slim-border);
}
</style>
