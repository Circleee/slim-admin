<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import SlimLsTab from '@/components/engines/SlimLsTab/SlimLsTab.vue'

const route = useRoute()
const listCode = computed(() => String(route.query.key || route.query.code || route.params.code || '').trim())
const isStandalone = computed(() => Boolean(route.meta?.standalone))
const lsTabRef = ref<InstanceType<typeof SlimLsTab> | null>(null)

function handleAction(payload: { code: string; row?: Record<string, unknown> }) {
  if (payload.row) {
    lsTabRef.value?.openDetail(payload.row)
  }
}
</script>

<template>
  <div class="lstab-page" :class="{ 'is-standalone': isStandalone }">
    <SlimLsTab v-if="listCode" ref="lsTabRef" :code="listCode" @action="handleAction" />
    <div v-else class="slim-card empty-box">
      <el-empty description="未指定列表编码，请通过 /table?key=列表编码 访问" />
    </div>
  </div>
</template>

<style lang="scss" scoped>
.lstab-page {
  width: 100%;
  height: 100%;
  min-height: 0;
}
.lstab-page.is-standalone {
  width: 100vw;
  height: 100vh;
  padding: 16px;
  background: var(--slim-bg-canvas);
  overflow: hidden;
}
.empty-box {
  padding: 40px 20px;
}
</style>
