<script setup lang="ts">
import { ref, watch } from 'vue'
import { ElMessage, type UploadFile, type UploadInstance, type UploadRawFile } from 'element-plus'
import type { ExcelImportResult } from '@/utils/excel'

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    title: string
    hint?: string
    allowUpdate?: boolean
    downloadTemplate: () => Promise<void>
    uploadFile: (file: File, updateExisting: boolean) => Promise<ExcelImportResult>
  }>(),
  {
    hint: '请先下载标准导入模板，按表头要求填写数据后再上传。',
    allowUpdate: false
  }
)

const emit = defineEmits<{
  (e: 'update:modelValue', val: boolean): void
  (e: 'success', res: ExcelImportResult): void
}>()

const uploadRef = ref<UploadInstance>()
const selectedFile = ref<File | null>(null)
const updateExisting = ref(false)
const downloading = ref(false)
const importing = ref(false)
const result = ref<ExcelImportResult | null>(null)

watch(
  () => props.modelValue,
  (visible) => {
    if (visible) {
      selectedFile.value = null
      updateExisting.value = false
      result.value = null
      uploadRef.value?.clearFiles()
    }
  }
)

function close() {
  emit('update:modelValue', false)
}

function validateFile(raw: File): boolean {
  const name = raw.name.toLowerCase()
  if (!name.endsWith('.xlsx') && !name.endsWith('.xls')) {
    ElMessage.warning('仅支持上传 .xlsx 或 .xls 格式的 Excel 文件')
    return false
  }
  if (raw.size > 10 * 1024 * 1024) {
    ElMessage.warning('单个导入文件大小不能超过 10 MB')
    return false
  }
  return true
}

function handleFileChange(file: UploadFile) {
  const raw = file.raw
  if (!raw) return
  if (!validateFile(raw)) {
    uploadRef.value?.clearFiles()
    selectedFile.value = null
    return
  }
  selectedFile.value = raw
  result.value = null
}

function handleExceed(files: File[]) {
  const next = files[0] as UploadRawFile | undefined
  if (!next || !validateFile(next)) return
  uploadRef.value?.clearFiles()
  uploadRef.value?.handleStart(next)
  selectedFile.value = next
  result.value = null
}

function handleRemove() {
  selectedFile.value = null
}

async function handleDownloadTemplate() {
  downloading.value = true
  try {
    await props.downloadTemplate()
    ElMessage.success('导入模板已开始下载')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '下载模板失败')
  } finally {
    downloading.value = false
  }
}

