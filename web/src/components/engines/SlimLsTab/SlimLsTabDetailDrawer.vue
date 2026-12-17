<script setup lang="ts">
import { computed, ref } from 'vue'
import type { RuntimeColumn, RuntimeConfig } from '@/api/cmpt'
import SlimUpload from '@/components/common/SlimUpload.vue'

const props = defineProps<{
  config: RuntimeConfig | null
}>()

const visible = ref(false)
const currentRow = ref<Record<string, unknown> | null>(null)

const detailColumns = computed<RuntimeColumn[]>(() => {
  if (!props.config) return []
  const filtered = props.config.columns.filter((c) => c.detailVisible !== false)
  return filtered.length > 0 ? filtered : props.config.columns
})

function open(row: Record<string, unknown>) {
  currentRow.value = { ...row }
  visible.value = true
}

function close() {
  visible.value = false
}

function resolveTagType(val?: unknown): 'primary' | 'success' | 'warning' | 'danger' | 'info' {
  const s = String(val ?? '')
  if (s === 'primary' || s === 'success' || s === 'warning' || s === 'danger' || s === 'info') {
    return s
  }
  return 'info'
}

function formatCell(col: RuntimeColumn, row: Record<string, unknown>): string {
  const label = row[`${col.fieldName}__label`]
  if (label !== undefined && label !== null && label !== '') {
    return String(label)
  }
  const raw = row[col.fieldName]
  if (raw === null || raw === undefined || raw === '') return '-'
  if (typeof raw === 'boolean') return raw ? '是' : '否'
  if (col.renderType === 'DATE' && typeof raw === 'string' && raw.length >= 10) {
    return raw.slice(0, 10)
  }
  if (col.renderType === 'NUMBER' && !Number.isNaN(Number(raw))) {
    if (col.formatExpr === '0.00') return Number(raw).toFixed(2)
    if (col.formatExpr === '0,0') return Number(raw).toLocaleString()
  }
  return String(raw)
}

function parseUploadValue(raw: unknown): string | string[] {
  if (Array.isArray(raw)) return raw.map(String).filter(Boolean)
  if (typeof raw === 'string') {
    const trimmed = raw.trim()
    if (!trimmed) return []
    if (trimmed.startsWith('[')) {
      try {
        const arr = JSON.parse(trimmed)
        if (Array.isArray(arr)) return arr.map(String).filter(Boolean)
      } catch {
        // fallback to plain string
      }
    }
    return trimmed.includes(',')
      ? trimmed
          .split(',')
          .map((s) => s.trim())
          .filter(Boolean)
      : [trimmed]
  }
  return []
}

defineExpose({ open, close })
</script>

<template>
  <el-drawer
    v-model="visible"
    :title="config ? `${config.listName} · 详情` : '记录详情'"
    size="min(560px, 90vw)"
  >
    <el-descriptions v-if="currentRow && detailColumns.length" :column="1" border>
      <el-descriptions-item v-for="col in detailColumns" :key="col.fieldName" :label="col.label">
        <SlimUpload
          v-if="col.formControlType === 'UPLOAD' && parseUploadValue(currentRow[col.fieldName]).length"
          :model-value="parseUploadValue(currentRow[col.fieldName])"
          mode="file"
          readonly
        />
        <el-tag
          v-else-if="col.renderType === 'TAG'"
          :type="resolveTagType(currentRow[`${col.fieldName}__tagType`])"
          effect="light"
        >
          {{ formatCell(col, currentRow) }}
        </el-tag>
        <span
          v-else
          class="detail-val"
          :class="{
            'slim-mono':
              col.renderType === 'DATETIME' || col.renderType === 'DATE' || col.renderType === 'NUMBER'
          }"
        >
          {{ formatCell(col, currentRow) }}
        </span>
      </el-descriptions-item>
    </el-descriptions>
    <el-empty v-else description="暂无可展示的详情字段" />

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
    </template>
  </el-drawer>
</template>

<style lang="scss" scoped>
.detail-val {
  white-space: pre-wrap;
  word-break: break-word;
  color: var(--slim-text-primary);
}
</style>
