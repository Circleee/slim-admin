<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  cancelFlowApi,
  executeFlowActionApi,
  fetchFlowInstanceDetail,
  withdrawFlowApi,
  type InstanceDetailView,
  type NodeButtonConfig
} from '@/api/flow'
import FaDialogPicker from '@/components/common/FaDialogPicker.vue'

const props = defineProps<{
  instanceId: string | null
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
const extraAction = ref<'RETURN' | 'TRANSFER' | 'ADD_SIGN'>('RETURN')
const targetNodeCode = ref('')
const targetUserIds = ref<string[]>([])

const quickComments = computed(() => {
  const btns = detail.value?.myActiveTask?.buttons || []
  const list = btns.map((b) => b.defaultComment).filter((c): c is string => Boolean(c && c.trim()))
  return Array.from(
    new Set(list.length ? list : ['同意，请按规定办理', '情况属实，同意', '请补充材料后重新提交'])
  )
})

async function loadDetail() {
  if (!props.instanceId) {
    detail.value = null
    return
  }
  loading.value = true
  try {
    const res = await fetchFlowInstanceDetail(props.instanceId)
    detail.value = res
    emit('loaded', res)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载审批状态失败')
  } finally {
    loading.value = false
  }
}

watch(() => props.instanceId, loadDetail, { immediate: true })

async function handleButtonClick(btn: NodeButtonConfig) {
  if (!detail.value?.myActiveTask) return
  if (btn.code === 'RETURN' || btn.code === 'TRANSFER' || btn.code === 'ADD_SIGN') {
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
  await submitAction(btn.code, btn.defaultComment)
}

async function submitAction(
  action: 'AGREE' | 'RETURN' | 'REJECT_END' | 'AGREE_END' | 'TRANSFER' | 'ADD_SIGN',
  fallbackComment?: string
) {
  if (!detail.value?.myActiveTask) return
  acting.value = true
  try {
    const res = await executeFlowActionApi({
      taskId: detail.value.myActiveTask.taskId,
      action,
      comment: comment.value.trim() || fallbackComment || '',
      targetNodeCode: action === 'RETURN' ? targetNodeCode.value || undefined : undefined,
      targetUserIds: action === 'TRANSFER' || action === 'ADD_SIGN' ? targetUserIds.value : undefined
    })
    detail.value = res
    comment.value = ''
    extraDialog.value = false
    ElMessage.success('审批处理成功')
    emit('success', res)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '审批处理失败')
  } finally {
    acting.value = false
  }
}

async function handleConfirmExtra() {
  if ((extraAction.value === 'TRANSFER' || extraAction.value === 'ADD_SIGN') && !targetUserIds.value.length) {
    ElMessage.warning('请选择目标人员')
    return
  }
  await submitAction(extraAction.value)
}

async function handleWithdraw() {
  if (!detail.value) return
  try {
    await ElMessageBox.confirm('确认撤回上一环节的审批操作吗？', '撤回确认', {
      confirmButtonText: '确认撤回',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  acting.value = true
  try {
    const res = await withdrawFlowApi(detail.value.instanceId, comment.value.trim())
    detail.value = res
    ElMessage.success('已撤回')
    emit('success', res)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '撤回失败')
  } finally {
    acting.value = false
  }
}

async function handleCancel() {
  if (!detail.value) return
  try {
    await ElMessageBox.confirm('确认撤销该审批申请吗？撤销后流程将关闭。', '撤销确认', {
      confirmButtonText: '确认撤销',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  acting.value = true
  try {
    const res = await cancelFlowApi(detail.value.instanceId, comment.value.trim())
    detail.value = res
    ElMessage.success('申请已撤销')
    emit('success', res)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '撤销失败')
  } finally {
    acting.value = false
  }
}

function btnType(code: string): 'primary' | 'danger' | 'warning' | 'success' | 'default' {
  if (code === 'AGREE') return 'primary'
  if (code === 'AGREE_END') return 'success'
  if (code === 'REJECT_END') return 'danger'
  if (code === 'RETURN') return 'warning'
  return 'default'
}

defineExpose({ reload: loadDetail })
</script>

<template>
  <div
    v-if="detail && (detail.myActiveTask || detail.canWithdraw || detail.canCancel)"
    v-loading="loading"
    class="fa-flow-panel"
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

    <el-dialog
      v-model="extraDialog"
      :title="
        extraAction === 'RETURN' ? '退回节点选择' : extraAction === 'TRANSFER' ? '转办他人' : '加签人员'
      "
      width="460px"
      append-to-body
    >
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
          <FaDialogPicker
            v-model="targetUserIds"
            code="picker:user"
            :multiple="extraAction === 'ADD_SIGN'"
            placeholder="请选择处理人"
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
.fa-flow-panel {
  padding: 16px 18px;
  border-radius: var(--fa-radius);
  border: 1px solid var(--fa-border);
  background: var(--fa-bg-surface);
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
  color: var(--fa-text-primary);
}
.head-bar {
  width: 3px;
  height: 14px;
  border-radius: 2px;
  background: var(--fa-primary);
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
  color: var(--fa-text-muted);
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
  border-top: 1px dashed var(--fa-border);
  display: flex;
  gap: 10px;
}
</style>
