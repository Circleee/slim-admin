import type { App } from 'vue'
import { Setting, User, Lock, Menu, House, OfficeBuilding, Document } from '@element-plus/icons-vue'

const ICONS = { Setting, User, Lock, Menu, House, OfficeBuilding, Document }

export function registerIcons(app: App) {
  for (const [name, comp] of Object.entries(ICONS)) {
    app.component(name, comp)
  }
}
