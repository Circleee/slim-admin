<script setup lang="ts">
import { onMounted, onUnmounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  copyFlowDefApi,
  deleteFlowCategoryApi,
  deleteFlowDefApi,
  fetchFlowCategories,
  fetchFlowDefPage,
  fetchFlowVersions,
  publishFlowDefApi,
  saveFlowCategoryApi,
  toggleFlowDefStatusApi,
  updateFlowCategoryApi,
  type FlowCategoryRecord,
  type FlowDefSummary
} from '@/api/flow'
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import { useTablePage } from '@/composables/useTablePage'

const router = useRouter()
const categories = ref<FlowCategoryRecord[]>([])

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery } = useTablePage({
  defaultQuery: () => ({ flowName: '', flowCode: '', catId: '', isPublish: '' as '' | '0' | '1' }),
  fetcher: (q) =>
    fetchFlowDefPage({
      flowName: q.flowName,
      flowCode: q.flowCode,
      catId: q.catId || undefined,
      isPublish: q.isPublish === '' ? undefined : Number(q.isPublish),
      pageNum: q.pageNum,
      pageSize: q.pageSize
    }),
  errorText: '加载流程模型失败'
})

async function loadCategories() {
  try {
    categories.value = await fetchFlowCategories(true)
  } catch {
    categories.value = []
  }
}

function openCreate() {
  const resolved = router.resolve('/flow/design')
  window.open(resolved.href, '_blank', 'noopener')
}

function openDesign(row: FlowDefSummary) {
  const resolved = router.resolve(`/flow/design/${row.defId}`)
  window.open(resolved.href, '_blank', 'noopener')
}

async function handlePublishRow(row: FlowDefSummary) {
  try {
    await publishFlowDefApi(row.defId)
    ElMessage.success('发布成功')
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '发布失败')
  }
}

async function handleCopyRow(row: FlowDefSummary) {
  try {
    await copyFlowDefApi(row.defId)
    ElMessage.success('已复制为新草稿流程')
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '复制失败')
  }
}

async function handleToggleActive(row: FlowDefSummary) {
  const nextActive = row.activityStatus !== 1
  try {
    await toggleFlowDefStatusApi(row.defId, nextActive)
    ElMessage.success(nextActive ? '已启用流程' : '已挂起流程')
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '操作失败')
  }
}

async function handleDeleteRow(row: FlowDefSummary) {
  try {
    await ElMessageBox.confirm(`确认删除流程模型「${row.flowName}」吗？`, '删除确认', {
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await deleteFlowDefApi(row.defId)
    ElMessage.success('删除成功')
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '删除失败')
  }
}

// ===== 历史版本抽屉 =====
const versionDrawer = ref(false)
const versionList = ref<FlowDefSummary[]>([])
async function openVersions(row: FlowDefSummary) {
  try {
    versionList.value = await fetchFlowVersions(row.flowCode)
    versionDrawer.value = true
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载版本列表失败')
  }
}

// ===== 流程分类弹窗 =====
const catDialog = ref(false)
const catForm = reactive({ id: '', catCode: '', catName: '', sortNo: 10 })
function openCatDialog() {
  Object.assign(catForm, { id: '', catCode: '', catName: '', sortNo: (categories.value.length + 1) * 10 })
  catDialog.value = true
}
function editCat(c: FlowCategoryRecord) {
  Object.assign(catForm, { id: c.id, catCode: c.catCode, catName: c.catName, sortNo: c.sortNo })
}
async function submitCat() {
  if (!catForm.catCode.trim() || !catForm.catName.trim()) {
    ElMessage.warning('请填写分类编码和名称')
    return
  }
  try {
    if (catForm.id) {
      await updateFlowCategoryApi({ ...catForm })
    } else {
      await saveFlowCategoryApi({ ...catForm })
    }
    ElMessage.success('保存成功')
    Object.assign(catForm, { id: '', catCode: '', catName: '', sortNo: (categories.value.length + 2) * 10 })
    await loadCategories()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  }
}
async function removeCat(c: FlowCategoryRecord) {
  try {
    await deleteFlowCategoryApi(c.id)
    ElMessage.success('删除成功')
    await loadCategories()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '删除失败')
  }
}

// 从新标签页设计器切回列表时自动刷新
function onWindowFocus() {
  void loadTable()
}

onMounted(() => {
  void loadCategories()
  window.addEventListener('focus', onWindowFocus)
})

onUnmounted(() => {
  window.removeEventListener('focus', onWindowFocus)
})
</script>

