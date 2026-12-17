<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { CopyDocument, Download, Refresh } from '@element-plus/icons-vue'
import {
  downloadCodegenZipApi,
  previewCodegenApi,
  type CodegenPreviewResult,
  type ResourceRecord
} from '@/api/cmpt'

const visible = ref(false)
const loading = ref(false)
const downloading = ref(false)
const activeFileIdx = ref(0)
const currentRes = ref<ResourceRecord | null>(null)
const preview = ref<CodegenPreviewResult | null>(null)

const cfg = reactive({
  packageName: 'com.slimadmin.biz',
  moduleName: '',
  className: '',
  businessName: '',
  routePath: '',
  permPrefix: '',
  author: 'SlimAdmin'
})

const activeFile = computed(() => preview.value?.files[activeFileIdx.value] || null)

async function open(res: ResourceRecord) {
  currentRes.value = res
  preview.value = null
  activeFileIdx.value = 0
  cfg.packageName = 'com.slimadmin.biz'
  cfg.moduleName = ''
  cfg.className = ''
  cfg.businessName = res.resName
  cfg.routePath = ''
  cfg.permPrefix = ''
  visible.value = true
  await runPreview(true)
}

async function runPreview(syncDefaults = false) {
  if (!currentRes.value) return
  loading.value = true
  try {
    const result = await previewCodegenApi(currentRes.value.id, {
      packageName: cfg.packageName || undefined,
      moduleName: cfg.moduleName || undefined,
      className: cfg.className || undefined,
      businessName: cfg.businessName || undefined,
      routePath: cfg.routePath || undefined,
      permPrefix: cfg.permPrefix || undefined,
      author: cfg.author || undefined
    })
    preview.value = result
    if (syncDefaults) {
      cfg.packageName = result.packageName
      cfg.moduleName = result.moduleName
      cfg.className = result.className
      cfg.businessName = result.businessName
      cfg.routePath = result.routePath
      cfg.permPrefix = result.permPrefix
    }
    if (activeFileIdx.value >= result.files.length) {
      activeFileIdx.value = 0
    }
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '代码生成预览失败')
  } finally {
    loading.value = false
  }
}

async function handleDownloadZip() {
  if (!currentRes.value) return
  downloading.value = true
  try {
    await downloadCodegenZipApi(
      currentRes.value.id,
      {
        packageName: cfg.packageName || undefined,
        moduleName: cfg.moduleName || undefined,
        className: cfg.className || undefined,
        businessName: cfg.businessName || undefined,
        routePath: cfg.routePath || undefined,
        permPrefix: cfg.permPrefix || undefined,
        author: cfg.author || undefined
      },
      `slim-admin-codegen-${cfg.className || 'module'}.zip`
    )
    ElMessage.success('代码包下载已开始')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '下载 ZIP 失败')
  } finally {
    downloading.value = false
  }
}

