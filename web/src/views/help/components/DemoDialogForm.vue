<script setup lang="ts">
import { reactive } from 'vue'
import { ElMessage } from 'element-plus'

export interface DemoDialogResult {
  title: string
  category: string
  remark: string
}

const props = withDefaults(
  defineProps<{
    initialTitle?: string
    initialCategory?: string
    showNestedHint?: boolean
  }>(),
  {
    initialTitle: '',
    initialCategory: '审批意见',
    showNestedHint: false
  }
)

const form = reactive<DemoDialogResult>({
  title: props.initialTitle,
  category: props.initialCategory,
  remark: ''
})

async function submit(): Promise<DemoDialogResult | false> {
  if (!form.title.trim()) {
    ElMessage.warning('请输入标题后再提交')
    return false
  }
  // 模拟异步接口提交（触发确认按钮自动 loading）
  await new Promise((resolve) => window.setTimeout(resolve, 480))
  return {
    title: form.title.trim(),
    category: form.category,
    remark: form.remark.trim()
  }
}

defineExpose({ submit })
</script>

<template>
  <el-form label-position="top">
    <el-form-item label="事项标题" required>
      <el-input v-model="form.title" placeholder="例如：同意本次预算调整申请" clearable />
    </el-form-item>
    <el-form-item label="分类标签">
      <el-radio-group v-model="form.category">
        <el-radio-button value="审批意见">审批意见</el-radio-button>
        <el-radio-button value="批量操作">批量操作</el-radio-button>
        <el-radio-button value="快捷备注">快捷备注</el-radio-button>
      </el-radio-group>
    </el-form-item>
    <el-form-item label="补充说明">
      <el-input
        v-model="form.remark"
        type="textarea"
        :rows="3"
        placeholder="关闭弹窗后组件自动销毁，再次打开无脏数据残留"
      />
    </el-form-item>
    <div v-if="showNestedHint" class="nested-tip">
      当前弹窗支持直接
      <code>await openDialogAsync(...)</code>
      接收返回值，也支持在内部继续嵌套调用
      <code>openDialog</code>
      。
    </div>
  </el-form>
</template>

<style lang="scss" scoped>
.nested-tip {
  padding: 9px 12px;
  border-radius: var(--slim-radius);
  background: var(--slim-primary-soft);
  color: var(--slim-primary);
  font-size: 12.5px;
  line-height: 1.55;
}
</style>
