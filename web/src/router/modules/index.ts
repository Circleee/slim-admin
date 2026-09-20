import baseRoutes from './base'
import orgRoutes from './org'
import permRoutes from './perm'
import sysRoutes from './sys'
import cmptRoutes from './cmpt'
import flowRoutes from './flow'

export const businessRoutes = [...baseRoutes, ...orgRoutes, ...permRoutes, ...sysRoutes, ...cmptRoutes, ...flowRoutes]
