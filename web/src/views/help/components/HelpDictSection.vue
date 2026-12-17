<script setup lang="ts">
import { ref } from 'vue'
import SlimDictSelect from '@/components/common/SlimDictSelect.vue'
import SlimDictTag from '@/components/common/SlimDictTag.vue'
import { copyHelpCode } from './helpUtils'

const demoDictType = ref('sys_org_type')
const demoSingleVal = ref('研发部门')
const demoRadioVal = ref('1')
const demoMultiVal = ref<string[]>(['研发部门', '职能部门'])

const DEMO_DICT_TYPES = [
  { label: '机构类型 (sys_org_type)', value: 'sys_org_type' },
  { label: '用户性别 (sys_user_gender)', value: 'sys_user_gender' },
  { label: '通用状态 (sys_common_status)', value: 'sys_common_status' },
  { label: '通知类型 (sys_notice_type)', value: 'sys_notice_type' },
  { label: '数据范围 (sys_data_scope)', value: 'sys_data_scope' },
  { label: '【树形】业务事项分类 (biz_issue_category)', value: 'biz_issue_category' },
  { label: '【动态表+树形】组织机构字典 (dyn_org_list)', value: 'dyn_org_list' },
  { label: '【动态表】系统角色字典 (dyn_role_list)', value: 'dyn_role_list' }
]

const CODE_DICT_SELECT = `<script setup lang="ts">
import { ref } from 'vue'
import SlimDictSelect from '@/components/common/SlimDictSelect.vue'

const gender = ref('1')
const orgTypes = ref<string[]>([])
${'</'}script>

<template>
  <!-- 1. 标准下拉选择 -->
  <SlimDictSelect v-model="gender" dict-type="sys_user_gender" placeholder="请选择性别" width="200px" />

  <!-- 2. 单选按钮组模式 -->
  <SlimDictSelect v-model="gender" dict-type="sys_user_gender" mode="radio" />

  <!-- 3. 多选模式 -->
  <SlimDictSelect v-model="orgTypes" dict-type="sys_org_type" multiple placeholder="支持多选" />

  <!-- 4. 树形字典（自动识别层级切换为树形下拉，也可显式指定 mode="tree"） -->
  <SlimDictSelect v-model="category" dict-type="biz_issue_category" placeholder="请选择事项分类" />
</template>`

const CODE_DICT_TAG = `<script setup lang="ts">
import SlimDictTag from '@/components/common/SlimDictTag.vue'
import { useDictStore } from '@/stores/dict'

const dictStore = useDictStore()
// 在 JS/TS 逻辑中读取中文标签（内置防重复请求缓存）
await dictStore.loadDict('sys_notice_type')
const label = dictStore.getLabel('sys_notice_type', '1') // => '系统通知'
${'</'}script>

<template>
  <!-- 在 el-table 列中自动翻译为带语义色的标签 -->
  <el-table-column label="通知类型" width="120">
    <template #default="{ row }">
      <SlimDictTag dict-type="sys_notice_type" :value="row.noticeType" />
    </template>
  </el-table-column>
</template>`

const DICT_SELECT_PROPS = [
  {
    name: 'modelValue / v-model',
    type: 'string | string[]',
    def: "''",
    desc: '绑定值；开启 multiple 时为字符串数组'
  },
  {
    name: 'dictType',
    type: 'string（必填）',
    def: '-',
    desc: '字典管理中的字典类型编码，如 sys_user_gender、biz_issue_category'
  },
  {
    name: 'mode',
    type: "'select' | 'radio' | 'tree'",
    def: "'select'",
    desc: '渲染模式：下拉选择（遇到树形字典时自动切换为树形下拉）、单选框组或强制树形下拉'
  },
  {
    name: 'checkStrictly',
    type: 'boolean',
    def: 'true',
    desc: '树形模式下是否允许选择任意父级节点（false 时仅可选叶子节点）'
  },
  { name: 'multiple', type: 'boolean', def: 'false', desc: '是否开启多选（select / tree 模式生效）' },
  { name: 'clearable', type: 'boolean', def: 'true', desc: '是否允许清空' },
  { name: 'width', type: 'string', def: "'100%'", desc: '下拉框宽度，如 180px' },
  { name: 'placeholder', type: 'string', def: "'请选择'", desc: '占位提示文字' }
]

const DICT_SELECT_EVENTS = [
  {
    kind: '事件',
    name: '@update:modelValue',
    params: 'val: string | string[]',
    desc: 'v-model 双向绑定同步事件（单选返回字符串，多选返回字符串数组，清空时返回空字符串或空数组）'
  },
  {
    kind: '事件',
    name: '@change',
    params: 'val: string | string[]',
    desc: '选中项发生变化时触发（下拉/单选/树形模式均生效），常用于联动查询或重置关联表单项'
  }
]

