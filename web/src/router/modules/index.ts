import type { RouteRecordRaw } from 'vue-router'

interface RouteModule {
  default: RouteRecordRaw[]
}

/**
 * 自动聚合 router/modules/*.ts 下的所有业务模块路由（新增业务应用只需放入新文件即可自动装配）
 */
const modules = import.meta.glob<RouteModule>('./!(index).ts', { eager: true })

export const layoutChildRoutes: RouteRecordRaw[] = Object.values(modules)
  .flatMap((mod) => mod.default || [])
  .sort((a, b) => Number(a.meta?.order ?? 50) - Number(b.meta?.order ?? 50))
