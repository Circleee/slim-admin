<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Delete, Document, Download, Picture, Plus, UploadFilled, ZoomIn } from '@element-plus/icons-vue'
import { commonUploadFileApi, resolveFileMetaApi, type FileRecord } from '@/api/system'

interface FileItemView {
  url: string
  name: string
  size: number
  contentType: string
}

const props = withDefaults(
  defineProps<{
    modelValue?: string | string[] | null
    mode?: 'file' | 'image' | 'avatar' | 'button'
    category?: string
    limit?: number
    maxSizeMb?: number
    accept?: string
    buttonText?: string
    drag?: boolean
    readonly?: boolean
    disabled?: boolean
    tip?: string
  }>(),
  {
    modelValue: () => [],
    mode: 'file',
    category: 'general',
    limit: 5,
    maxSizeMb: 10,
    accept: '',
    buttonText: '+ 上传文件',
    drag: false,
    readonly: false,
    disabled: false,
    tip: ''
  }
)

const emit = defineEmits<{
  (e: 'update:modelValue', value: string | string[]): void
  (e: 'change', value: string | string[]): void
  (e: 'uploaded', record: FileRecord): void
}>()

const uploading = ref(false)
const fileInputRef = ref<HTMLInputElement | null>(null)
const dragOver = ref(false)
const metaMap = ref<Record<string, FileItemView>>({})
const viewerVisible = ref(false)
const viewerIndex = ref(0)

const isSingleStringModel = computed(() => {
  if (props.mode === 'avatar') return true
  if (Array.isArray(props.modelValue)) return false
  return typeof props.modelValue === 'string' || props.limit === 1
})

const effectiveLimit = computed(() => (props.mode === 'avatar' ? 1 : Math.max(1, props.limit)))

const effectiveAccept = computed(() => {
  if (props.accept) return props.accept
  if (props.mode === 'image' || props.mode === 'avatar') {
    return 'image/png,image/jpeg,image/webp,image/gif'
  }
  return ''
})

const urls = computed<string[]>(() => {
  const val = props.modelValue
  if (!val) return []
  if (Array.isArray(val)) return val.filter((u) => typeof u === 'string' && u.trim().length > 0)
  return val.trim() ? [val.trim()] : []
})

const fileItems = computed<FileItemView[]>(() =>
  urls.value.map((url) => {
    const cached = metaMap.value[url]
    if (cached) return cached
    return {
      url,
      name: guessNameFromUrl(url),
      size: 0,
      contentType: guessImageByUrl(url) ? 'image/*' : ''
    }
  })
)

const imageUrls = computed(() => fileItems.value.filter((f) => isImageItem(f)).map((f) => f.url))

const canUploadMore = computed(() => {
  if (props.readonly || props.disabled) return false
  if (props.mode === 'avatar' || props.mode === 'button') return true
  return urls.value.length < effectiveLimit.value
})

watch(
  urls,
  async (list) => {
    const missing = list.filter((u) => !metaMap.value[u])
    if (!missing.length) return
    try {
      const records = await resolveFileMetaApi(missing)
      const next = { ...metaMap.value }
      for (const rec of records) {
        next[rec.fileUrl] = {
          url: rec.fileUrl,
          name: rec.originalName || guessNameFromUrl(rec.fileUrl),
          size: rec.fileSize || 0,
          contentType: rec.contentType || ''
        }
      }
      metaMap.value = next
    } catch {
      // 忽略元信息反查失败，回退文件名展示
    }
  },
  { immediate: true }
)

function guessNameFromUrl(url: string) {
  const clean = url.split('?')[0] || url
  const parts = clean.split('/')
  return decodeURIComponent(parts[parts.length - 1] || '未命名文件')
}

function guessImageByUrl(url: string) {
  return /\.(png|jpe?g|gif|webp|bmp|svg)(\?.*)?$/i.test(url)
}

function isImageItem(item: FileItemView) {
  return (item.contentType || '').startsWith('image/') || guessImageByUrl(item.url)
}

function formatSize(bytes: number) {
  if (!bytes || bytes <= 0) return ''
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}

function emitUrls(nextList: string[]) {
  const value: string | string[] = isSingleStringModel.value ? nextList[0] || '' : nextList
  emit('update:modelValue', value)
  emit('change', value)
}

function triggerSelect() {
  if (!canUploadMore.value || uploading.value) return
  fileInputRef.value?.click()
}