<template>
  <SlimPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="流程模型管理"
    :total="total"
    show-pager
    @page-change="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.flowName"
        placeholder="流程名称..."
        clearable
        style="width: 170px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.flowCode"
        placeholder="流程编码..."
        clearable
        style="width: 170px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.catId" placeholder="全部分类" clearable style="width: 150px">
        <el-option v-for="c in categories" :key="c.id" :label="c.catName" :value="c.id" />
      </el-select>
      <el-select v-model="query.isPublish" placeholder="发布状态" clearable style="width: 130px">
        <el-option label="已发布" value="1" />
        <el-option label="草稿" value="0" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button v-perm="'flow:def:add'" @click="openCatDialog">分类管理</el-button>
      <el-button v-perm="'flow:def:add'" type="primary" @click="openCreate">+ 新增流程模型</el-button>
    </template>

    <el-table v-loading="loading" :data="list" height="100%" style="width: 100%" stripe>
      <el-table-column prop="flowName" label="流程名称" min-width="160" />
      <el-table-column prop="flowCode" label="流程编码" min-width="160">
        <template #default="{ row }">
          <span class="slim-mono">{{ row.flowCode }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="catName" label="流程分类" width="120" />
      <el-table-column label="单据模式" width="115">
        <template #default="{ row }">
          <el-tag type="info" effect="light">
            {{
              row.bizType === 'CUSTOM_PAGE'
                ? '业务页面'
                : row.bizType === 'DYNAMIC_FORM'
                  ? '动态表单'
                  : '摘要单据'
            }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="version" label="版本" width="84">
        <template #default="{ row }">
          <span class="slim-mono">v{{ row.version }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="145">
        <template #default="{ row }">
          <div class="status-pair">
            <el-tag :type="row.isPublish === 1 ? 'success' : 'warning'" effect="light">
              {{ row.isPublish === 1 ? '已发布' : '草稿' }}
            </el-tag>
            <el-tag v-if="row.activityStatus === 0" type="danger" effect="light">已挂起</el-tag>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="updateTime" label="更新时间" width="168">
        <template #default="{ row }">
          <span class="slim-mono">{{ row.updateTime || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="295" fixed="right">
        <template #default="{ row }">
          <el-button v-perm="'flow:def:edit'" link type="primary" @click="openDesign(row)">
            流程设计
          </el-button>
          <el-button
            v-if="row.isPublish !== 1"
            v-perm="'flow:def:publish'"
            link
            type="success"
            @click="handlePublishRow(row)"
          >
            发布
          </el-button>
          <el-button link type="primary" @click="openVersions(row)">版本</el-button>
          <el-button v-perm="'flow:def:add'" link type="primary" @click="handleCopyRow(row)">复制</el-button>
          <el-button v-perm="'flow:def:edit'" link type="warning" @click="handleToggleActive(row)">
            {{ row.activityStatus === 1 ? '挂起' : '启用' }}
          </el-button>
          <el-button v-perm="'flow:def:delete'" link type="danger" @click="handleDeleteRow(row)">
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- 历史版本抽屉 -->
    <el-drawer v-model="versionDrawer" title="流程历史版本" size="560px">
      <el-table :data="versionList" stripe style="width: 100%">
        <el-table-column prop="version" label="版本" width="80">
          <template #default="{ row }">
            <span class="slim-mono">v{{ row.version }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.isPublish === 1 ? 'success' : 'info'" effect="light">
              {{ row.isPublish === 1 ? '生效中' : '历史/草稿' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="updateTime" label="更新时间" min-width="160" />
        <el-table-column label="操作" width="130">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              @click="
                () => {
                  versionDrawer = false
                  openDesign(row)
                }
              "
            >
              新窗口设计
            </el-button>
            <el-button
              v-if="row.isPublish !== 1"
              v-perm="'flow:def:publish'"
              link
              type="success"
              @click="handlePublishRow(row)"
            >
              发布
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-drawer>

    <!-- 分类管理弹窗 -->
    <el-dialog v-model="catDialog" title="流程分类管理" width="560px">
      <div class="cat-form-row">
        <el-input
          v-model="catForm.catCode"
          :disabled="Boolean(catForm.id)"
          placeholder="分类编码"
          style="width: 130px"
        />
        <el-input v-model="catForm.catName" placeholder="分类名称" style="flex: 1" />
        <el-input-number v-model="catForm.sortNo" :min="0" style="width: 110px" />
        <el-button type="primary" @click="submitCat">保存</el-button>
      </div>
      <el-table :data="categories" stripe style="width: 100%; margin-top: 14px" max-height="300">
        <el-table-column prop="catCode" label="编码" width="120" />
        <el-table-column prop="catName" label="分类名称" min-width="140" />
        <el-table-column prop="sortNo" label="排序" width="80" />
        <el-table-column label="操作" width="120">
          <template #default="{ row }">
            <el-button link type="primary" @click="editCat(row)">编辑</el-button>
            <el-button link type="danger" @click="removeCat(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="catDialog = false">取消</el-button>
      </template>
    </el-dialog>
  </SlimPageShell>
</template>

<style lang="scss" scoped>
.status-pair {
  display: inline-flex;
  gap: 6px;
}
.cat-form-row {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
