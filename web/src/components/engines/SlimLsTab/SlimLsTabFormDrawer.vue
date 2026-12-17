<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  saveLstabRuntimeRowApi,
  updateLstabRuntimeRowApi,
  type RuntimeColumn,
  type RuntimeConfig
} from '@/api/cmpt'
import type { HttpError } from '@/api/http'
import SlimDictSelect from '@/components/common/SlimDictSelect.vue'
import SlimOrgTreeSelect from '@/components/common/SlimOrgTreeSelect.vue'
import SlimUpload from '@/components/common/SlimUpload.vue'

type FormCellVal = string | number | boolean | string[] | undefined

const props = defineProps<{
  config: RuntimeConfig | null
}>()

const emit = defineEmits<{
  saved: []
}>()

const visible = ref(false)
const isEdit = ref(false)
const saving = ref(false)
const editingPkValue = ref<unknown>(null)
const formModel = reactive<Record<string, FormCellVal>>({})

const formColumns = computed<RuntimeColumn[]>(() => {
  if (!props.config) return []
  return props.config.columns.filter((c) => c.formVisible)
})

function coerceBoolean(val: unknown): boolean {
  if (typeof val === 'boolean') return val
  const s = String(val ?? '')
    .trim()
    .toLowerCase()
  return s === 'true' || s === '1'
}

function coerceNumber(val: unknown): number | undefined {
  if (val === null || val === undefined || val === '') return undefined
  const n = Number(val)
  return Number.isNaN(n) ? undefined : n
}

function coerceUploadVal(val: unknown): string[] {
  if (Array.isArray(val)) return val.map(String).filter(Boolean)
  if (typeof val === 'string' && val.trim()) {
    const trimmed = val.trim()
    if (trimmed.startsWith('[')) {
      try {
        const parsed = JSON.parse(trimmed)
        if (Array.isArray(parsed)) return parsed.map(String).filter(Boolean)
      } catch {
        // ignore
      }
    }
    return trimmed
      .split(',')
      .map((s) => s.trim())
      .filter(Boolean)
  }
  return []
}

function resetModel() {
  for (const k of Object.keys(formModel)) {
    delete formModel[k]
  }
}

function initValueForCol(col: RuntimeColumn, rawVal: unknown): FormCellVal {
  const ctrl = (col.formControlType || 'INPUT').toUpperCase()
  if (ctrl === 'SWITCH') return coerceBoolean(rawVal)
  if (ctrl === 'NUMBER') return coerceNumber(rawVal)
  if (ctrl === 'UPLOAD') return coerceUploadVal(rawVal)
  if (rawVal === null || rawVal === undefined) return ''
  return String(rawVal)
}

function openCreate() {
  if (!props.config?.allowWrite) {
    ElMessage.warning('当前列表未开启单表新增权限')
    return
  }
  if (!formColumns.value.length) {
    ElMessage.warning('请先在列表模型的「表单与详情」中勾选可填写字段')
    return
  }
  isEdit.value = false
  editingPkValue.value = null
  resetModel()
  for (const col of formColumns.value) {
    formModel[col.fieldName] = initValueForCol(col, col.defaultValue)
  }
  visible.value = true
}

function openEdit(row: Record<string, unknown>) {
  if (!props.config?.allowWrite) {
    ElMessage.warning('当前列表未开启单表编辑权限')
    return
  }
  if (!formColumns.value.length) {
    ElMessage.warning('请先在列表模型的「表单与详情」中勾选可填写字段')
    return
  }
  isEdit.value = true
  const pkCol = props.config.rowKey || 'id'
  editingPkValue.value = row[pkCol]
  resetModel()
  for (const col of formColumns.value) {
    formModel[col.fieldName] = initValueForCol(col, row[col.fieldName])
  }
  visible.value = true
}

function buildPayload(): Record<string, unknown> | null {
  const data: Record<string, unknown> = {}
  for (const col of formColumns.value) {
    if (isEdit.value && col.formReadonly) continue
    const raw = formModel[col.fieldName]
    const ctrl = (col.formControlType || 'INPUT').toUpperCase()
    const isEmpty =
      raw === undefined ||
      raw === null ||
      (typeof raw === 'string' && raw.trim() === '') ||
      (Array.isArray(raw) && raw.length === 0)

    if (col.formRequired && ctrl !== 'SWITCH' && isEmpty) {
      ElMessage.warning(`请填写「${col.label}」`)
      return null
    }
    if (ctrl === 'UPLOAD') {
      data[col.fieldName] = Array.isArray(raw) ? raw.join(',') : String(raw || '')
    } else if (typeof raw === 'string') {
      data[col.fieldName] = raw.trim()
    } else {
      data[col.fieldName] = raw
    }
  }
  return data
}

