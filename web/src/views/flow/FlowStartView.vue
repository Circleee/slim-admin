<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { fetchStartableFlows, type StartableFlowItem } from '@/api/flow'
import FaDictSelect from '@/components/common/FaDictSelect.vue'
import FaFlowStartButton from '@/components/engines/FaFlow/FaFlowStartButton.vue'
import FaUpload from '@/components/common/FaUpload.vue'

const router = useRouter()
const loading = ref(false)
const keyword = ref('')
const flows = ref<StartableFlowItem[]>([])

const startDrawer = ref(false)
const activeFlow = ref<StartableFlowItem | null>(null)
const formTitle = ref('')
const formReason = ref('')
const formAttachments = ref<string[]>([])
const formVars = reactive<Record<string, unknown>>({})

async function loadFlows() {
  loading.value = true
  try {
    flows.value = await fetchStartableFlows()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载可发起流程失败')
  } finally {
    loading.value = false
  }
}

const groupedFlows = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  const filtered = flows.value.filter(
    (f) =>
      !kw ||
      f.flowName.toLowerCase().includes(kw) ||
      f.flowCode.toLowerCase().includes(kw) ||
      f.catName.includes(kw)
  )
  const map = new Map<string, StartableFlowItem[]>()
  for (const f of filtered) {
    const key = f.catName || '通用审批'
    if (!map.has(key)) map.set(key, [])
    map.get(key)!.push(f)
  }
  return Array.from(map.entries()).map(([catName, items]) => ({ catName, items }))
})

function openStartDrawer(flow: StartableFlowItem) {
  activeFlow.value = flow
  formTitle.value = ''
  formReason.value = ''
  formAttachments.value = []
  Object.keys(formVars).forEach((k) => delete formVars[k])
  for (const v of flow.varSchema || []) {
    formVars[v.key] = v.type === 'number' ? 1 : ''
  }
  startDrawer.value = true
}

const bizSummary = computed<Record<string, unknown>>(() => {
  const res: Record<string, unknown> = {}
  if (activeFlow.value?.varSchema?.length) {
    for (const v of activeFlow.value.varSchema) {
      if (formVars[v.key] !== undefined && formVars[v.key] !== '') {
        res[v.label || v.key] = formVars[v.key]
      }
    }
  }
  if (formReason.value.trim()) {
    res['申请事由'] = formReason.value.trim()
  }
  return res
})

function onStarted() {
  startDrawer.value = false
  void router.push('/flow/started')
}

onMounted(loadFlows)
</script>

<template>
  <div v-loading="loading" class="start-page">
    <div class="fa-card start-head">
      <div class="head-left">
        <span class="head-bar" />
        <h2 class="fa-display-title">发起审批申请</h2>
        <span class="head-sub">共 {{ flows.length }} 条可用流程</span>
      </div>
      <div class="head-right">
        <el-input v-model="keyword" placeholder="搜索流程名称或分类..." clearable style="width: 240px" />
        <el-button @click="loadFlows">刷新</el-button>
      </div>
    </div>

    <div class="groups-scroll">
      <el-empty
        v-if="!groupedFlows.length"
        description="暂无可发起的已发布流程，请先在「流程模型」发布流程"
      />
      <div v-for="g in groupedFlows" :key="g.catName" class="fa-card group-block">
        <div class="group-title">{{ g.catName }}</div>
        <div class="flow-grid">
          <div v-for="item in g.items" :key="item.defId" class="flow-tile" @click="openStartDrawer(item)">
            <div class="tile-badge" :style="{ background: item.themeColor || 'var(--fa-primary)' }">
              {{ item.flowName.slice(0, 1) }}
            </div>
            <div class="tile-info">
              <div class="tile-name">{{ item.flowName }}</div>
              <div class="tile-desc">{{ item.remark || '点击填写并提交审批申请' }}</div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <el-drawer
      v-model="startDrawer"
      :title="activeFlow ? `发起审批 · ${activeFlow.flowName}` : '发起审批'"
      size="540px"
    >
      <el-form v-if="activeFlow" label-position="top">
        <el-form-item label="申请标题（留空按流程模板自动生成）">
          <el-input v-model="formTitle" :placeholder="`如：${activeFlow.flowName}`" />
        </el-form-item>

        <template v-for="v in activeFlow.varSchema || []" :key="v.key">
          <el-form-item :label="v.label || v.key" required>
            <el-input-number
              v-if="v.type === 'number'"
              v-model="formVars[v.key] as number"
              :min="0"
              style="width: 100%"
            />
            <FaDictSelect
              v-else-if="v.type === 'dict' && v.dictType"
              :model-value="String(formVars[v.key] ?? '')"
              :dict-type="v.dictType"
              @update:model-value="(val) => (formVars[v.key] = val)"
            />
            <el-input v-else v-model="formVars[v.key] as string" :placeholder="`请输入${v.label || v.key}`" />
          </el-form-item>
        </template>

        <el-form-item label="申请事由 / 补充说明">
          <el-input
            v-model="formReason"
            type="textarea"
            :rows="4"
            placeholder="请详细说明申请背景与依据..."
          />
        </el-form-item>

        <el-form-item label="证明材料 / 附件（可选）">
          <FaUpload v-model="formAttachments" category="flow" />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="startDrawer = false">取消</el-button>
        <FaFlowStartButton
          v-if="activeFlow"
          :flow-code="activeFlow.flowCode"
          :biz-type="activeFlow.bizType"
          :biz-ref="activeFlow.bizRef"
          :title="formTitle"
          :biz-summary="bizSummary"
          :attachments="formAttachments"
          :variables="formVars"
          button-text="保存"
          @started="onStarted"
        />
      </template>
    </el-drawer>
  </div>
</template>

<style lang="scss" scoped>
.start-page {
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.start-head {
  flex-shrink: 0;
  padding: 14px 18px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}
.head-left,
.head-right {
  display: flex;
  align-items: center;
  gap: 10px;
}
.head-bar {
  width: 3px;
  height: 15px;
  border-radius: 2px;
  background: var(--fa-primary);
}
.head-left h2 {
  margin: 0;
  font-size: 16px;
}
.head-sub {
  font-size: 13px;
  color: var(--fa-text-muted);
}
.groups-scroll {
  flex: 1;
  min-height: 0;
  overflow: auto;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.group-block {
  padding: 16px 18px;
}
.group-title {
  font-size: 14.5px;
  font-weight: 600;
  color: var(--fa-text-primary);
  margin-bottom: 14px;
  padding-left: 8px;
  border-left: 3px solid var(--fa-primary);
}
.flow-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 12px;
}
.flow-tile {
  padding: 14px 16px;
  border-radius: var(--fa-radius);
  border: 1px solid var(--fa-border);
  background: var(--fa-bg-subtle);
  display: flex;
  align-items: flex-start;
  gap: 12px;
  cursor: pointer;
  transition:
    border-color 0.16s ease,
    box-shadow 0.16s ease,
    transform 0.16s ease;
}
.flow-tile:hover {
  border-color: var(--fa-primary);
  background: var(--fa-bg-surface);
  box-shadow: 0 6px 16px rgba(15, 23, 42, 0.06);
  transform: translateY(-1px);
}
.tile-badge {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  color: #fff;
  font-size: 16px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.tile-info {
  min-width: 0;
}
.tile-name {
  font-size: 14.5px;
  font-weight: 600;
  color: var(--fa-text-primary);
}
.tile-desc {
  margin-top: 4px;
  font-size: 12.5px;
  color: var(--fa-text-muted);
  line-height: 1.45;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
</style>
