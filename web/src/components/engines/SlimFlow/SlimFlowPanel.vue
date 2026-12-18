<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  cancelFlowApi,
  executeFlowActionApi,
  fetchFlowInstanceDetail,
  previewNextNodeApi,
  withdrawFlowApi,
  type InstanceDetailView,
  type NodeButtonConfig,
  type PreviewNextResult
} from '@/api/flow'
import SlimDialogPicker from '@/components/common/SlimDialogPicker.vue'
import type { HttpError } from '@/api/http'

const props = defineProps<{
  instanceId: string | null
  taskId?: string
  initialDetail?: InstanceDetailView
  demoMode?: boolean
}>()

const emit = defineEmits<{
  (e: 'success', detail: InstanceDetailView): void
  (e: 'loaded', detail: InstanceDetailView): void
}>()

const loading = ref(false)
const acting = ref(false)
const detail = ref<InstanceDetailView | null>(null)
const comment = ref('')

// 退回 / 转办 / 加签 弹窗状态
const extraDialog = ref(false)
const extraAction = ref<'RETURN' | 'TRANSFER' | 'ADD_SIGN' | 'AGREE'>('RETURN')
const preview = ref<PreviewNextResult | null>(null)
const dialogTitles = {
  RETURN: '退回节点选择',
  TRANSFER: '转办他人',
  ADD_SIGN: '加签人员',
  AGREE: '指定下一环节审批人'
}
const targetNodeCode = ref('')
const targetUserIds = ref<string[]>([])

function updateTargets(value: string | string[]) {
  targetUserIds.value = Array.isArray(value) ? value : value ? [value] : []
}

const quickComments = computed(() => {
  const btns = detail.value?.myActiveTask?.buttons || []
  const list = btns.map((b) => b.defaultComment).filter((c): c is string => Boolean(c && c.trim()))
  return Array.from(
    new Set(list.length ? list : ['同意，请按规定办理', '情况属实，同意', '请补充材料后重新提交'])
  )
})

let requestSeq = 0
onBeforeUnmount(() => {
  requestSeq++
  detail.value = null
})

function resetForm() {
  comment.value = ''
  extraDialog.value = false
  preview.value = null
  extraAction.value = 'RETURN'
  targetNodeCode.value = ''
  targetUserIds.value = []
}

