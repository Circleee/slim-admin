<script setup lang="ts">
import { reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  deleteMenuModuleApi,
  saveMenuModuleApi,
  updateMenuModuleApi,
  type MenuModuleRecord
} from '@/api/system'

const props = defineProps<{
  visible: boolean
  modules: MenuModuleRecord[]
  activeModuleCode: string
}>()

const emit = defineEmits<{
  'update:visible': [val: boolean]
  changed: [nextModuleCode?: string]
  'copy-url': [moduleCode: string]
}>()

const moduleFormVisible = ref(false)
const isEditModule = ref(false)
const moduleSaving = ref(false)
const moduleForm = reactive({
  id: '',
  moduleCode: '',
  moduleName: '',
  sortNo: 10,
  disabled: false,
  remark: ''
})

function openCreateModule() {
  isEditModule.value = false
  Object.assign(moduleForm, {
    id: '',
    moduleCode: '',
    moduleName: '',
    sortNo: (props.modules.length + 1) * 10,
    disabled: false,
    remark: ''
  })
  moduleFormVisible.value = true
}

function openEditModule(row: MenuModuleRecord) {
  isEditModule.value = true
  Object.assign(moduleForm, {
    id: row.id,
    moduleCode: row.moduleCode,
    moduleName: row.moduleName,
    sortNo: row.sortNo,
    disabled: row.disabled,
    remark: row.remark || ''
  })
  moduleFormVisible.value = true
}

async function submitModuleForm() {
  if (!moduleForm.moduleCode.trim() || !moduleForm.moduleName.trim()) {
    ElMessage.warning('请填写模块编码与模块名称')
    return
  }
  moduleSaving.value = true
  try {
    let nextCode: string | undefined
    if (isEditModule.value) {
      await updateMenuModuleApi({ ...moduleForm })
      ElMessage.success('菜单模块已更新')
    } else {
      const created = await saveMenuModuleApi({ ...moduleForm })
      ElMessage.success('菜单模块已新增')
      nextCode = created.moduleCode
    }
    moduleFormVisible.value = false
    emit('changed', nextCode)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  } finally {
    moduleSaving.value = false
  }
}

async function handleDeleteModule(row: MenuModuleRecord) {
  if (row.menuCount > 0) {
    ElMessage.warning(`模块「${row.moduleName}」下仍有 ${row.menuCount} 项菜单，请先清空后再删除`)
    return
  }
  try {
    await ElMessageBox.confirm(`确认删除菜单模块「${row.moduleName}」吗？`, '删除确认', {
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await deleteMenuModuleApi(row.id)
    ElMessage.success('删除成功')
    emit('changed', props.activeModuleCode === row.moduleCode ? 'admin' : undefined)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '删除失败')
  }
}
</script>

<template>
  <el-drawer
    :model-value="visible"
    title="菜单模块管理"
    size="680px"
    @update:model-value="emit('update:visible', $event)"
  >
    <div class="mod-drawer-head">
      <span class="mod-drawer-tip">
        每个菜单模块维护一套独立菜单树，前台应用凭模块编码调用统一菜单权限接口即可完成对接。
      </span>
      <el-button v-perm="'sys:menu:add'" type="primary" @click="openCreateModule">+ 新增模块</el-button>
    </div>

    <el-table :data="modules" stripe style="width: 100%">
      <el-table-column prop="moduleName" label="模块名称" min-width="130">
        <template #default="{ row }">
          <strong>{{ row.moduleName }}</strong>
        </template>
      </el-table-column>
      <el-table-column prop="moduleCode" label="模块编码" width="130">
        <template #default="{ row }">
          <span class="fa-mono">{{ row.moduleCode }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="menuCount" label="菜单数" width="85" align="center">
        <template #default="{ row }">
          <span class="fa-mono">{{ row.menuCount }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="85" align="center">
        <template #default="{ row }">
          <el-tag :type="row.disabled ? 'danger' : 'success'" effect="light">
            {{ row.disabled ? '停用' : '正常' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="sortNo" label="排序" width="70" align="center" />
      <el-table-column label="操作" width="170" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="emit('copy-url', row.moduleCode)">接入地址</el-button>
          <el-button v-perm="'sys:menu:edit'" link type="primary" @click="openEditModule(row)">
            编辑
          </el-button>
          <el-button
            v-if="row.moduleCode !== 'admin'"
            v-perm="'sys:menu:delete'"
            link
            type="danger"
            @click="handleDeleteModule(row)"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>
  </el-drawer>

  <el-dialog
    v-model="moduleFormVisible"
    :title="isEditModule ? '编辑菜单模块' : '新增菜单模块'"
    width="460px"
  >
    <el-form label-position="top">
      <el-form-item label="模块名称" required>
        <el-input v-model="moduleForm.moduleName" placeholder="如：客户门户 / 移动端工作台" />
      </el-form-item>
      <el-form-item label="模块编码（字母、数字、下划线或短横线）" required>
        <el-input
          v-model="moduleForm.moduleCode"
          :disabled="isEditModule"
          placeholder="如：portal / mobile / screen"
        />
      </el-form-item>
      <el-form-item label="排序号">
        <el-input-number v-model="moduleForm.sortNo" :min="0" style="width: 100%" />
      </el-form-item>
      <el-form-item label="是否停用">
        <el-switch v-model="moduleForm.disabled" :disabled="moduleForm.moduleCode === 'admin'" />
      </el-form-item>
      <el-form-item label="备注说明">
        <el-input
          v-model="moduleForm.remark"
          type="textarea"
          :rows="3"
          placeholder="简要说明该模块对应的前台系统"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="moduleFormVisible = false">取消</el-button>
      <el-button type="primary" :loading="moduleSaving" @click="submitModuleForm">保存</el-button>
    </template>
  </el-dialog>
</template>

<style lang="scss" scoped>
.mod-drawer-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}
.mod-drawer-tip {
  font-size: 13px;
  color: var(--fa-text-muted);
  line-height: 1.5;
}
</style>