const DICT_TAG_PROPS = [
  { name: 'dictType', type: 'string（必填）', def: '-', desc: '字典类型编码' },
  {
    name: 'value',
    type: 'string | number | null',
    def: '-',
    desc: '原始字典键值，自动匹配字典项标签与 tagType 颜色'
  }
]
</script>

<template>
  <div class="doc-stack">
    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>1. 在线交互演示</h3>
      </div>
      <div class="demo-body">
        <div class="demo-row">
          <span class="demo-label">切换演示字典：</span>
          <el-select
            v-model="demoDictType"
            style="width: 240px"
            @change="
              () => {
                demoSingleVal = ''
                demoMultiVal = []
              }
            "
          >
            <el-option v-for="d in DEMO_DICT_TYPES" :key="d.value" :label="d.label" :value="d.value" />
          </el-select>
        </div>

        <div class="demo-grid">
          <div class="demo-box">
            <div class="demo-box-title">SlimDictSelect 下拉选择 + SlimDictTag 实时翻译</div>
            <div class="demo-inline">
              <SlimDictSelect v-model="demoSingleVal" :dict-type="demoDictType" width="200px" />
              <span class="demo-arrow">→</span>
              <SlimDictTag :dict-type="demoDictType" :value="demoSingleVal" />
              <span class="slim-mono raw-hint">原始值：{{ demoSingleVal || '空' }}</span>
            </div>
          </div>

          <div class="demo-box">
            <div class="demo-box-title">SlimDictSelect 单选框模式（sys_user_gender）</div>
            <div class="demo-inline">
              <SlimDictSelect v-model="demoRadioVal" dict-type="sys_user_gender" mode="radio" />
              <SlimDictTag dict-type="sys_user_gender" :value="demoRadioVal" />
            </div>
          </div>

          <div class="demo-box">
            <div class="demo-box-title">SlimDictSelect 多选模式</div>
            <div class="demo-inline">
              <SlimDictSelect v-model="demoMultiVal" :dict-type="demoDictType" multiple width="280px" />
              <div class="tag-strip">
                <SlimDictTag v-for="v in demoMultiVal" :key="v" :dict-type="demoDictType" :value="v" />
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <div class="code-two-col">
      <div class="slim-card doc-card">
        <div class="doc-head">
          <span class="title-bar" />
          <h3>2. SlimDictSelect 表单选择示例</h3>
          <el-button link type="primary" style="margin-left: auto" @click="copyHelpCode(CODE_DICT_SELECT)">
            复制代码
          </el-button>
        </div>
        <pre class="code-block"><code>{{ CODE_DICT_SELECT }}</code></pre>
      </div>

      <div class="slim-card doc-card">
        <div class="doc-head">
          <span class="title-bar" />
          <h3>3. SlimDictTag 标签翻译与 Store 用法</h3>
          <el-button link type="primary" style="margin-left: auto" @click="copyHelpCode(CODE_DICT_TAG)">
            复制代码
          </el-button>
        </div>
        <pre class="code-block"><code>{{ CODE_DICT_TAG }}</code></pre>
      </div>
    </div>

    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>4. Props 与事件回调说明</h3>
      </div>
      <div class="doc-tables">
        <div class="sub-h4">SlimDictSelect Props</div>
        <el-table :data="DICT_SELECT_PROPS" stripe style="width: 100%">
          <el-table-column prop="name" label="参数名" width="190">
            <template #default="{ row }">
              <code class="inline-code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="type" label="类型" width="180" />
          <el-table-column prop="def" label="默认值" width="110" />
          <el-table-column prop="desc" label="说明" min-width="260" />
        </el-table>

        <div class="sub-h4" style="margin-top: 18px">SlimDictSelect 事件回调（Events）</div>
        <el-table :data="DICT_SELECT_EVENTS" stripe style="width: 100%">
          <el-table-column prop="kind" label="类别" width="85" align="center">
            <template #default="{ row }">
              <el-tag type="primary" effect="light">{{ row.kind }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="事件名" width="190">
            <template #default="{ row }">
              <code class="inline-code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="params" label="回调参数" width="220">
            <template #default="{ row }">
              <span class="slim-mono">{{ row.params }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="desc" label="说明" min-width="260" />
        </el-table>

        <div class="sub-h4" style="margin-top: 18px">SlimDictTag Props</div>
        <el-table :data="DICT_TAG_PROPS" stripe style="width: 100%">
          <el-table-column prop="name" label="参数名" width="190">
            <template #default="{ row }">
              <code class="inline-code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="type" label="类型" width="180" />
          <el-table-column prop="def" label="默认值" width="110" />
          <el-table-column prop="desc" label="说明" min-width="260" />
        </el-table>
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss" src="./helpDocs.scss" />
