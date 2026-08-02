import { http } from '../http'

export interface MenuModuleRecord {
  id: string
  moduleCode: string
  moduleName: string
  sortNo: number
  disabled: boolean
  remark: string
  menuCount: number
  createTime: string
}

export interface MenuModuleSavePayload {
  id?: string
  moduleCode: string
  moduleName: string
  sortNo?: number
  disabled?: boolean
  remark?: string
}

export interface MenuNode {
  id: string
  moduleCode: string
  parentId: string
  menuType: 'M' | 'C' | 'F'
  menuName: string
  path: string
  component: string
  icon: string
  openMode: 'INTERNAL' | 'IFRAME' | 'BLANK' | string
  frameSrc: string
  frameLoading: boolean
  keepAlive: boolean
  hiddenTag: boolean
  fixedTag: boolean
  activePath: string
  showParent: boolean
  extraIcon: string
  redirect: string
  enterTransition: string
  leaveTransition: string
  permCode: string
  sortNo: number
  visible: boolean
  disabled: boolean
  children: MenuNode[]
}

export interface ModuleMenuGroup {
  moduleCode: string
  moduleName: string
  disabled: boolean
  menus: MenuNode[]
}

export interface ModuleUserAccess {
  moduleCode: string
  moduleName: string
  menus: MenuNode[]
  permissions: string[]
}

export interface MenuSavePayload {
  id?: string
  moduleCode?: string
  parentId: string
  menuType: 'M' | 'C' | 'F'
  menuName: string
  path?: string
  component?: string
  icon?: string
  openMode?: string
  frameSrc?: string
  frameLoading?: boolean
  keepAlive?: boolean
  hiddenTag?: boolean
  fixedTag?: boolean
  activePath?: string
  showParent?: boolean
  extraIcon?: string
  redirect?: string
  enterTransition?: string
  leaveTransition?: string
  permCode?: string
  sortNo?: number
  visible?: boolean
  disabled?: boolean
}

export const PAGE_TRANSITION_OPTIONS = [
  { value: '', label: '默认（无动效）' },
  { value: 'fade', label: '柔和淡入淡出 (fade)' },
  { value: 'fade-slide', label: '轻滑淡入淡出 (fade-slide)' },
  { value: 'fade-up', label: '微升淡入淡出 (fade-up)' },
  { value: 'slide-left', label: '左侧滑入滑出 (slide-left)' },
  { value: 'slide-right', label: '右侧滑入滑出 (slide-right)' },
  { value: 'zoom-fade', label: '微缩放淡入淡出 (zoom-fade)' }
] as const

export async function fetchMenuModules(): Promise<MenuModuleRecord[]> {
  const res = await http.get('/sys/menu/modules')
  return res.data.data
}

export async function saveMenuModuleApi(payload: MenuModuleSavePayload): Promise<MenuModuleRecord> {
  const res = await http.post('/sys/menu/module/save', payload)
  return res.data.data
}

export async function updateMenuModuleApi(payload: MenuModuleSavePayload): Promise<void> {
  await http.put('/sys/menu/module/update', payload)
}

export async function deleteMenuModuleApi(id: string): Promise<void> {
  await http.delete(`/sys/menu/module/${id}`)
}

export async function fetchMenuTree(moduleCode?: string): Promise<MenuNode[]> {
  const res = await http.get('/sys/menu/tree', {
    params: moduleCode ? { moduleCode } : undefined
  })
  return res.data.data
}

export async function fetchMenuTreeByModules(): Promise<ModuleMenuGroup[]> {
  const res = await http.get('/sys/menu/tree-by-modules')
  return res.data.data
}

export async function fetchUserMenuTree(moduleCode = 'admin'): Promise<MenuNode[]> {
  const res = await http.get('/sys/menu/user-tree', { params: { moduleCode } })
  return res.data.data
}

export async function fetchModuleUserAccess(moduleCode: string): Promise<ModuleUserAccess> {
  const res = await http.get('/sys/menu/user-access', { params: { moduleCode } })
  return res.data.data
}

export async function saveMenuApi(payload: MenuSavePayload): Promise<string> {
  const res = await http.post('/sys/menu/save', payload)
  return res.data.data
}

export async function updateMenuApi(payload: MenuSavePayload): Promise<void> {
  await http.put('/sys/menu/update', payload)
}

export async function deleteMenuApi(id: string): Promise<void> {
  await http.delete(`/sys/menu/${id}`)
}