async function onInputChange(e: Event) {
  const input = e.target as HTMLInputElement
  const files = input.files ? Array.from(input.files) : []
  input.value = ''
  await handleFiles(files)
}

async function onDrop(e: DragEvent) {
  dragOver.value = false
  if (!canUploadMore.value || uploading.value) return
  const files = e.dataTransfer?.files ? Array.from(e.dataTransfer.files) : []
  await handleFiles(files)
}

async function handleFiles(files: File[]) {
  if (!files.length) return
  const imagesOnly = props.mode === 'image' || props.mode === 'avatar'
  const isButtonMode = props.mode === 'button'
  const remaining = isButtonMode || props.mode === 'avatar' ? 1 : effectiveLimit.value - urls.value.length
  const batch = files.slice(0, Math.max(1, remaining))
  if (files.length > batch.length && props.mode !== 'avatar' && !isButtonMode) {
    ElMessage.warning(`最多上传 ${effectiveLimit.value} 个文件，已自动截取前 ${batch.length} 个`)
  }

  uploading.value = true
  try {
    const nextUrls = props.mode === 'avatar' ? [] : [...urls.value]
    let uploadedCount = 0
    for (const file of batch) {
      if (imagesOnly && !file.type.startsWith('image/')) {
        ElMessage.warning(`「${file.name}」不是图片格式`)
        continue
      }
      if (file.size > props.maxSizeMb * 1024 * 1024) {
        ElMessage.warning(`「${file.name}」超过大小限制（${props.maxSizeMb} MB）`)
        continue
      }
      const saved = await commonUploadFileApi(file, props.category, imagesOnly)
      if (!isButtonMode) {
        metaMap.value = {
          ...metaMap.value,
          [saved.fileUrl]: {
            url: saved.fileUrl,
            name: saved.originalName,
            size: saved.fileSize,
            contentType: saved.contentType
          }
        }
        nextUrls.push(saved.fileUrl)
      }
      uploadedCount += 1
      emit('uploaded', saved)
    }
    if (uploadedCount > 0) {
      if (isButtonMode) {
        ElMessage.success('上传成功')
      } else {
        emitUrls(nextUrls)
      }
    }
  } catch (err: any) {
    if (err?.message) ElMessage.error(err.message)
    else if (err?.code !== 401) ElMessage.error('文件上传失败')
  } finally {
    uploading.value = false
  }
}

function removeAt(idx: number) {
  if (props.readonly || props.disabled) return
  const next = urls.value.filter((_, i) => i !== idx)
  emitUrls(next)
}

function previewImage(url: string) {
  const idx = imageUrls.value.indexOf(url)
  viewerIndex.value = idx >= 0 ? idx : 0
  viewerVisible.value = true
}
</script>