async function handleSubmit() {
  if (!props.config || saving.value) return
  const payload = buildPayload()
  if (!payload) return

  saving.value = true
  try {
    if (isEdit.value) {
      await updateLstabRuntimeRowApi({
        listCode: props.config.listCode,
        pkValue: editingPkValue.value,
        data: payload
      })
    } else {
      await saveLstabRuntimeRowApi({
        listCode: props.config.listCode,
        data: payload
      })
    }
    ElMessage.success('保存成功')
    visible.value = false
    emit('saved')
  } catch (err: unknown) {
    const httpErr = err as HttpError | null
    if (httpErr?.code !== 401 && !(err instanceof Error && err.message === '')) {
      ElMessage.error(err instanceof Error && err.message ? err.message : '保存失败')
    }
  } finally {
    saving.value = false
  }
}

defineExpose({ openCreate, openEdit })
</script>

<template>
  <el-drawer
    v-model="visible"
    :title="config ? `${isEdit ? '编辑' : '新增'} · ${config.listName}` : isEdit ? '编辑记录' : '新增记录'"
    size="min(520px, 90vw)"
  >
    <el-form label-position="top">
      <el-form-item
        v-for="col in formColumns"
        :key="col.fieldName"
        :label="col.label"
        :required="col.formRequired"
      >
        <el-input
          v-if="col.formControlType === 'TEXTAREA'"
          v-model="formModel[col.fieldName] as string"
          type="textarea"
          :rows="3"
          :disabled="isEdit && col.formReadonly"
          :placeholder="col.placeholder || `请输入${col.label}`"
        />

        <el-input-number
          v-else-if="col.formControlType === 'NUMBER'"
          v-model="formModel[col.fieldName] as number | undefined"
          :disabled="isEdit && col.formReadonly"
          controls-position="right"
          style="width: 100%"
        />

        <el-switch
          v-else-if="col.formControlType === 'SWITCH'"
          v-model="formModel[col.fieldName] as boolean"
          :disabled="isEdit && col.formReadonly"
        />

        <SlimDictSelect
          v-else-if="col.formControlType === 'DICT_SELECT' && col.dictType"
          v-model="formModel[col.fieldName] as string"
          :dict-type="col.dictType"
          :disabled="isEdit && col.formReadonly"
          :placeholder="col.placeholder || `请选择${col.label}`"
          width="100%"
        />

        <SlimOrgTreeSelect
          v-else-if="col.formControlType === 'ORG_SELECT'"
          v-model="formModel[col.fieldName] as string"
          :disabled="isEdit && col.formReadonly"
          :placeholder="col.placeholder || `请选择${col.label}`"
          width="100%"
        />

        <el-select
          v-else-if="col.formControlType === 'SELECT'"
          v-model="formModel[col.fieldName] as string"
          :disabled="isEdit && col.formReadonly"
          clearable
          :placeholder="col.placeholder || `请选择${col.label}`"
          style="width: 100%"
        >
          <el-option
            v-for="opt in col.staticOptions"
            :key="opt.value"
            :label="opt.label"
            :value="opt.value"
          />
        </el-select>

        <el-date-picker
          v-else-if="col.formControlType === 'DATE'"
          v-model="formModel[col.fieldName] as string"
          type="date"
          value-format="YYYY-MM-DD"
          :disabled="isEdit && col.formReadonly"
          :placeholder="col.placeholder || `请选择${col.label}`"
          style="width: 100%"
        />

        <el-date-picker
          v-else-if="col.formControlType === 'DATETIME'"
          v-model="formModel[col.fieldName] as string"
          type="datetime"
          value-format="YYYY-MM-DD HH:mm:ss"
          :disabled="isEdit && col.formReadonly"
          :placeholder="col.placeholder || `请选择${col.label}`"
          style="width: 100%"
        />

        <SlimUpload
          v-else-if="col.formControlType === 'UPLOAD'"
          v-model="formModel[col.fieldName] as string[]"
          mode="file"
          :disabled="isEdit && col.formReadonly"
        />

        <el-input
          v-else
          v-model="formModel[col.fieldName] as string"
          :disabled="isEdit && col.formReadonly"
          :placeholder="col.placeholder || `请输入${col.label}`"
          clearable
        />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="handleSubmit">保存</el-button>
    </template>
  </el-drawer>
</template>
