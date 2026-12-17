<script setup lang="ts">
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import type { DatasourceOption } from '@/api/cmpt'
import { saveCdcSourceApi, updateCdcSourceApi, type CdcSourceRecord } from '@/api/supervise'
import { CAPTURE_MODES, modeMeta } from './cdcMeta'

const props = defineProps<{
  dsOptions: DatasourceOption[]
}>()

const emit = defineEmits<{
  saved: []
}>()

const visible = ref(false)
const isEdit = ref(false)
const saving = ref(false)

const form = reactive({
  id: '',
  sourceCode: '',
  sourceName: '',
  dsId: 'DEFAULT',
  dbType: 'POSTGRESQL',
  schemaName: 'slim_admin',
  tableName: '',
  pkColumn: 'id',
  captureMode: 'PG_TRIGGER',
  pollIntervalSec: 5,
  webhookSecret: '',
  enabled: false,
  remark: ''
})

function handleDsChange(dsId: string) {
  const found = props.dsOptions.find((d) => d.id === dsId)
  if (!found) return
  form.dbType = found.dbType || 'POSTGRESQL'
  if (found.schemaName) {
    form.schemaName = found.schemaName
  }
  if (form.dbType === 'MYSQL' && (form.captureMode === 'PG_TRIGGER' || form.captureMode === 'DEBEZIUM_WAL')) {
    form.captureMode = 'DEBEZIUM_MYSQL'
  }
}

function openAdd() {
  isEdit.value = false
  Object.assign(form, {
    id: '',
    sourceCode: '',
    sourceName: '',
    dsId: 'DEFAULT',
    dbType: 'POSTGRESQL',
    schemaName: 'slim_admin',
    tableName: '',
    pkColumn: 'id',
    captureMode: 'PG_TRIGGER',
    pollIntervalSec: 5,
    webhookSecret: '',
    enabled: false,
    remark: ''
  })
  visible.value = true
}

function openEdit(row: CdcSourceRecord) {
  isEdit.value = true
  Object.assign(form, {
    id: row.id,
    sourceCode: row.sourceCode,
    sourceName: row.sourceName,
    dsId: row.dsId || 'DEFAULT',
    dbType: row.dbType || 'POSTGRESQL',
    schemaName: row.schemaName || '',
    tableName: row.tableName,
    pkColumn: row.pkColumn || 'id',
    captureMode: row.captureMode,
    pollIntervalSec: row.pollIntervalSec || 5,
    webhookSecret: row.webhookSecret || '',
    enabled: row.enabled,
    remark: row.remark || ''
  })
  visible.value = true
}

async function submit() {
  if (!form.sourceCode.trim() || !form.sourceName.trim() || !form.tableName.trim()) {
    ElMessage.warning('请填写采集源编码、名称与监听表名')
    return
  }
  saving.value = true
  try {
    const payload = {
      id: form.id,
      sourceCode: form.sourceCode.trim(),
      sourceName: form.sourceName.trim(),
      dsId: form.dsId,
      dbType: form.dbType,
      schemaName: form.schemaName.trim(),
      tableName: form.tableName.trim(),
      pkColumn: form.pkColumn.trim() || 'id',
      captureMode: form.captureMode,
      pollIntervalSec: form.pollIntervalSec,
      webhookSecret: form.webhookSecret.trim(),
      enabled: form.enabled,
      remark: form.remark.trim()
    }
    if (isEdit.value) {
      await updateCdcSourceApi(payload)
    } else {
      await saveCdcSourceApi(payload)
    }
    ElMessage.success('保存成功')
    visible.value = false
    emit('saved')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  } finally {
    saving.value = false
  }
}

defineExpose({ openAdd, openEdit })
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="isEdit ? '编辑 CDC 采集源' : '新增 CDC 采集源'"
    width="620px"
    destroy-on-close
  >
    <el-form label-width="124px">
      <el-form-item label="采集源编码" required>
        <el-input v-model="form.sourceCode" :disabled="isEdit" placeholder="如：cdc_biz_order" />
      </el-form-item>
      <el-form-item label="采集源名称" required>
        <el-input v-model="form.sourceName" placeholder="如：核心订单表实时监听" />
      </el-form-item>
      <el-form-item label="采集引擎" required>
        <el-select v-model="form.captureMode" style="width: 100%">
          <el-option v-for="m in CAPTURE_MODES" :key="m.value" :label="m.label" :value="m.value" />
        </el-select>
        <div class="field-hint">{{ modeMeta(form.captureMode).desc }}</div>
      </el-form-item>
      <el-form-item label="目标数据源">
        <el-select v-model="form.dsId" style="width: 100%" @change="handleDsChange">
          <el-option label="默认主数据源" value="DEFAULT" />
          <el-option
            v-for="ds in dsOptions"
            :key="ds.id"
            :label="`${ds.dsName}（${ds.dbType}）`"
            :value="ds.id"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="命名空间/库名">
        <el-input v-model="form.schemaName" placeholder="如：app_biz 或目标库名" />
      </el-form-item>
      <el-form-item label="监听表名" required>
        <el-input v-model="form.tableName" placeholder="目标数据表名，如：biz_order" />
      </el-form-item>
      <el-form-item label="主键列名">
        <el-input v-model="form.pkColumn" placeholder="默认 id" />
      </el-form-item>
      <el-form-item v-if="form.captureMode === 'SNAPSHOT_POLLING'" label="轮询间隔(秒)">
        <el-input-number v-model="form.pollIntervalSec" :min="2" :max="300" />
      </el-form-item>
      <el-form-item label="推流密钥">
        <el-input v-model="form.webhookSecret" placeholder="留空自动生成，供外部 Webhook 推流鉴权使用" />
      </el-form-item>
      <el-form-item label="备注">
        <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="选填说明" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </el-dialog>
</template>

<style lang="scss" scoped>
.field-hint {
  margin-top: 6px;
  font-size: 12.5px;
  color: var(--slim-text-muted);
  line-height: 1.45;
}
</style>