async function handleSubmit() {
  if (!selectedFile.value) {
    ElMessage.warning('请先选择需要导入的 Excel 文件')
    return
  }
  importing.value = true
  try {
    const res = await props.uploadFile(selectedFile.value, props.allowUpdate && updateExisting.value)
    result.value = res
    const changed = res.createdCount + res.updatedCount
    if (changed > 0) {
      emit('success', res)
    }
    if (res.totalRows === 0) {
      ElMessage.warning('未检测到可导入的数据行')
    } else if (res.failedCount === 0 && res.skippedCount === 0) {
      ElMessage.success(`导入完成：新增 ${res.createdCount} 条，更新 ${res.updatedCount} 条`)
    } else {
      ElMessage.warning(
        `导入完成：新增 ${res.createdCount} 条，更新 ${res.updatedCount} 条，跳过 ${res.skippedCount} 条，失败 ${res.failedCount} 条`
      )
    }
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '导入失败')
  } finally {
    importing.value = false
  }
}
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    :title="title"
    width="640px"
    destroy-on-close
    @update:model-value="(val: boolean) => emit('update:modelValue', val)"
  >
    <div class="import-body">
      <div class="tpl-banner">
        <div class="tpl-text">
          <div class="tpl-title">第一步：下载标准导入模板</div>
          <div class="tpl-desc">{{ hint }}</div>
        </div>
        <el-button :loading="downloading" @click="handleDownloadTemplate">
          <el-icon v-if="!downloading" style="margin-right: 6px"><Download /></el-icon>
          <span>下载模板</span>
        </el-button>
      </div>

      <el-upload
        ref="uploadRef"
        drag
        action="#"
        :auto-upload="false"
        :limit="1"
        accept=".xlsx,.xls"
        :on-change="handleFileChange"
        :on-exceed="handleExceed"
        :on-remove="handleRemove"
        class="import-uploader"
      >
        <el-icon class="upload-ico"><UploadFilled /></el-icon>
        <div class="upload-main">
          将 Excel 文件拖到此处，或
          <em>点击选择文件</em>
        </div>
        <div class="upload-sub">支持 .xlsx / .xls 格式，单次最多 5000 条，文件不超过 10 MB</div>
      </el-upload>

      <div v-if="allowUpdate" class="opt-row">
        <el-checkbox v-model="updateExisting">已存在相同编号/账号数据时覆盖更新</el-checkbox>
      </div>

      <div v-if="result" class="result-panel">
        <div class="result-summary">
          <div class="sum-item">
            <span class="sum-k">总计</span>
            <strong class="sum-v slim-mono">{{ result.totalRows }}</strong>
          </div>
          <div class="sum-item is-ok">
            <span class="sum-k">新增</span>
            <strong class="sum-v slim-mono">{{ result.createdCount }}</strong>
          </div>
          <div class="sum-item is-primary">
            <span class="sum-k">更新</span>
            <strong class="sum-v slim-mono">{{ result.updatedCount }}</strong>
          </div>
          <div class="sum-item is-warn">
            <span class="sum-k">跳过</span>
            <strong class="sum-v slim-mono">{{ result.skippedCount }}</strong>
          </div>
          <div class="sum-item is-danger">
            <span class="sum-k">失败</span>
            <strong class="sum-v slim-mono">{{ result.failedCount }}</strong>
          </div>
        </div>

        <div v-if="result.errors.length" class="err-table-wrap">
          <div class="err-title">未导入明细（共 {{ result.errors.length }} 条）</div>
          <el-table :data="result.errors" max-height="220" border stripe style="width: 100%">
            <el-table-column prop="rowNum" label="行号" width="76" align="center">
              <template #default="{ row }">
                <span class="slim-mono">第 {{ row.rowNum }} 行</span>
              </template>
            </el-table-column>
            <el-table-column prop="key" label="标识" width="130" show-overflow-tooltip>
              <template #default="{ row }">
                <span class="slim-mono">{{ row.key }}</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="84" align="center">
              <template #default="{ row }">
                <el-tag :type="row.type === 'SKIPPED' ? 'warning' : 'danger'" effect="light">
                  {{ row.type === 'SKIPPED' ? '跳过' : '失败' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="reason" label="原因说明" min-width="200" show-overflow-tooltip />
          </el-table>
        </div>
      </div>
    </div>

    <template #footer>
      <el-button @click="close">取消</el-button>
      <el-button type="primary" :loading="importing" :disabled="!selectedFile" @click="handleSubmit">
        保存
      </el-button>
    </template>
  </el-dialog>
</template>

<style lang="scss" scoped>
.import-body {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.tpl-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 12px 14px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
}

.tpl-text {
  min-width: 0;
  flex: 1;
}

.tpl-title {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--slim-text-primary);
}

.tpl-desc {
  margin-top: 3px;
  font-size: 12.5px;
  color: var(--slim-text-secondary);
  line-height: 1.5;
}

.import-uploader :deep(.el-upload-dragger) {
  padding: 22px 16px;
  border-radius: var(--slim-radius);
  border-color: var(--slim-border-strong);
  background: var(--slim-bg-surface);
}

.import-uploader :deep(.el-upload-dragger:hover) {
  border-color: var(--slim-primary);
  background: var(--slim-primary-soft);
}

.upload-ico {
  font-size: 36px;
  color: var(--slim-primary);
  margin-bottom: 6px;
}

.upload-main {
  font-size: 14px;
  color: var(--slim-text-primary);
}

.upload-main em {
  color: var(--slim-primary);
  font-style: normal;
  font-weight: 600;
}

.upload-sub {
  margin-top: 4px;
  font-size: 12.5px;
  color: var(--slim-text-muted);
}

.opt-row {
  display: flex;
  align-items: center;
}

.result-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding-top: 4px;
}

.result-summary {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 8px;
}

.sum-item {
  padding: 8px 10px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
}

.sum-k {
  font-size: 12px;
  color: var(--slim-text-muted);
}

.sum-v {
  font-size: 17px;
  color: var(--slim-text-primary);
}

.sum-item.is-ok .sum-v {
  color: var(--slim-success);
}

.sum-item.is-primary .sum-v {
  color: var(--slim-primary);
}

.sum-item.is-warn .sum-v {
  color: var(--slim-warning);
}

.sum-item.is-danger .sum-v {
  color: var(--slim-danger);
}

.err-table-wrap {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.err-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--slim-text-secondary);
}
</style>
