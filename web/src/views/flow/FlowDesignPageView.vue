<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  createDefaultFlowTree,
  fetchFlowCategories,
  fetchFlowDefDetail,
  publishFlowDefApi,
  saveFlowDefApi,
  type FlowCategoryRecord,
  type FlowTreeNode,
  type FlowVarSchema
} from '@/api/flow'
import SlimFlowDesigner from '@/components/engines/SlimFlow/SlimFlowDesigner.vue'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const savingDef = ref(false)
const publishingDef = ref(false)
const activeTab = ref<'graph' | 'meta'>('graph')
const categories = ref<FlowCategoryRecord[]>([])
const designerRef = ref<InstanceType<typeof SlimFlowDesigner> | null>(null)

const designForm = reactive<{
  defId: string | null
  flowCode: string
  flowName: string
  catId: string
  icon: string
  themeColor: string
  titleTmpl: string
  bizType: string
  bizRef: string
  version: string
  isPublish: number
  remark: string
  varSchema: FlowVarSchema[]
  uiTree: FlowTreeNode
}>({
  defId: null,
  flowCode: '',
  flowName: '',
  catId: '',
  icon: 'Stamp',
  themeColor: '#165DFF',
  titleTmpl: '{starterName}发起的{flowName}',
  bizType: 'SUMMARY',
  bizRef: '',
  version: '1',
  isPublish: 0,
  remark: '',
  varSchema: [{ key: 'days', label: '天数', type: 'number' }],
  uiTree: createDefaultFlowTree()
})

const pageHeading = computed(() =>
  designForm.flowName ? designForm.flowName : designForm.defId ? '流程设计' : '新建审批流程'
)

async function loadData() {
  loading.value = true
  try {
    categories.value = await fetchFlowCategories(true)
    const rawId = route.params.defId
    const defId = typeof rawId === 'string' && rawId.trim() ? rawId.trim() : null
    if (defId) {
      const detail = await fetchFlowDefDetail(defId)
      Object.assign(designForm, {
        defId: detail.defId,
        flowCode: detail.flowCode,
        flowName: detail.flowName,
        catId: detail.catId || '',
        icon: detail.icon || 'Stamp',
        themeColor: detail.themeColor || '#165DFF',
        titleTmpl: detail.titleTmpl || '{starterName}发起的{flowName}',
        bizType: detail.bizType || 'SUMMARY',
        bizRef: detail.bizRef || '',
        version: detail.version || '1',
        isPublish: detail.isPublish ?? 0,
        remark: detail.remark || '',
        varSchema: detail.varSchema?.length ? detail.varSchema : [],
        uiTree: detail.uiTree || createDefaultFlowTree()
      })
      activeTab.value = 'graph'
    } else {
      Object.assign(designForm, {
        defId: null,
        flowCode: '',
        flowName: '',
        catId: categories.value[0]?.id || '',
        icon: 'Stamp',
        themeColor: '#165DFF',
        titleTmpl: '{starterName}发起的{flowName}',
        bizType: 'SUMMARY',
        bizRef: '',
        version: '1',
        isPublish: 0,
        remark: '',
        varSchema: [{ key: 'days', label: '天数', type: 'number' }],
        uiTree: createDefaultFlowTree()
      })
      activeTab.value = 'meta'
    }
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载流程设计失败')
  } finally {
    loading.value = false
  }
}

async function handleSaveDesign() {
  if (!designForm.flowCode.trim() || !designForm.flowName.trim()) {
    activeTab.value = 'meta'
    ElMessage.warning('请先在「基础属性与分支变量」填写流程名称和流程编码')
    return null
  }
  savingDef.value = true
  try {
    const saved = await saveFlowDefApi({
      defId: designForm.defId,
      flowCode: designForm.flowCode.trim(),
      flowName: designForm.flowName.trim(),
      catId: designForm.catId,
      icon: designForm.icon,
      themeColor: designForm.themeColor,
      titleTmpl: designForm.titleTmpl,
      bizType: designForm.bizType,
      bizRef: designForm.bizRef,
      remark: designForm.remark,
      varSchema: designForm.varSchema,
      uiTree: designForm.uiTree
    })
    const prevId = designForm.defId
    designForm.defId = saved.defId
    designForm.version = saved.version
    designForm.isPublish = saved.isPublish
    ElMessage.success('流程设计已保存')
    if (prevId !== saved.defId) {
      await router.replace(`/flow/design/${saved.defId}`)
    }
    return saved
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
    return null
  } finally {
    savingDef.value = false
  }
}