async function loadDetail(initial?: InstanceDetailView) {
  const seq = ++requestSeq
  resetForm()
  acting.value = false
  detail.value = null
  loading.value = false
  if (!props.instanceId) return
  loading.value = true
  try {
    const res = initial ?? (await fetchFlowInstanceDetail(props.instanceId, props.taskId))
    if (seq !== requestSeq || res.instanceId !== props.instanceId) return
    if (props.taskId && res.myActiveTask?.taskId !== props.taskId) {
      ElMessage.warning('该待办已失效，请刷新列表')
      return
    }
    detail.value = res
    emit('loaded', res)
  } catch (err: unknown) {
    if (seq !== requestSeq) return
    ElMessage.error(err instanceof Error ? err.message : '加载审批状态失败')
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

watch([() => props.instanceId, () => props.taskId], () => loadDetail(props.initialDetail), {
  immediate: true
})

async function handleButtonClick(btn: NodeButtonConfig) {
  const current = detail.value
  const task = current?.myActiveTask
  if (!task || acting.value || (props.taskId && task.taskId !== props.taskId)) return
  if (props.demoMode) {
    const note = comment.value.trim() ? `（意见：${comment.value.trim()}）` : ''
    ElMessage.info(`演示模式：已触发「${btn.label}」操作${note}，未写入后端数据`)
    return
  }
  preview.value = null
  if (btn.code === 'AGREE') {
    const seq = requestSeq
    acting.value = true
    try {
      const next = await previewNextNodeApi({ instanceId: current.instanceId, taskId: task.taskId })
      if (seq !== requestSeq || detail.value !== current) return
      if (next.selectMode === 'PRE_SELECT') preview.value = next
    } catch (err: unknown) {
      if (seq === requestSeq) ElMessage.error(err instanceof Error ? err.message : '预演审批节点失败')
      return
    } finally {
      if (seq === requestSeq) acting.value = false
    }
  }
  if (
    btn.code === 'RETURN' ||
    btn.code === 'TRANSFER' ||
    btn.code === 'ADD_SIGN' ||
    (btn.code === 'AGREE' && preview.value)
  ) {
    extraAction.value = btn.code
    targetNodeCode.value = ''
    targetUserIds.value = []
    extraDialog.value = true
    return
  }
  if (btn.code === 'REJECT_END' || btn.code === 'AGREE_END') {
    try {
      await ElMessageBox.confirm(`确认执行「${btn.label}」吗？该操作将直接结束当前审批流。`, '操作确认', {
        confirmButtonText: '确认',
        cancelButtonText: '取消',
        type: 'warning'
      })
    } catch {
      return
    }
  }
  if (detail.value === current) await submitAction(btn.code, btn.defaultComment)
}

async function submitAction(
  action: 'AGREE' | 'RETURN' | 'REJECT_END' | 'AGREE_END' | 'TRANSFER' | 'ADD_SIGN',
  fallbackComment?: string
) {
  const task = detail.value?.myActiveTask
  if (!task || (props.taskId && task.taskId !== props.taskId)) return
  await runAction(
    () =>
      executeFlowActionApi({
        taskId: task.taskId,
        action,
        comment: comment.value.trim() || fallbackComment || '',
        targetNodeCode: action === 'RETURN' ? targetNodeCode.value || undefined : undefined,
        targetUserIds: action === 'TRANSFER' || action === 'ADD_SIGN' ? targetUserIds.value : undefined,
        selectedNextAssignees: action === 'AGREE' && preview.value ? targetUserIds.value : undefined
      }),
    '审批处理成功'
  )
}

async function runAction(request: () => Promise<InstanceDetailView>, message: string) {
  if (acting.value) return
  const seq = requestSeq
  acting.value = true
  try {
    const res = await request()
    if (seq !== requestSeq || res.instanceId !== props.instanceId) return
    resetForm()
    detail.value =
      props.taskId && res.myActiveTask?.taskId !== props.taskId ? { ...res, myActiveTask: null } : res
    ElMessage.success(message)
    emit('success', detail.value)
  } catch (err: unknown) {
    if (seq !== requestSeq) return
    const code = (err as HttpError | null)?.code
    if (code === 403 || code === 404 || code === 409) {
      detail.value = null
      resetForm()
    }
    ElMessage.error(err instanceof Error ? err.message : '审批处理失败')
  } finally {
    if (seq === requestSeq) acting.value = false
  }
}

async function handleConfirmExtra() {
  if (!extraDialog.value) return
  if (extraAction.value !== 'RETURN' && !targetUserIds.value.length) {
    ElMessage.warning('请选择目标人员')
    return
  }
  const button = detail.value?.myActiveTask?.buttons.find((btn) => btn.code === extraAction.value)
  if (button) await submitAction(extraAction.value, button.defaultComment)
}

async function handleWithdraw() {
  const current = detail.value
  if (!current?.canWithdraw) return
  if (props.demoMode) {
    ElMessage.info('演示模式：已触发「撤回上一步」操作，未写入后端数据')
    return
  }
  try {
    await ElMessageBox.confirm('确认撤回上一环节的审批操作吗？', '撤回确认', {
      confirmButtonText: '确认撤回',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  if (detail.value === current)
    await runAction(() => withdrawFlowApi(current.instanceId, comment.value.trim()), '已撤回')
}

async function handleCancel() {
  const current = detail.value
  if (!current?.canCancel) return
  if (props.demoMode) {
    ElMessage.info('演示模式：已触发「撤销申请」操作，未写入后端数据')
    return
  }
  try {
    await ElMessageBox.confirm('确认撤销该审批申请吗？撤销后流程将关闭。', '撤销确认', {
      confirmButtonText: '确认撤销',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  if (detail.value === current)
    await runAction(() => cancelFlowApi(current.instanceId, comment.value.trim()), '申请已撤销')
}

function btnType(code: string): 'primary' | 'danger' | 'warning' | 'success' | 'default' {
  if (code === 'AGREE') return 'primary'
  if (code === 'AGREE_END') return 'success'
  if (code === 'REJECT_END') return 'danger'
  if (code === 'RETURN') return 'warning'
  return 'default'
}

defineExpose({ reload: () => loadDetail() })
</script>

<template>
  <div
    v-if="detail && (detail.myActiveTask || detail.canWithdraw || detail.canCancel)"
    v-loading="loading"
    class="slim-flow-panel"
  >
    <div v-if="detail.myActiveTask" class="panel-section">
      <div class="panel-head">
        <span class="head-bar" />
        <strong>当前待办处理 · {{ detail.myActiveTask.nodeName }}</strong>
      </div>

      <el-input v-model="comment" type="textarea" :rows="3" placeholder="请输入审批意见..." />

      <div class="quick-strip">
        <span class="quick-label">快捷意见：</span>
        <el-tag
          v-for="q in quickComments"
          :key="q"
          class="quick-chip"
          type="info"
          effect="plain"
          @click="comment = q"
        >
          {{ q }}
        </el-tag>
      </div>

      <div class="action-bar">
        <el-button
          v-for="btn in detail.myActiveTask.buttons"
          :key="btn.code"
          :type="btnType(btn.code)"
          :loading="acting"
          @click="handleButtonClick(btn)"
        >
          {{ btn.label }}
        </el-button>
      </div>
    </div>

    <div v-if="detail.canWithdraw || detail.canCancel" class="self-ops">
      <el-button v-if="detail.canWithdraw" type="warning" plain :loading="acting" @click="handleWithdraw">
        撤回上一审批
      </el-button>
      <el-button v-if="detail.canCancel" type="danger" plain :loading="acting" @click="handleCancel">
        撤销申请
      </el-button>
    </div>

    <el-dialog v-model="extraDialog" :title="dialogTitles[extraAction]" width="460px" append-to-body>
      <el-form label-position="top">
        <el-form-item v-if="extraAction === 'RETURN'" label="退回目标节点（留空则默认退回上一节点）">
          <el-select v-model="targetNodeCode" clearable placeholder="默认退回上一节点" style="width: 100%">
            <el-option
              v-for="opt in detail.myActiveTask?.returnTargets || []"
              :key="opt.nodeCode"
              :label="opt.nodeName"
              :value="opt.nodeCode"
            />
          </el-select>
        </el-form-item>
        <el-form-item v-else label="选择目标人员" required>
          <strong v-if="preview">下一环节：{{ preview.nextNodeName }}</strong>
          <SlimDialogPicker
            v-if="extraDialog"
            :key="extraAction"
            :model-value="targetUserIds"
            code="picker:user"
            :multiple="extraAction !== 'TRANSFER'"
            placeholder="请选择处理人"
            @update:model-value="updateTargets"
          />
        </el-form-item>
        <el-form-item label="审批说明">
          <el-input v-model="comment" type="textarea" :rows="3" placeholder="请输入原因说明..." />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="extraDialog = false">取消</el-button>
        <el-button type="primary" :loading="acting" @click="handleConfirmExtra">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style lang="scss" scoped>
.slim-flow-panel {
  padding: 16px 18px;
  border-radius: var(--slim-radius);
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-surface);
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.panel-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
  font-size: 14.5px;
  color: var(--slim-text-primary);
}
.head-bar {
  width: 3px;
  height: 14px;
  border-radius: 2px;
  background: var(--slim-primary);
}
.quick-strip {
  margin-top: 10px;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}
.quick-label {
  font-size: 12.5px;
  color: var(--slim-text-muted);
}
.quick-chip {
  cursor: pointer;
}
.action-bar {
  margin-top: 14px;
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.self-ops {
  padding-top: 10px;
  border-top: 1px dashed var(--slim-border);
  display: flex;
  gap: 10px;
}
</style>
