<script setup lang="ts">
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchSupWhitelist, removeSupWhitelistApi, type SupWhitelistRecord } from '@/api/supervise'

const props = defineProps<{
  modelValue: boolean
}>()

const emit = defineEmits<{
  'update:modelValue': [visible: boolean]
}>()

const loading = ref(false)
const list = ref<SupWhitelistRecord[]>([])

async function loadWhitelist() {
  loading.value = true
  try {
    list.value = await fetchSupWhitelist()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载白名单失败')
  } finally {
    loading.value = false
  }
}

async function handleRemove(row: SupWhitelistRecord) {
  await removeSupWhitelistApi(row.id)
  ElMessage.success('已移除白名单')
  list.value = list.value.filter((w) => w.id !== row.id)
}

watch(
  () => props.modelValue,
  (open) => {
    if (open) void loadWhitelist()
  }
)
</script>

<template>
  <el-drawer
    :model-value="modelValue"
    title="规则豁免白名单"
    size="min(680px, 90vw)"
    destroy-on-close
    @update:model-value="(v: boolean) => emit('update:modelValue', v)"
  >
    <el-table v-loading="loading" :data="list" height="100%" style="width: 100%" stripe>
      <el-table-column prop="ruleName" label="规则名称" min-width="160" show-overflow-tooltip />
      <el-table-column prop="pkValue" label="豁免主键" width="120">
        <template #default="{ row }">
          <span class="slim-mono">{{ row.pkValue }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="reason" label="豁免原因" min-width="160" show-overflow-tooltip />
      <el-table-column prop="expireTime" label="有效期" width="150" />
      <el-table-column label="操作" width="80" fixed="right">
        <template #default="{ row }">
          <el-button v-perm="'sup:alert:handle'" link type="danger" @click="handleRemove(row)">
            移除
          </el-button>
        </template>
      </el-table-column>
    </el-table>
  </el-drawer>
</template>