async function handleValidate() {
  activeTab.value = 'graph'
  await designerRef.value?.validate(true)
}

async function handlePublish() {
  const errors = await designerRef.value?.validate(false)
  if (errors && errors.length) {
    activeTab.value = 'graph'
    return
  }
  const saved = await handleSaveDesign()
  if (!saved) return
  publishingDef.value = true
  try {
    const published = await publishFlowDefApi(saved.defId)
    designForm.isPublish = published.isPublish
    designForm.version = published.version
    ElMessage.success(`流程 v${published.version} 发布成功`)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '发布失败')
  } finally {
    publishingDef.value = false
  }
}

function handleBack() {
  if (window.opener) {
    window.close()
  } else {
    void router.push('/flow/manage/def')
  }
}

watch(
  () => route.params.defId,
  (next, prev) => {
    if (next && next !== prev && next !== designForm.defId) {
      void loadData()
    }
  }
)

onMounted(loadData)
</script>

<template>
  <div v-loading="loading" class="studio-page">
    <header class="studio-header">
      <div class="header-left">
        <el-button @click="handleBack">返回列表</el-button>
        <div class="title-wrap">
          <strong class="studio-title">{{ pageHeading }}</strong>
          <span v-if="designForm.flowCode" class="slim-mono code-chip">{{ designForm.flowCode }}</span>
          <el-tag
            v-if="designForm.defId"
            :type="designForm.isPublish === 1 ? 'success' : 'warning'"
            effect="light"
          >
            v{{ designForm.version }} · {{ designForm.isPublish === 1 ? '已发布' : '草稿' }}
          </el-tag>
        </div>
      </div>

      <div class="header-center">
        <el-radio-group v-model="activeTab">
          <el-radio-button value="graph">1. 审批流程画布</el-radio-button>
          <el-radio-button value="meta">2. 基础属性与分支变量</el-radio-button>
        </el-radio-group>
      </div>

      <div class="header-right">
        <el-button @click="handleValidate">合法性校验</el-button>
        <el-button type="primary" plain :loading="savingDef" @click="handleSaveDesign">保存</el-button>
        <el-button type="primary" :loading="publishingDef" @click="handlePublish">发布版本</el-button>
      </div>
    </header>

    <main class="studio-main">
      <div v-show="activeTab === 'graph'" class="graph-pane">
        <SlimFlowDesigner
          ref="designerRef"
          v-model="designForm.uiTree"
          :variables="designForm.varSchema"
          :show-actions="false"
          :saving="savingDef"
          :publishing="publishingDef"
          height="100%"
          @save="handleSaveDesign"
          @publish="handlePublish"
        />
      </div>

      <div v-show="activeTab === 'meta'" class="meta-pane">
        <div class="slim-card meta-card">
          <div class="meta-section-title">流程基础配置</div>
          <el-form label-position="top">
            <div class="meta-grid">
              <el-form-item label="流程名称" required>
                <el-input v-model="designForm.flowName" placeholder="如：采购合同审批" />
              </el-form-item>
              <el-form-item label="流程编码" required>
                <el-input
                  v-model="designForm.flowCode"
                  :disabled="Boolean(designForm.defId)"
                  placeholder="如：contract_approve"
                />
              </el-form-item>
              <el-form-item label="流程分类">
                <el-select v-model="designForm.catId" style="width: 100%">
                  <el-option v-for="c in categories" :key="c.id" :label="c.catName" :value="c.id" />
                </el-select>
              </el-form-item>
              <el-form-item label="单据挂载模式">
                <el-select v-model="designForm.bizType" style="width: 100%">
                  <el-option label="轻量摘要单据（独立审批）" value="SUMMARY" />
                  <el-option label="自定义业务页面（传入路由/组件）" value="CUSTOM_PAGE" />
                  <el-option label="动态表单（预留扩展）" value="DYNAMIC_FORM" />
                </el-select>
              </el-form-item>
              <el-form-item label="实例标题模板">
                <el-input v-model="designForm.titleTmpl" placeholder="{starterName}发起的{flowName}" />
              </el-form-item>
              <el-form-item label="业务页面地址 / 标识（可选）">
                <el-input v-model="designForm.bizRef" placeholder="如：/biz/contract/detail" />
              </el-form-item>
            </div>
            <el-form-item label="流程说明">
              <el-input v-model="designForm.remark" type="textarea" :rows="3" />
            </el-form-item>

            <div class="var-head">
              <span class="meta-section-title" style="margin-bottom: 0">
                分支判断变量声明（供条件分支节点下拉选择）
              </span>
              <el-button
                type="primary"
                plain
                @click="designForm.varSchema.push({ key: '', label: '', type: 'number', required: true })"
              >
                + 新增变量
              </el-button>
            </div>
            <div v-for="(v, idx) in designForm.varSchema" :key="idx" class="var-row">
              <el-input v-model="v.key" placeholder="变量键（如 days）" style="width: 200px" />
              <el-input v-model="v.label" placeholder="中文名称（如 请假天数）" style="width: 220px" />
              <el-select v-model="v.type" style="width: 140px">
                <el-option label="数值" value="number" />
                <el-option label="文本" value="text" />
                <el-option label="字典" value="dict" />
                <el-option label="开关" value="boolean" />
              </el-select>
              <el-input
                v-if="v.type === 'dict'"
                v-model="v.dictType"
                placeholder="字典类型编码"
                style="width: 180px"
              />
              <el-checkbox
                :model-value="v.required !== false"
                @update:model-value="(val: unknown) => (v.required = Boolean(val))"
              >
                必填
              </el-checkbox>
              <el-button link type="danger" @click="designForm.varSchema.splice(idx, 1)">删除</el-button>
            </div>
          </el-form>
        </div>
      </div>
    </main>
  </div>
