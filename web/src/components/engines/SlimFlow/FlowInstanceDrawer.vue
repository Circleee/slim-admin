<script setup lang="ts">
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchFlowInstanceDetail, type FlowTrackView, type InstanceDetailView } from '@/api/flow'
import SlimUpload from '@/components/common/SlimUpload.vue'
import SlimFlowPanel from './SlimFlowPanel.vue'
import SlimFlowTimeline from './SlimFlowTimeline.vue'

const props = defineProps<{
  modelValue: boolean
  instanceId: string | null
  taskId?: string
  initialDetail?: InstanceDetailView
  initialTrack?: FlowTrackView
  demoMode?: boolean
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', val: boolean): void
  (e: 'changed'): void
}>()

const loading = ref(false)
const detail = ref<InstanceDetailView | null>(null)
const timelineRef = ref<InstanceType<typeof SlimFlowTimeline> | null>(null)

watch(
  [() => props.modelValue, () => props.instanceId, () => props.taskId, () => props.initialDetail],
  async (_, __, onCleanup) => {
    let stale = false
    onCleanup(() => {
      stale = true
    })
    detail.value = null
    loading.value = false
    if (!props.modelValue || !props.instanceId) return
    if (props.initialDetail && props.initialDetail.instanceId === props.instanceId) {
      detail.value = props.initialDetail
      return
    }
    loading.value = true
    try {
      const result = await fetchFlowInstanceDetail(props.instanceId, props.taskId)
      if (!stale && result.instanceId === props.instanceId) detail.value = result
    } catch (err: unknown) {
      if (stale) return
      ElMessage.error(err instanceof Error ? err.message : '加载流程详情失败')
    } finally {
      if (!stale) loading.value = false
    }
  },
  { immediate: true }
)

function statusTag(status: string): {
  label: string
  type: 'primary' | 'success' | 'danger' | 'info' | 'warning'
} {
  switch (status) {
    case 'RUNNING':
      return { label: '审批中', type: 'primary' }
    case 'APPROVED':
      return { label: '已通过', type: 'success' }
    case 'REJECTED':
      return { label: '已拒绝', type: 'danger' }
    case 'CANCELED':
      return { label: '已撤销', type: 'info' }
    case 'TERMINATED':
      return { label: '已终止', type: 'warning' }
    default:
      return { label: status || '-', type: 'info' }
  }
}

async function onActionSuccess(updated: InstanceDetailView) {
  if (!props.modelValue || updated.instanceId !== props.instanceId) return
  detail.value = updated
  await timelineRef.value?.reload()
  emit('changed')
}
</script>

<template>
  <el-drawer
    :model-value="modelValue"
    :title="detail ? `${detail.title}（${detail.instanceNo}）` : '审批单详情'"
    size="780px"
    @update:model-value="(v: boolean) => emit('update:modelValue', v)"
  >
    <div v-loading="loading" class="ins-drawer-body">
      <template v-if="detail">
        <div class="ins-meta-card">
          <div class="ins-meta-top">
            <span class="ins-flow-name">{{ detail.flowName }}</span>
            <el-tag :type="statusTag(detail.bizStatus).type" effect="light">
              {{ statusTag(detail.bizStatus).label }}
            </el-tag>
          </div>
          <el-descriptions :column="2" border>
            <el-descriptions-item label="流程单号">
              <span class="slim-mono">{{ detail.instanceNo }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="发起人">
              {{ detail.starterName }}{{ detail.starterOrgName ? `（${detail.starterOrgName}）` : '' }}
            </el-descriptions-item>
            <el-descriptions-item label="发起时间">
              <span class="slim-mono">{{ detail.startTime }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="当前环节">
              {{
                detail.currentNodeNames?.length
                  ? detail.currentNodeNames.join('、')
                  : statusTag(detail.bizStatus).label
              }}
            </el-descriptions-item>
            <el-descriptions-item v-if="detail.currentAssignees?.length" label="当前待办人" :span="2">
              <div class="assignee-strip">
                <el-tag v-for="u in detail.currentAssignees" :key="u.id" type="info" effect="light">
                  {{ u.realName }}{{ u.orgName ? `（${u.orgName}）` : '' }}
                </el-tag>
              </div>
            </el-descriptions-item>
          </el-descriptions>
        </div>

        <div v-if="detail.bizSummary && Object.keys(detail.bizSummary).length" class="summary-card">
          <div class="sec-title">单据摘要信息</div>
          <el-descriptions :column="2" border>
            <el-descriptions-item
              v-for="(val, key) in detail.bizSummary"
              :key="String(key)"
              :label="String(key)"
            >
              {{ val ?? '-' }}
            </el-descriptions-item>
          </el-descriptions>
        </div>

        <div v-if="detail.attachments?.length" class="summary-card">
          <div class="sec-title">相关附件</div>
          <SlimUpload :model-value="detail.attachments" readonly />
        </div>

        <SlimFlowPanel
          :instance-id="detail.instanceId"
          :task-id="taskId"
          :initial-detail="detail"
          :demo-mode="demoMode"
          @success="onActionSuccess"
        />

        <div class="summary-card">
          <div class="sec-title">审批轨迹与流程进度</div>
          <SlimFlowTimeline
            ref="timelineRef"
            :instance-id="detail.instanceId"
            :initial-track="initialTrack"
            mode="both"
            graph-height="380px"
          />
        </div>
      </template>
    </div>
  </el-drawer>
</template>

<style lang="scss" scoped>
.ins-drawer-body {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.ins-meta-card,
.summary-card {
  padding: 14px 16px;
  border-radius: var(--slim-radius);
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-surface);
}
.ins-meta-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}
.ins-flow-name {
  font-size: 15px;
  font-weight: 600;
  color: var(--slim-text-primary);
}
.sec-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--slim-text-primary);
  margin-bottom: 10px;
  padding-left: 8px;
  border-left: 3px solid var(--slim-primary);
}
.assignee-strip {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
</style>
