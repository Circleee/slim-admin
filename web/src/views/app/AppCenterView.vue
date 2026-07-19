<script setup lang="ts">
import { useRouter } from 'vue-router'
import { useAppWorkspaceStore } from '@/stores/appWorkspace'

const router = useRouter()
const workspaceStore = useAppWorkspaceStore()

function openApp(code: string, path: string) {
  workspaceStore.switchApp(code)
  router.push(path)
}
</script>

<template>
  <div class="app-center-draft">
    <el-card shadow="never">
      <template #header>应用工作台切换</template>
      <el-space wrap>
        <el-button
          v-for="item in workspaceStore.apps"
          :key="item.appCode"
          type="primary"
          plain
          @click="openApp(item.appCode, item.basePath)"
        >
          {{ item.appName }}
        </el-button>
      </el-space>
    </el-card>
  </div>
</template>