</template>

<style lang="scss" scoped>
.studio-page {
  width: 100vw;
  height: 100vh;
  display: flex;
  flex-direction: column;
  background: var(--slim-bg-canvas);
  overflow: hidden;
}
.studio-header {
  flex-shrink: 0;
  height: 58px;
  padding: 0 20px;
  background: var(--slim-bg-surface);
  border-bottom: 1px solid var(--slim-border);
  display: grid;
  grid-template-columns: 1fr auto 1fr;
  align-items: center;
  gap: 16px;
}
.header-left {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}
.title-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}
.studio-title {
  font-size: 16px;
  color: var(--slim-text-primary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.code-chip {
  padding: 2px 8px;
  border-radius: 5px;
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  font-size: 12.5px;
  color: var(--slim-text-secondary);
}
.header-center {
  display: flex;
  justify-content: center;
}
.header-right {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}
.studio-main {
  flex: 1;
  min-height: 0;
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
}
.graph-pane {
  flex: 1;
  min-height: 0;
}
.meta-pane {
  flex: 1;
  overflow: auto;
}
.meta-card {
  width: 100%;
  padding: 22px 26px;
}
.meta-section-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--slim-text-primary);
  padding-left: 10px;
  border-left: 3px solid var(--slim-primary);
  margin-bottom: 16px;
}
.meta-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0 20px;
}
.var-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 16px 0 12px;
}
.var-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}
@media (max-width: 1080px) {
  .meta-grid {
    grid-template-columns: 1fr;
  }
}
</style>
