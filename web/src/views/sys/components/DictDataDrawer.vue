<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { saveDictDataApi, updateDictDataApi, type DictDataRecord, type DictTypeRecord } from '@/api/system'
import { buildDictTree, useDictStore, type DictTreeNode } from '@/stores/dict'

const emit = defineEmits<{
  saved: []
}>()

const dictStore = useDictStore()

const TAG_OPTIONS = [
  { label: '默认灰', value: '' },
  { label: '主色蓝', value: 'primary' },
  { label: '成功绿', value: 'success' },
  { label: '提示灰', value: 'info' },
  { label: '警告橙', value: 'warning' },
  { label: '危险红', value: 'danger' }
]

const visible = ref(false)
const isEdit = ref(false)
const saving = ref(false)
const isTree = ref(false)
const allItems = ref<DictDataRecord[]>([])

const form = reactive({
  id: '',
  parentId: '0',
  dictType: '',
  dictLabel: '',
  dictValue: '',
  tagType: '',
  sortNo: 10,
  isDefault: false,
  disabled: false,
  remark: ''
})

interface ParentOptionNode {
  id: string
  dictLabel: string
  children?: ParentOptionNode[]
}

function pruneTreeNodes(nodes: DictTreeNode[], excludeId: string): ParentOptionNode[] {
  const result: ParentOptionNode[] = []
  for (const n of nodes) {
    if (excludeId && n.id === excludeId) continue
    const children = n.children?.length ? pruneTreeNodes(n.children, excludeId) : []
    result.push({ id: n.id, dictLabel: `${n.dictLabel} (${n.dictValue})`, children })
  }
  return result
}

const parentTreeOptions = computed<ParentOptionNode[]>(() => {
  const tree = buildDictTree(allItems.value)
  const excludeId = isEdit.value ? form.id : ''
  return [
    {
      id: '0',
      dictLabel: '顶级节点（无上级）',
      children: pruneTreeNodes(tree, excludeId)
    }
  ]
})

function openCreate(activeType: DictTypeRecord, dataList: DictDataRecord[], parentId = '0') {
  isEdit.value = false
  isTree.value = Boolean(activeType.isTree)
  allItems.value = dataList
  Object.assign(form, {
    id: '',
    parentId: parentId || '0',
    dictType: activeType.dictType,
    dictLabel: '',
    dictValue: '',
    tagType: '',
    sortNo: (dataList.length + 1) * 10,
    isDefault: false,
    disabled: false,
    remark: ''
  })
  visible.value = true
}

function openEdit(activeType: DictTypeRecord, dataList: DictDataRecord[], row: DictDataRecord) {
  isEdit.value = true
  isTree.value = Boolean(activeType.isTree)
  allItems.value = dataList
  Object.assign(form, {
    id: row.id,
    parentId: row.parentId || '0',
    dictType: row.dictType,
    dictLabel: row.dictLabel,
    dictValue: row.dictValue,
    tagType: row.tagType || '',
    sortNo: row.sortNo,
    isDefault: row.isDefault,
    disabled: row.disabled,
    remark: row.remark
  })
  visible.value = true
}

async function submit() {
  if (!form.dictLabel.trim() || !form.dictValue.trim()) {
    ElMessage.warning('请填写显示标签和字典键值')
    return
  }
  saving.value = true
  try {
    if (isEdit.value) {
      await updateDictDataApi({ ...form })
    } else {
      await saveDictDataApi({ ...form })
    }
    dictStore.clearCache(form.dictType)
    ElMessage.success('保存成功')
    visible.value = false
    emit('saved')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  } finally {
    saving.value = false
  }
}

defineExpose({ openCreate, openEdit })
</script>

<template>
  <el-drawer v-model="visible" :title="isEdit ? '编辑字典项' : '新增字典项'" size="420px">
    <el-form label-position="top">
      <el-form-item label="所属字典类型">
        <el-input :model-value="form.dictType" disabled />
      </el-form-item>
      <el-form-item v-if="isTree" label="上级字典项">
        <el-tree-select
          v-model="form.parentId"
          :data="parentTreeOptions"
          :props="{ label: 'dictLabel', value: 'id', children: 'children' }"
          node-key="id"
          check-strictly
          default-expand-all
          filterable
          style="width: 100%"
        />
      </el-form-item>
      <el-form-item label="显示标签" required>
        <el-input v-model="form.dictLabel" placeholder="如：正常" />
      </el-form-item>
      <el-form-item label="字典键值" required>
        <el-input v-model="form.dictValue" placeholder="如：0" />
      </el-form-item>
      <el-form-item label="标签样式">
        <el-select v-model="form.tagType" style="width: 100%">
          <el-option v-for="t in TAG_OPTIONS" :key="t.value" :label="t.label" :value="t.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="排序号">
        <el-input-number v-model="form.sortNo" :min="0" style="width: 100%" />
      </el-form-item>
      <el-form-item label="是否默认">
        <el-switch v-model="form.isDefault" />
      </el-form-item>
      <el-form-item label="是否停用">
        <el-switch v-model="form.disabled" />
      </el-form-item>
      <el-form-item label="备注">
        <el-input v-model="form.remark" type="textarea" :rows="2" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </el-drawer>
</template>