<template>
  <div class="fa-upload" :class="{ 'is-disabled': disabled }">
    <input
      ref="fileInputRef"
      type="file"
      class="fa-upload-hidden-input"
      :accept="effectiveAccept"
      :multiple="mode !== 'avatar' && mode !== 'button' && effectiveLimit > 1"
      @change="onInputChange"
    />

    <!-- 模式零：工具栏纯按钮触发（不维护已选回显列表，上传即通过 @uploaded 通知父级） -->
    <template v-if="mode === 'button'">
      <el-button type="primary" :loading="uploading" :disabled="disabled || readonly" @click="triggerSelect">
        {{ buttonText }}
      </el-button>
    </template>

    <!-- 模式一：头像上传 -->
    <template v-else-if="mode === 'avatar'">
      <div class="fa-avatar-wrap">
        <div
          class="fa-avatar-box"
          :class="{ 'is-clickable': canUploadMore }"
          v-loading="uploading"
          @click="triggerSelect"
        >
          <img v-if="fileItems[0]" :src="fileItems[0].url" class="fa-avatar-img" alt="头像" />
          <div v-else class="fa-avatar-placeholder">
            <el-icon :size="24"><Plus /></el-icon>
            <span>上传头像</span>
          </div>
          <div v-if="fileItems[0]" class="fa-avatar-mask" @click.stop>
            <el-icon class="fa-mask-btn" title="预览" @click="previewImage(fileItems[0].url)">
              <ZoomIn />
            </el-icon>
            <el-icon v-if="canUploadMore" class="fa-mask-btn" title="更换" @click="triggerSelect">
              <UploadFilled />
            </el-icon>
            <el-icon
              v-if="!readonly && !disabled"
              class="fa-mask-btn is-danger"
              title="移除"
              @click="removeAt(0)"
            >
              <Delete />
            </el-icon>
          </div>
        </div>
        <div v-if="tip" class="fa-upload-tip">{{ tip }}</div>
      </div>
    </template>

    <!-- 模式二：照片墙 -->
    <template v-else-if="mode === 'image'">
      <div class="fa-image-wall">
        <div v-for="(item, idx) in fileItems" :key="item.url" class="fa-image-tile">
          <img :src="item.url" :alt="item.name" class="fa-tile-img" />
          <div class="fa-tile-mask">
            <el-icon class="fa-mask-btn" title="预览大图" @click="previewImage(item.url)"><ZoomIn /></el-icon>
            <el-icon
              v-if="!readonly && !disabled"
              class="fa-mask-btn is-danger"
              title="移除"
              @click="removeAt(idx)"
            >
              <Delete />
            </el-icon>
          </div>
        </div>
        <div v-if="canUploadMore" class="fa-image-add" v-loading="uploading" @click="triggerSelect">
          <el-icon :size="22"><Plus /></el-icon>
          <span>上传图片</span>
        </div>
      </div>
      <div v-if="readonly && !fileItems.length" class="fa-empty-text">暂无图片</div>
      <div v-if="tip && !readonly" class="fa-upload-tip">{{ tip }}</div>
    </template>

    <!-- 模式三：通用附件列表 / 拖拽上传 -->
    <template v-else>
      <div
        v-if="!readonly && drag && canUploadMore"
        class="fa-dropzone"
        :class="{ 'is-dragover': dragOver }"
        v-loading="uploading"
        element-loading-text="正在上传..."
        @click="triggerSelect"
        @dragover.prevent="dragOver = true"
        @dragleave.prevent="dragOver = false"
        @drop.prevent="onDrop"
      >
        <el-icon :size="30" class="fa-dropzone-icon"><UploadFilled /></el-icon>
        <div class="fa-dropzone-title">
          将文件拖到此处，或
          <em>点击上传</em>
        </div>
        <div class="fa-dropzone-sub">
          {{ tip || `支持最多 ${effectiveLimit} 个附件，单个文件不超过 ${maxSizeMb} MB` }}
        </div>
      </div>

      <div v-else-if="!readonly" class="fa-file-trigger-row">
        <el-button
          type="primary"
          plain
          :icon="UploadFilled"
          :loading="uploading"
          :disabled="!canUploadMore"
          @click="triggerSelect"
        >
          上传附件
        </el-button>
        <span class="fa-upload-tip">
          {{ tip || `已上传 ${fileItems.length}/${effectiveLimit} 个，单文件不超过 ${maxSizeMb} MB` }}
        </span>
      </div>

      <div v-if="fileItems.length" class="fa-file-list">
        <div v-for="(item, idx) in fileItems" :key="item.url" class="fa-file-card">
          <div class="fa-file-left">
            <img
              v-if="isImageItem(item)"
              :src="item.url"
              class="fa-file-thumb"
              @click="previewImage(item.url)"
            />
            <div v-else class="fa-file-icon-box">
              <el-icon :size="18"><Document /></el-icon>
            </div>
            <div class="fa-file-meta">
              <div class="fa-file-name" :title="item.name">{{ item.name }}</div>
              <div v-if="item.size > 0" class="fa-file-size">{{ formatSize(item.size) }}</div>
            </div>
          </div>
          <div class="fa-file-actions">
            <el-button
              v-if="isImageItem(item)"
              link
              type="primary"
              :icon="Picture"
              @click="previewImage(item.url)"
            >
              预览
            </el-button>
            <el-button link type="primary" :icon="Download" tag="a" :href="item.url" target="_blank">
              下载
            </el-button>
            <el-button v-if="!readonly && !disabled" link type="danger" :icon="Delete" @click="removeAt(idx)">
              移除
            </el-button>
          </div>
        </div>
      </div>
      <div v-else-if="readonly" class="fa-empty-text">暂无附件</div>
    </template>

    <el-image-viewer
      v-if="viewerVisible && imageUrls.length"
      :url-list="imageUrls"
      :initial-index="viewerIndex"
      teleported
      @close="viewerVisible = false"
    />
  </div>
</template>

<style lang="scss" scoped>
.fa-upload {
  width: 100%;
}

.fa-upload-hidden-input {
  display: none;
}

.fa-upload-tip {
  font-size: 12.5px;
  color: var(--fa-text-muted);
  line-height: 1.5;
}

