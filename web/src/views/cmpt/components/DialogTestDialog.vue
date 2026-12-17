<script setup lang="ts">
import { ref, watch } from 'vue'
import type { DialogSummary } from '@/api/cmpt'
import SlimDialogPicker, { type DialogConfirmPayload } from '@/components/common/SlimDialogPicker.vue'

const props = defineProps<{
  target: DialogSummary | null
}>()

const visible = defineModel<boolean>({ required: true })

const testValue = ref<string | string[]>('')
const testResult = ref<DialogConfirmPayload | null>(null)

// 每次打开或切换目标时按选择模式重置绑定值与回调结果
watch([visible, () => props.target], ([open, target]) => {
  if (!open) return
  testValue.value = target?.selectionMode === 'MULTIPLE' ? [] : ''
  testResult.value = null
})
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="`测试选择弹窗 · ${target?.dialogName || ''}`"
    width="560px"
    append-to-body
    destroy-on-close
  >
    <div v-if="target" class="test-box">
      <div class="test-label">点击下方选择器体验实际业务表单中的弹窗效果：</div>
      <SlimDialogPicker
        v-model="testValue"
        :code="target.dialogCode"
        :placeholder="`点击选择${target.dialogName}`"
        @confirm="(p) => (testResult = p)"
      />
      <div class="test-kv">
        <span class="test-k">当前绑定值：</span>
        <code class="slim-mono">{{ JSON.stringify(testValue) }}</code>
      </div>
      <div v-if="testResult" class="test-json-wrap">
        <div class="test-label">回调返回数据（共 {{ testResult.rows.length }} 条）：</div>
        <pre class="test-pre">{{ JSON.stringify(testResult, null, 2) }}</pre>
      </div>
    </div>
    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<style lang="scss" scoped>
.test-box {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.test-label {
  font-size: 13.5px;
  color: var(--slim-text-secondary);
}

.test-kv {
  padding: 10px 12px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  font-size: 13px;
}

.test-k {
  color: var(--slim-text-muted);
  margin-right: 6px;
}

.test-pre {
  margin: 6px 0 0;
  padding: 10px 12px;
  max-height: 220px;
  overflow: auto;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  font-size: 12px;
  line-height: 1.5;
}
</style>
