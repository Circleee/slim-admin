import baseRoutes from './base'
import orgRoutes from './org'
import permRoutes from './perm'
import sysRoutes from './sys'

export const businessRoutes = [...baseRoutes, ...orgRoutes, ...permRoutes, ...sysRoutes]
