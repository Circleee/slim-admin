<script setup lang="ts">
import { ref } from 'vue'
import SlimUpload from '@/components/common/SlimUpload.vue'
import { copyHelpCode } from './helpUtils'

const demoUploadFiles = ref<string[]>([])
const demoUploadImages = ref<string[]>([])
const demoUploadAvatar = ref('')
const demoUploadReadonly = ref(false)

const CODE_UPLOAD_DEMO = `<script setup lang="ts">
import { ref } from 'vue'
import SlimUpload from '@/components/common/SlimUpload.vue'

const attachments = ref<string[]>([])
const photos = ref<string[]>([])
const avatarUrl = ref('')
${'</'}script>

<template>
  <!-- 1. 拖拽附件上传（自动限制大小与数量，支持下载与删除） -->
  <SlimUpload v-model="attachments" mode="file" drag :limit="5" :max-size-mb="10" category="biz_doc" />

  <!-- 2. 照片墙模式（自带全屏大图预览） -->
  <SlimUpload v-model="photos" mode="image" :limit="6" category="biz_photo" />

  <!-- 3. 头像单图上传（v-model 直接绑定单个 URL 字符串） -->
  <SlimUpload v-model="avatarUrl" mode="avatar" category="avatar" />

  <!-- 4. 详情页只读预览模式 -->
  <SlimUpload :model-value="attachments" mode="file" readonly />
</template>`

const UPLOAD_PROPS = [
  {
    name: 'modelValue / v-model',
    type: 'string | string[]',
    def: '[]',
    desc: '已上传文件的访问地址，avatar 或单文件场景可直接绑定字符串'
  },
  {
    name: 'mode',
    type: "'file' | 'image' | 'avatar'",
    def: "'file'",
    desc: '展示与交互模式：通用附件列表、照片墙或头像上传'
  },
  { name: 'category', type: 'string', def: "'general'", desc: '文件归档分类标识，记录至平台文件管理' },
  { name: 'limit', type: 'number', def: '5', desc: '最多允许上传文件数（avatar 模式固定为 1）' },
  { name: 'maxSizeMb', type: 'number', def: '10', desc: '单个文件最大体积限制（MB）' },
  { name: 'drag', type: 'boolean', def: 'false', desc: 'file 模式下是否启用拖拽上传区域' },
  {
    name: 'readonly',
    type: 'boolean',
    def: 'false',
    desc: '只读预览模式（隐藏上传与移除按钮，保留大图预览与下载）'
  },
  { name: 'disabled', type: 'boolean', def: 'false', desc: '是否禁用上传与删除操作' },
  { name: 'accept', type: 'string', def: "''", desc: '限制可选文件扩展名或 MIME 类型，如 .pdf,.docx' },
  { name: 'tip', type: 'string', def: "''", desc: '上传区底部自定义提示文案' }
]

const UPLOAD_EVENTS = [
  {
    kind: '事件',
    name: '@update:modelValue',
    params: 'value: string | string[]',
    desc: '文件上传成功或移除后同步最新 URL（单文件/头像为字符串，多文件为数组）'
  },
  {
    kind: '事件',
    name: '@change',
    params: 'value: string | string[]',
    desc: '文件列表发生变化（新增上传或删除）时触发，适合触发 el-form 字段校验'
  },
  {
    kind: '事件',
    name: '@uploaded',
    params: 'record: FileRecord',
    desc: '单个文件上传完成时触发，返回后端保存的完整文件记录（含 url、originalName、fileSize 等）'
  }
]
</script>

<template>
  <div class="doc-stack">
    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>1. 在线交互演示</h3>
        <div class="demo-switcher">
          <span>只读预览模式：</span>
          <el-switch v-model="demoUploadReadonly" />
        </div>
      </div>
      <div class="demo-body">
        <div class="demo-grid">
          <div class="demo-box">
            <div class="demo-box-title">拖拽附件上传（mode="file" + drag）</div>
            <SlimUpload
              v-model="demoUploadFiles"
              mode="file"
              drag
              :limit="5"
              :readonly="demoUploadReadonly"
              category="help_demo"
            />
          </div>

          <div class="demo-box">
            <div class="demo-box-title">照片墙与大图预览（mode="image"）</div>
            <SlimUpload
              v-model="demoUploadImages"
              mode="image"
              :limit="6"
              :readonly="demoUploadReadonly"
              category="help_demo"
              tip="支持 PNG/JPG/WEBP 格式，点击缩略图可全屏预览"
            />
          </div>

          <div class="demo-box">
            <div class="demo-box-title">头像单图上传（mode="avatar"）</div>
            <SlimUpload
              v-model="demoUploadAvatar"
              mode="avatar"
              :readonly="demoUploadReadonly"
              category="avatar"
              tip="单图模式直接绑定 URL 字符串，支持悬停预览与更换"
            />
          </div>
        </div>
      </div>
    </div>

    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>2. 代码接入示例</h3>
        <el-button link type="primary" style="margin-left: auto" @click="copyHelpCode(CODE_UPLOAD_DEMO)">
          复制代码
        </el-button>
      </div>
      <pre class="code-block"><code>{{ CODE_UPLOAD_DEMO }}</code></pre>
    </div>

    <div class="slim-card doc-card">
      <div class="doc-head">
        <span class="title-bar" />
        <h3>3. Props 与事件回调说明</h3>
      </div>
      <div class="doc-tables">
        <div class="sub-h4">Props 属性</div>
        <el-table :data="UPLOAD_PROPS" stripe style="width: 100%">
          <el-table-column prop="name" label="参数名" width="190">
            <template #default="{ row }">
              <code class="inline-code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="type" label="类型" width="180" />
          <el-table-column prop="def" label="默认值" width="120" />
          <el-table-column prop="desc" label="说明" min-width="260" />
        </el-table>

        <div class="sub-h4" style="margin-top: 18px">事件回调（Events）</div>
        <el-table :data="UPLOAD_EVENTS" stripe style="width: 100%">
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
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss" src="./helpDocs.scss" />
