<script setup lang="ts">
import { ref } from 'vue'
import { deleteDialogApi, fetchDialogPage, type DialogSummary } from '@/api/cmpt'
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import { useTablePage } from '@/composables/useTablePage'
import DialogDesignerDrawer from './components/DialogDesignerDrawer.vue'
import DialogTestDialog from './components/DialogTestDialog.vue'

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =
  useTablePage<DialogSummary, { dialogName: string; dialogCode: string; selectionMode: string }>({
    defaultQuery: () => ({ dialogName: '', dialogCode: '', selectionMode: '' }),
    fetcher: (q) => fetchDialogPage(q),
    errorText: '加载选择弹窗列表失败'
  })

const designerRef = ref<InstanceType<typeof DialogDesignerDrawer> | null>(null)
const testDialogVisible = ref(false)
const testTarget = ref<DialogSummary | null>(null)

function openCreate() {
  designerRef.value?.openCreate()
}

function openEdit(row: DialogSummary) {
  designerRef.value?.openEdit(row)
}

function openTestDialog(row: DialogSummary) {
  testTarget.value = row
  testDialogVisible.value = true
}
</script>

<template>
  <SlimPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="自定义选择弹窗"
    :total="total"
    show-pager
    @page-change="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.dialogName"
        placeholder="弹窗名称..."
        clearable
        style="width: 190px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.dialogCode"
        placeholder="弹窗标识..."
        clearable
        style="width: 190px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.selectionMode" placeholder="选择模式" clearable style="width: 130px">
        <el-option label="单选" value="SINGLE" />
        <el-option label="多选" value="MULTIPLE" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button v-perm="'cmpt:dialog:add'" type="primary" @click="openCreate">+ 新增选择弹窗</el-button>
    </template>

    <el-table v-loading="loading" :data="list" height="100%" style="width: 100%" stripe>
      <el-table-column prop="dialogName" label="弹窗名称" min-width="180" show-overflow-tooltip />
      <el-table-column prop="dialogCode" label="弹窗标识" min-width="170" show-overflow-tooltip>
        <template #default="{ row }">
          <span class="slim-mono">{{ row.dialogCode }}</span>
        </template>
      </el-table-column>
      <el-table-column label="关联数据资源" min-width="170" show-overflow-tooltip>
        <template #default="{ row }">
          <el-tag :type="row.resType === 'SQL' ? 'warning' : 'info'" effect="light" style="margin-right: 6px">
            {{ row.resType === 'SQL' ? 'SQL' : '表' }}
          </el-tag>
          <span>{{ row.resName }}</span>
        </template>
      </el-table-column>
      <el-table-column label="选择模式" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="row.selectionMode === 'MULTIPLE' ? 'primary' : 'success'" effect="light">
            {{ row.selectionMode === 'MULTIPLE' ? '多选' : '单选' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="键值 / 显示字段" width="170">
        <template #default="{ row }">
          <span class="slim-mono">{{ row.valueField }} / {{ row.labelField }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="row.disabled ? 'danger' : 'success'" effect="light">
            {{ row.disabled ? '停用' : '启用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="说明" min-width="180" show-overflow-tooltip />
      <el-table-column label="操作" width="190" fixed="right">
        <template #default="{ row }">
          <el-button link type="success" :disabled="row.disabled" @click="openTestDialog(row)">
            测试弹窗
          </el-button>
          <el-button v-perm="'cmpt:dialog:edit'" link type="primary" @click="openEdit(row)">配置</el-button>
          <el-button
            v-perm="'cmpt:dialog:delete'"
            link
            type="danger"
            @click="confirmDelete(row.dialogName, () => deleteDialogApi(row.id))"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <template #extra>
      <DialogDesignerDrawer ref="designerRef" @saved="loadTable" />
      <DialogTestDialog v-model="testDialogVisible" :target="testTarget" />
    </template>
  </SlimPageShell>
</template>
