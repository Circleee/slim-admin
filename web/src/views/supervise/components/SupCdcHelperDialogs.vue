<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { diagnoseCdcSourceApi, type CdcDiagnosticResult, type CdcSourceRecord } from '@/api/supervise'

const diagVisible = ref(false)
const diagLoading = ref(false)
const diagTarget = ref<CdcSourceRecord | null>(null)
const diagResult = ref<CdcDiagnosticResult | null>(null)

const webhookVisible = ref(false)
const webhookTarget = ref<CdcSourceRecord | null>(null)

async function openDiagnose(row: CdcSourceRecord) {
  diagTarget.value = row
  diagResult.value = null
  diagVisible.value = true
  diagLoading.value = true
  try {
    diagResult.value = await diagnoseCdcSourceApi(row.id)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '诊断失败')
  } finally {
    diagLoading.value = false
  }
}

function openWebhookGuide(row: CdcSourceRecord) {
  webhookTarget.value = row
  webhookVisible.value = true
}

function webhookCurlExample(row: CdcSourceRecord): string {
  const origin = window.location.origin
  return `curl -X POST "${origin}/api/sup/cdc/webhook/${row.sourceCode}" \\
  -H "Content-Type: application/json" \\
  -H "X-Cdc-Secret: ${row.webhookSecret || 'your-secret'}" \\
  -d '{
    "opType": "UPDATE",
    "pkValue": "10002",
    "before": { "disabled": false, "org_code": "SZ01" },
    "after":  { "disabled": true,  "org_code": "SZ02" }
  }'`
}

async function copyText(text: string) {
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success('已复制到剪贴板')
  } catch {
    ElMessage.warning('请手动选中复制')
  }
}

defineExpose({ openDiagnose, openWebhookGuide })
</script>

<template>
  <el-dialog
    v-model="diagVisible"
    :title="`环境前置诊断 · ${diagTarget?.sourceName || ''}`"
    width="600px"
    destroy-on-close
  >
    <div v-loading="diagLoading" class="diag-body">
      <template v-if="diagResult">
        <div class="diag-banner" :class="diagResult.ready ? 'is-ok' : 'is-warn'">
          <strong>{{ diagResult.summary }}</strong>
          <span class="slim-mono">{{ diagResult.dbProduct }} {{ diagResult.dbVersion }}</span>
        </div>
        <div class="diag-list">
          <div v-for="item in diagResult.items" :key="item.name" class="diag-item">
            <el-tag :type="item.passed ? 'success' : 'danger'" effect="light">
              {{ item.passed ? '通过' : '未就绪' }}
            </el-tag>
            <div class="diag-item-info">
              <div class="diag-item-name">{{ item.name }}</div>
              <div class="diag-item-detail slim-mono">{{ item.detail }}</div>
            </div>
          </div>
        </div>
        <div class="diag-tip">{{ diagResult.suggestion }}</div>
      </template>
    </div>
    <template #footer>
      <el-button @click="diagVisible = false">关闭</el-button>
    </template>
  </el-dialog>

  <el-dialog
    v-model="webhookVisible"
    :title="`外部推流接入 · ${webhookTarget?.sourceName || ''}`"
    width="660px"
    destroy-on-close
  >
    <div v-if="webhookTarget" class="guide-body">
      <p class="guide-desc">
        除内置嵌入式 Debezium / 触发器 / 快照轮询外，任意外部流引擎或业务服务均可按以下标准 JSON
        实时推送变更事件进入统一规则引擎与预警台账：
      </p>
      <pre class="code-pre">{{ webhookCurlExample(webhookTarget) }}</pre>
    </div>
    <template #footer>
      <el-button @click="webhookVisible = false">取消</el-button>
      <el-button v-if="webhookTarget" type="primary" @click="copyText(webhookCurlExample(webhookTarget))">
        复制命令
      </el-button>
    </template>
  </el-dialog>
</template>

<style lang="scss" scoped>
.diag-body {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-height: 120px;
}
.diag-banner {
  padding: 12px 14px;
  border-radius: var(--slim-radius);
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}
.diag-banner.is-ok {
  background: var(--slim-success-soft);
  color: var(--slim-success);
}
.diag-banner.is-warn {
  background: color-mix(in srgb, var(--slim-warning) 14%, transparent);
  color: var(--slim-warning);
}
.diag-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.diag-item {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 10px 12px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
}
.diag-item-name {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--slim-text-primary);
}
.diag-item-detail {
  margin-top: 2px;
  font-size: 12.5px;
  color: var(--slim-text-secondary);
}
.diag-tip {
  padding: 10px 12px;
  border-radius: var(--slim-radius);
  background: var(--slim-primary-soft);
  color: var(--slim-text-primary);
  font-size: 13px;
  line-height: 1.55;
}
.guide-desc {
  margin: 0 0 12px;
  font-size: 13.5px;
  color: var(--slim-text-secondary);
  line-height: 1.6;
}
.code-pre {
  margin: 0;
  padding: 14px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  font-family: var(--slim-font-mono);
  font-size: 12.5px;
  line-height: 1.55;
  white-space: pre-wrap;
  word-break: break-all;
}
</style>
