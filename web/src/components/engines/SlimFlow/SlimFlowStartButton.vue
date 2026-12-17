<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { previewNextNodeApi, startFlowApi, type FlowStartResult, type PreviewNextResult } from '@/api/flow'
import SlimDialogPicker from '@/components/common/SlimDialogPicker.vue'

const props = withDefaults(
  defineProps<{
    flowCode: string
    bizType?: string
    bizKey?: string
    bizRef?: string
    title?: string
    bizSummary?: Record<string, unknown>
    attachments?: string[]
    variables?: Record<string, unknown>
    buttonText?: string
    buttonType?: 'primary' | 'success' | 'warning' | 'danger' | 'info' | 'default'
    disabled?: boolean
    beforeConfirm?: () => boolean | Promise<boolean>
  }>(),
  {
    bizType: 'SUMMARY',
    bizKey: '',
    bizRef: '',
    title: '',
    buttonText: '提交审批',
    buttonType: 'primary',
    disabled: false
  }
)

const emit = defineEmits<{
  (e: 'started', result: FlowStartResult): void
}>()

const dialogVisible = ref(false)
const loadingPreview = ref(false)
const submitting = ref(false)
const preview = ref<PreviewNextResult | null>(null)
const selectedAssignees = ref<string[]>([])
const comment = ref('')

async function openConfirm() {
  if (!props.flowCode) {
    ElMessage.warning('未指定流程编码')
    return
  }
  if (props.beforeConfirm) {
    const passed = await props.beforeConfirm()
    if (!passed) return
  }
  loadingPreview.value = true
  selectedAssignees.value = []
  comment.value = ''
  try {
    preview.value = await previewNextNodeApi({
      flowCode: props.flowCode,
      variables: props.variables || {}
    })
    dialogVisible.value = true
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '预演审批节点失败')
  } finally {
    loadingPreview.value = false
  }
}

async function handleSubmit() {
  if (preview.value?.selectMode === 'PRE_SELECT' && !selectedAssignees.value.length) {
    ElMessage.warning('请先选择下一环节审批人')
    return
  }
  submitting.value = true
  try {
    const res = await startFlowApi({
      flowCode: props.flowCode,
      bizType: props.bizType,
      bizKey: props.bizKey || undefined,
      bizRef: props.bizRef,
      title: props.title || undefined,
      bizSummary: props.bizSummary,
      attachments: props.attachments,
      variables: props.variables,
      selectedNextAssignees: selectedAssignees.value.length ? selectedAssignees.value : undefined,
      comment: comment.value.trim() || undefined
    })
    ElMessage.success(`审批已发起（单号：${res.instanceNo}）`)
    dialogVisible.value = false
    emit('started', res)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '发起审批失败')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <el-button :type="buttonType" :loading="loadingPreview" :disabled="disabled" @click="openConfirm">
    {{ buttonText }}
  </el-button>

  <el-dialog v-model="dialogVisible" title="提交审批确认" width="500px" append-to-body>
    <div v-if="preview" class="preview-box">
      <div class="preview-row">
        <span class="preview-label">下一审批环节</span>
        <strong>{{ preview.nextNodeName }}</strong>
      </div>
      <div class="preview-row">
        <span class="preview-label">匹配审批人</span>
        <div class="cand-tags">
          <el-tag v-for="u in preview.candidates" :key="u.id" type="primary" effect="light">
            {{ u.realName }}{{ u.orgName ? `（${u.orgName}）` : '' }}
          </el-tag>
          <span v-if="!preview.candidates.length" class="muted">将按流程兜底策略分配或由下方手动指定</span>
        </div>
      </div>
    </div>

    <el-form label-position="top" style="margin-top: 14px">
      <el-form-item
        v-if="preview?.selectMode === 'PRE_SELECT' || !preview?.candidates?.length"
        label="指定下一环节审批人"
        :required="preview?.selectMode === 'PRE_SELECT'"
      >
        <SlimDialogPicker
          v-model="selectedAssignees"
          code="picker:user"
          multiple
          placeholder="选择审批人（可选）"
        />
      </el-form-item>
      <el-form-item label="申请说明（可选）">
        <el-input v-model="comment" type="textarea" :rows="3" placeholder="请输入补充说明..." />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="handleSubmit">保存</el-button>
    </template>
  </el-dialog>
</template>

<style lang="scss" scoped>
.preview-box {
  padding: 12px 14px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.preview-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  font-size: 13.5px;
}
.preview-label {
  width: 96px;
  flex-shrink: 0;
  color: var(--slim-text-muted);
}
.cand-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.muted {
  color: var(--slim-text-muted);
}
</style>
