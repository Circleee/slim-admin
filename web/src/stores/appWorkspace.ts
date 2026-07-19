import { defineStore } from 'pinia'
import { ref } from 'vue'

export interface WorkspaceAppItem {
  appCode: string
  appName: string
  basePath: string
}

export const useAppWorkspaceStore = defineStore('app-workspace-draft', () => {
  const activeAppCode = ref('system')
  const apps = ref<WorkspaceAppItem[]>([
    { appCode: 'system', appName: '系统管理中心', basePath: '/home' },
    { appCode: 'demo', appName: '示例应用', basePath: '/demo' }
  ])

  function switchApp(code: string) {
    activeAppCode.value = code
  }

  return { activeAppCode, apps, switchApp }
})