.fa-empty-text {
  font-size: 13px;
  color: var(--fa-text-muted);
}

/* 头像模式 */
.fa-avatar-wrap {
  display: flex;
  align-items: center;
  gap: 14px;
}

.fa-avatar-box {
  position: relative;
  width: 88px;
  height: 88px;
  border-radius: 12px;
  border: 1.5px dashed color-mix(in srgb, var(--fa-primary) 35%, var(--fa-border));
  background: var(--fa-bg-subtle);
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: border-color 0.2s;
}

.fa-avatar-box.is-clickable {
  cursor: pointer;
}

.fa-avatar-box.is-clickable:hover {
  border-color: var(--fa-primary);
}

.fa-avatar-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.fa-avatar-placeholder {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  color: var(--fa-text-muted);
  font-size: 12px;
}

.fa-avatar-mask {
  position: absolute;
  inset: 0;
  background: rgba(15, 23, 42, 0.56);
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  opacity: 0;
  transition: opacity 0.2s;
}

.fa-avatar-box:hover .fa-avatar-mask {
  opacity: 1;
}

/* 照片墙模式 */
.fa-image-wall {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.fa-image-tile {
  position: relative;
  width: 96px;
  height: 96px;
  border-radius: 8px;
  overflow: hidden;
  border: 1px solid var(--fa-border);
  background: var(--fa-bg-subtle);
}

.fa-tile-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.fa-tile-mask {
  position: absolute;
  inset: 0;
  background: rgba(15, 23, 42, 0.52);
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  opacity: 0;
  transition: opacity 0.2s;
}

.fa-image-tile:hover .fa-tile-mask {
  opacity: 1;
}

.fa-mask-btn {
  color: #fff;
  font-size: 18px;
  cursor: pointer;
  transition: transform 0.15s;
}

.fa-mask-btn:hover {
  transform: scale(1.15);
}

.fa-mask-btn.is-danger:hover {
  color: #fca5a5;
}

.fa-image-add {
  width: 96px;
  height: 96px;
  border-radius: 8px;
  border: 1.5px dashed color-mix(in srgb, var(--fa-primary) 35%, var(--fa-border));
  background: var(--fa-bg-subtle);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  color: var(--fa-text-muted);
  font-size: 12.5px;
  cursor: pointer;
  transition: all 0.2s;
}

.fa-image-add:hover {
  border-color: var(--fa-primary);
  color: var(--fa-primary);
  background: var(--fa-primary-soft);
}

/* 拖拽区与文件卡片 */
.fa-dropzone {
  border: 1.5px dashed color-mix(in srgb, var(--fa-primary) 35%, var(--fa-border));
  border-radius: 10px;
  background: var(--fa-bg-subtle);
  padding: 20px 16px;
  text-align: center;
  cursor: pointer;
  transition: all 0.2s;
}

.fa-dropzone:hover,
.fa-dropzone.is-dragover {
  border-color: var(--fa-primary);
  background: var(--fa-primary-soft);
}

.fa-dropzone-icon {
  color: var(--fa-primary);
  margin-bottom: 6px;
}

.fa-dropzone-title {
  font-size: 13.5px;
  color: var(--fa-text-primary);
}

.fa-dropzone-title em {
  font-style: normal;
  color: var(--fa-primary);
  font-weight: 600;
}

.fa-dropzone-sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--fa-text-muted);
}

.fa-file-trigger-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}

.fa-file-list {
  margin-top: 10px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.fa-file-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 8px 12px;
  border-radius: 8px;
  border: 1px solid var(--fa-border);
  background: var(--fa-bg-surface);
  transition: border-color 0.15s;
}

.fa-file-card:hover {
  border-color: color-mix(in srgb, var(--fa-primary) 40%, var(--fa-border));
}

.fa-file-left {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  flex: 1;
}

.fa-file-thumb {
  width: 36px;
  height: 36px;
  border-radius: 6px;
  object-fit: cover;
  cursor: pointer;
  flex-shrink: 0;
}

.fa-file-icon-box {
  width: 36px;
  height: 36px;
  border-radius: 6px;
  background: var(--fa-primary-soft);
  color: var(--fa-primary);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.fa-file-meta {
  min-width: 0;
  flex: 1;
}

.fa-file-name {
  font-size: 13.5px;
  color: var(--fa-text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.fa-file-size {
  font-size: 12px;
  color: var(--fa-text-muted);
  margin-top: 2px;
}

.fa-file-actions {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
}
</style>
