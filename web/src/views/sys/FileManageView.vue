<script setup lang="ts">
import { ElMessage } from 'element-plus'
import { deleteFileApi, fetchFilePage, type FileRecord } from '@/api/system'
import SlimUpload from '@/components/common/SlimUpload.vue'
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import { useTablePage } from '@/composables/useTablePage'

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =
  useTablePage({
    defaultQuery: () => ({ originalName: '', category: '' }),
    fetcher: (q) => fetchFilePage(q),
    errorText: '加载文件列表失败'
  })

function isImage(row: FileRecord) {
  return (row.contentType || '').startsWith('image/')
}

function formatSize(bytes: number) {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}

async function copyUrl(url: string) {
  const full = url.startsWith('http') ? url : `${window.location.origin}${url}`
  try {
    await navigator.clipboard.writeText(full)
    ElMessage.success('访问地址已复制')
  } catch {
    ElMessage.info(full)
  }
}
</script>

<template>
  <SlimPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="文件管理"
    :total="total"
    show-pager
    @page-change="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.originalName"
        placeholder="文件名称..."
        clearable
        style="width: 210px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.category" placeholder="文件分类" clearable style="width: 140px">
        <el-option label="通用附件" value="general" />
        <el-option label="用户头像" value="avatar" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <SlimUpload
        v-perm="'sys:file:upload'"
        mode="button"
        button-text="+ 上传文件"
        :category="query.category || 'general'"
        @uploaded="loadTable"
      />
    </template>

    <el-table v-loading="loading" :data="list" height="100%" style="width: 100%" stripe>
      <el-table-column label="预览" width="90">
        <template #default="{ row }">
          <el-image
            v-if="isImage(row)"
            :src="row.fileUrl"
            :preview-src-list="[row.fileUrl]"
            preview-teleported
            fit="cover"
            style="width: 44px; height: 44px; border-radius: 6px"
          />
          <el-tag v-else type="info" effect="light">文件</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="originalName" label="文件名" min-width="200" show-overflow-tooltip />
      <el-table-column prop="category" label="分类" width="110">
        <template #default="{ row }">
          <el-tag effect="light">
            {{
              row.category === 'avatar'
                ? '用户头像'
                : row.category === 'general' || !row.category
                  ? '通用附件'
                  : row.category
            }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="存储方式" width="110">
        <template #default="{ row }">
          <el-tag type="info" effect="light">{{ row.storageType === 'S3' ? '对象存储' : '本地存储' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="大小" width="110">
        <template #default="{ row }">
          <span class="slim-mono">{{ formatSize(row.fileSize) }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="上传时间" width="170">
        <template #default="{ row }">
          <span class="slim-mono">{{ row.createTime }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="190" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="copyUrl(row.fileUrl)">复制链接</el-button>
          <el-button link type="primary" tag="a" :href="row.fileUrl" target="_blank">查看</el-button>
          <el-button
            v-perm="'sys:file:delete'"
            link
            type="danger"
            @click="confirmDelete(row.originalName, () => deleteFileApi(row.id))"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>
  </SlimPageShell>
</template>
