<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchFlowTrack, type FlowTrackView } from '@/api/flow'
import SlimFlowDesigner from './SlimFlowDesigner.vue'

const props = withDefaults(
  defineProps<{
    instanceId: string | null
    mode?: 'timeline' | 'graph' | 'both'
    graphHeight?: string
    initialTrack?: FlowTrackView
  }>(),
  {
    mode: 'both',
    graphHeight: '420px'
  }
)

const loading = ref(false)
const activeTab = ref<'timeline' | 'graph'>('timeline')
const track = ref<FlowTrackView | null>(null)

const returnArcs = computed(() => {
  const list = track.value?.timeline || []
  return list
    .filter(
      (item) => item.action === 'REJECT' && item.targetNodeCode && item.targetNodeCode !== item.nodeCode
    )
    .map((item) => ({
      id: item.id,
      source: item.nodeCode,
      target: item.targetNodeCode!,
      label: `退回 · ${item.operatorName}`
    }))
})

let requestSeq = 0
onBeforeUnmount(() => {
  requestSeq++
})

async function loadTrack() {
  const seq = ++requestSeq
  track.value = null
  if (props.initialTrack) {
    loading.value = false
    track.value = props.initialTrack
    return
  }
  if (!props.instanceId) {
    loading.value = false
    return
  }
  loading.value = true
  try {
    const result = await fetchFlowTrack(props.instanceId)
    if (seq === requestSeq) track.value = result
  } catch (err: unknown) {
    if (seq !== requestSeq) return
    ElMessage.error(err instanceof Error ? err.message : '加载审批轨迹失败')
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

watch([() => props.instanceId, () => props.initialTrack], loadTrack, { immediate: true })

function tagType(actionLabel: string): 'success' | 'danger' | 'warning' | 'primary' | 'info' {
  if (actionLabel.includes('拒绝') || actionLabel.includes('终止')) return 'danger'
  if (actionLabel.includes('退回')) return 'warning'
  if (actionLabel.includes('通过')) return 'success'
  if (actionLabel.includes('发起')) return 'primary'
  return 'info'
}

defineExpose({ reload: loadTrack })
</script>

<template>
  <div v-loading="loading" class="slim-flow-timeline">
    <el-tabs v-if="mode === 'both'" v-model="activeTab">
      <el-tab-pane label="审批时间线" name="timeline" />
      <el-tab-pane label="流程图进度" name="graph" />
    </el-tabs>

    <div v-if="mode === 'timeline' || (mode === 'both' && activeTab === 'timeline')" class="timeline-wrap">
      <el-empty v-if="!track?.timeline?.length" description="暂无审批记录" :image-size="68" />
      <el-timeline v-else>
        <el-timeline-item
          v-for="item in track.timeline"
          :key="item.id"
          :timestamp="item.time"
          placement="top"
          :type="tagType(item.actionLabel) as any"
        >
          <div class="tl-card">
            <div class="tl-head">
              <strong>{{ item.nodeName }}</strong>
              <el-tag :type="tagType(item.actionLabel)" effect="light">{{ item.actionLabel }}</el-tag>
              <span class="tl-user">
                {{ item.operatorName }}{{ item.operatorOrgName ? ` · ${item.operatorOrgName}` : '' }}
              </span>
            </div>
            <div v-if="item.comment" class="tl-comment">{{ item.comment }}</div>
          </div>
        </el-timeline-item>
      </el-timeline>
    </div>

    <div v-else-if="track?.uiTree" class="graph-wrap">
      <SlimFlowDesigner
        :model-value="track.uiTree"
        :highlight-map="track.highlightMap"
        :return-arcs="returnArcs"
        readonly
        :height="graphHeight"
      />
    </div>
  </div>
</template>

<style lang="scss" scoped>
.slim-flow-timeline {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.timeline-wrap {
  padding: 6px 4px;
}
.tl-card {
  padding: 10px 14px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
}
.tl-head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  font-size: 13.5px;
}
.tl-user {
  margin-left: auto;
  color: var(--slim-text-muted);
  font-size: 12.5px;
}
.tl-comment {
  margin-top: 6px;
  font-size: 13px;
  color: var(--slim-text-secondary);
  line-height: 1.5;
}
</style>
