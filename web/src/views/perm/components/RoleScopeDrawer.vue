<script setup lang="ts">
import { nextTick, ref } from 'vue'
import { ElMessage, type ElTree } from 'element-plus'
import {
  assignRoleDataScopeApi,
  fetchOrgTree,
  fetchRoleDataScope,
  type OrgTreeNode,
  type RoleRecord
} from '@/api/system'
import SlimDictSelect from '@/components/common/SlimDictSelect.vue'

const emit = defineEmits<{
  saved: []
}>()

const visible = ref(false)
const saving = ref(false)
const role = ref<RoleRecord | null>(null)
const scopeValue = ref('1')
const orgTree = ref<OrgTreeNode[]>([])
const orgTreeRef = ref<InstanceType<typeof ElTree> | null>(null)

async function open(row: RoleRecord) {
  role.value = row
  visible.value = true
  try {
    const [tree, cfg] = await Promise.all([fetchOrgTree(), fetchRoleDataScope(row.id)])
    orgTree.value = tree
    scopeValue.value = cfg.dataScope || '1'
    await nextTick()
    if (scopeValue.value === '2') {
      orgTreeRef.value?.setCheckedKeys(cfg.orgIds || [], false)
    }
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载数据权限失败')
  }
}

async function submit() {
  if (!role.value) return
  const orgIds = scopeValue.value === '2' ? (orgTreeRef.value?.getCheckedKeys(false) as string[]) || [] : []
  saving.value = true
  try {
    await assignRoleDataScopeApi(role.value.id, { dataScope: scopeValue.value, orgIds })
    ElMessage.success('保存成功')
    visible.value = false
    emit('saved')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  } finally {
    saving.value = false
  }
}

defineExpose({ open })
</script>

<template>
  <el-drawer v-model="visible" :title="`数据权限 · ${role?.roleName || ''}`" size="440px">
    <el-form label-position="top">
      <el-form-item label="数据范围">
        <SlimDictSelect v-model="scopeValue" dict-type="sys_data_scope" :clearable="false" />
      </el-form-item>
      <el-form-item v-if="scopeValue === '2'" label="自定义可访问机构">
        <div class="org-tree-box">
          <el-tree
            ref="orgTreeRef"
            :data="orgTree"
            node-key="id"
            show-checkbox
            check-strictly
            default-expand-all
            :props="{ label: 'orgName', children: 'children' }"
          />
        </div>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </el-drawer>
</template>

<style lang="scss" scoped>
.org-tree-box {
  width: 100%;
  padding: 8px;
  border: 1px solid var(--slim-border);
  border-radius: var(--slim-radius);
  max-height: 360px;
  overflow-y: auto;
}
</style>