defineExpose({ open })
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="`轻量代码生成 · ${currentRes?.resName || ''}`"
    width="1060px"
    top="5vh"
    destroy-on-close
  >
    <div class="cg-layout">
      <!-- 顶部生成参数条 -->
      <div class="cg-config">
        <div class="cg-field">
          <label>Java 包名</label>
          <el-input v-model="cfg.packageName" size="small" placeholder="com.slimadmin.biz" />
        </div>
        <div class="cg-field">
          <label>模块编码</label>
          <el-input v-model="cfg.moduleName" size="small" placeholder="如：order" />
        </div>
        <div class="cg-field">
          <label>实体类名</label>
          <el-input v-model="cfg.className" size="small" placeholder="如：BizOrder" />
        </div>
        <div class="cg-field">
          <label>业务中文名</label>
          <el-input v-model="cfg.businessName" size="small" placeholder="如：订单管理" />
        </div>
        <div class="cg-field">
          <label>前端路由</label>
          <el-input v-model="cfg.routePath" size="small" placeholder="/order/biz-order" />
        </div>
        <div class="cg-field">
          <label>权限前缀</label>
          <el-input v-model="cfg.permPrefix" size="small" placeholder="order:bizorder" />
        </div>
        <div class="cg-actions">
          <el-button size="small" :icon="Refresh" :loading="loading" @click="runPreview(false)">
            刷新预览
          </el-button>
          <el-button
            size="small"
            type="primary"
            :icon="Download"
            :loading="downloading"
            @click="handleDownloadZip"
          >
            下载 ZIP（7 文件）
          </el-button>
        </div>
      </div>

      <!-- 下方代码预览区 -->
      <div v-loading="loading" class="cg-body">
        <aside class="cg-file-list">
          <button
            v-for="(f, idx) in preview?.files || []"
            :key="f.filePath"
            type="button"
            class="cg-file-item"
            :class="{ active: idx === activeFileIdx }"
            @click="activeFileIdx = idx"
          >
            <span class="cg-file-name">{{ f.fileName }}</span>
            <span class="cg-file-lang">{{ f.language }}</span>
          </button>
        </aside>

        <div class="cg-code-pane">
          <div v-if="activeFile" class="cg-code-head">
            <span class="slim-mono cg-file-path">{{ activeFile.filePath }}</span>
            <el-button v-copy="activeFile.content" size="small" link class="cg-copy-btn" :icon="CopyDocument">
              复制当前文件
            </el-button>
          </div>
          <pre class="cg-pre"><code>{{ activeFile?.content || '正在生成代码预览...' }}</code></pre>
        </div>
      </div>
    </div>
  </el-dialog>
</template>

<style lang="scss" scoped>
.cg-layout {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.cg-config {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px 14px;
  padding: 12px 14px;
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  border-radius: var(--slim-radius);
}

.cg-field {
  display: flex;
  flex-direction: column;
  gap: 4px;

  label {
    font-size: 12px;
    font-weight: 600;
    color: var(--slim-text-secondary);
  }
}

.cg-actions {
  grid-column: 1 / -1;
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 4px;
}

.cg-body {
  display: grid;
  grid-template-columns: 230px minmax(0, 1fr);
  gap: 12px;
  height: 460px;
}

.cg-file-list {
  border: 1px solid var(--slim-border);
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  padding: 8px;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.cg-file-item {
  width: 100%;
  border: 1px solid transparent;
  border-radius: calc(var(--slim-radius) * 0.75);
  background: transparent;
  padding: 8px 10px;
  text-align: left;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  color: var(--slim-text-primary);
  font-family: var(--slim-font-sans);
  font-size: 13px;
  transition:
    background-color 0.15s ease,
    border-color 0.15s ease;

  &:hover {
    background: var(--slim-bg-surface);
  }

  &.active {
    background: var(--slim-bg-surface);
    border-color: var(--slim-primary);
    color: var(--slim-primary);
    font-weight: 600;
  }
}

.cg-file-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cg-file-lang {
  font-size: 11px;
  color: var(--slim-text-muted);
  text-transform: uppercase;
  flex-shrink: 0;
}

.cg-code-pane {
  border: 1px solid var(--slim-border);
  border-radius: var(--slim-radius);
  overflow: hidden;
  display: flex;
  flex-direction: column;
  background: #0f172a;
}

.cg-code-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 14px;
  background: #1e293b;
  border-bottom: 1px solid rgba(148, 163, 184, 0.2);
}

.cg-file-path {
  font-size: 12px;
  color: #cbd5e1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cg-copy-btn {
  color: #93c5fd !important;

  &:hover {
    color: #dbeafe !important;
  }
}

.cg-pre {
  margin: 0;
  flex: 1;
  padding: 14px 16px;
  overflow: auto;
  font-family: 'Cascadia Mono', 'Consolas', monospace;
  font-size: 12.5px;
  line-height: 1.6;
  color: #e2e8f0;
  white-space: pre;
}
</style>
