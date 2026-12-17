<script setup lang="ts">
import { computed, defineComponent, h, onMounted, ref, watch, type Component } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ElMessage, ElMessageBox, type MenuInstance } from 'element-plus'
import type { MenuNode } from '@/api/system'
import { useTabsStore } from '@/stores/tabs'
import { useThemeStore } from '@/stores/theme'
import { useUserStore } from '@/stores/user'
import ThemeDrawer from './components/ThemeDrawer.vue'
import TabsBar from './components/TabsBar.vue'
import MenuTreeItems from './components/MenuTreeItems.vue'
import MenuSearchModal from './components/MenuSearchModal.vue'
import NotificationBell from './components/NotificationBell.vue'
import IframeHost from './components/IframeHost.vue'
import SlimBrandLogo from '@/components/common/SlimBrandLogo.vue'

const route = useRoute()
const router = useRouter()
const { t } = useI18n()
const themeStore = useThemeStore()
const tabsStore = useTabsStore()
const userStore = useUserStore()

const sideMenuRef = ref<MenuInstance | null>(null)
const topMenuRef = ref<MenuInstance | null>(null)
const searchModalRef = ref<InstanceType<typeof MenuSearchModal> | null>(null)
const isMac = typeof navigator !== 'undefined' && /Mac|iPhone|iPad/i.test(navigator.platform)
const activeTopId = ref<string>('')
const leavingTransition = ref<string>('')
const layout = computed(() => themeStore.config.menuLayout)

const displayName = computed(() => userStore.userInfo?.realName || '管理员')
const displayAccount = computed(() => userStore.userInfo?.username || 'admin')
const avatarUrl = computed(() => userStore.userInfo?.avatar || '')
const avatarLetter = computed(() => displayName.value.slice(0, 1))

/** 当前路由对应的菜单元数据（含隐藏页、iframe、缓存、标签页、动效配置） */
const currentMenu = computed<MenuNode | null>(() => userStore.findMenuByRoute(route.fullPath, route.path))

const isCurrentIframe = computed(
  () => currentMenu.value?.openMode === 'IFRAME' && Boolean(currentMenu.value.frameSrc)
)

/** 当前页面包屑：优先取菜单元数据分组与标题，兼容动态列表与 iframe 页 */
const crumbGroup = computed(
  () => userStore.findMenuGroup(route.fullPath, route.path) || (route.meta.group as string) || '系统'
)
const crumbTitle = computed(() => resolveTabTitle())

// 左侧菜单树（mix 模式展示当前顶部选中模块下的子菜单）
const sideTree = computed<MenuNode[]>(() => {
  if (layout.value === 'mix') {
    const active = userStore.userMenus.find((m) => m.id === activeTopId.value)
    if (!active) return userStore.userMenus
    return active.menuType === 'M' && active.children.length > 0 ? active.children : [active]
  }
  return userStore.userMenus
})

/** 当前高亮菜单路径（优先使用隐藏页配置的 activePath，其次精确 fullPath，再退回 basePath） */
const activeMenuPath = computed(() => {
  const activeOverride = currentMenu.value?.activePath?.trim()
  if (activeOverride) return activeOverride
  const routeActive = typeof route.meta.activePath === 'string' ? route.meta.activePath.trim() : ''
  if (routeActive) return routeActive
  if (userStore.flatLeafMenus.some((m) => m.path === route.fullPath)) {
    return route.fullPath
  }
  return route.path
})

function resolveTabTitle(): string {
  const queryTitle = typeof route.query.title === 'string' ? route.query.title.trim() : ''
  if (queryTitle) return queryTitle
  if (currentMenu.value?.menuName) return currentMenu.value.menuName
  const matchedFull = userStore.flatLeafMenus.find((m) => m.path === route.fullPath)
  if (matchedFull?.title) return matchedFull.title
  const matchedLeaf = userStore.flatLeafMenus.find((m) => m.path === route.path)
  if (matchedLeaf?.title) return matchedLeaf.title
  return (route.meta.title as string) || '页面'
}

// 单页切换进出场动效类（仅在菜单配置了进/出场动效时启用）
const enterActiveClass = computed(() => {
  const enter = currentMenu.value?.enterTransition?.trim()
  if (enter) return `slim-enter-${enter}`
  if (leavingTransition.value) return 'slim-enter-fade'
  return ''
})

const leaveActiveClass = computed(() => {
  if (leavingTransition.value) return `slim-leave-${leavingTransition.value}`
  if (currentMenu.value?.enterTransition?.trim()) return 'slim-leave-fade'
  return ''
})

// 单菜单级 keep-alive 包装器缓存：按 (fullPath, rev) 独立缓存并在关闭/刷新/离页时及时淘汰
const viewWrapperCache = new Map<string, Component>()

function toCacheName(fullPath: string, rev: number): string {
  return `SlimView_${fullPath.replace(/[^a-zA-Z0-9]/g, '_')}__${rev}`
}

function resolveWrapperCacheKey(fullPath: string, rev: number, keepAlive: boolean): string {
  return keepAlive
    ? toCacheName(fullPath, rev)
    : `SlimNoCache_${fullPath.replace(/[^a-zA-Z0-9]/g, '_')}__${rev}`
}

const cachedIncludeNames = computed<string[]>(() =>
  tabsStore.tabs.filter((t) => t.keepAlive !== false && !t.isIframe).map((t) => toCacheName(t.path, t.rev))
)

function pruneWrapperCache() {
  const allowSet = new Set(cachedIncludeNames.value)
  const activeKey = resolveWrapperCacheKey(
    route.fullPath,
    tabsStore.getTabRev(route.fullPath),
    currentMenu.value?.keepAlive !== false && !isCurrentIframe.value
  )
  allowSet.add(activeKey)
  for (const key of viewWrapperCache.keys()) {
    if (!allowSet.has(key)) {
      viewWrapperCache.delete(key)
    }
  }
}

watch([cachedIncludeNames, () => route.fullPath], pruneWrapperCache)

function resolveRouteView(comp: Component | undefined): Component | undefined {
  if (!comp) return undefined
  const fullPath = route.fullPath
  const rev = tabsStore.getTabRev(fullPath)
  const keepAlive = currentMenu.value?.keepAlive !== false && !isCurrentIframe.value
  const cacheName = resolveWrapperCacheKey(fullPath, rev, keepAlive)
  let wrapped = viewWrapperCache.get(cacheName)
  if (!wrapped) {
    wrapped = defineComponent({
      name: cacheName,
      setup() {
        return () => h('div', { class: 'slim-route-stage' }, [h(comp)])
      }
    })
    viewWrapperCache.set(cacheName, wrapped)
  }
  return wrapped
}

function syncCurrentTab() {
  const meta = currentMenu.value
  tabsStore.addTab(route.fullPath, resolveTabTitle(), {
    fixedTag: meta?.fixedTag,
    hiddenTag: meta?.hiddenTag,
    keepAlive: meta ? meta.keepAlive !== false : true,
    isIframe: meta?.openMode === 'IFRAME' && Boolean(meta.frameSrc),
    frameSrc: meta?.openMode === 'IFRAME' ? meta.frameSrc : '',
    frameLoading: meta?.frameLoading !== false
  })
}

watch(
  () => route.fullPath,
  (_next, prev) => {
    if (prev) {
      const prevMenu = userStore.findMenuByRoute(prev, prev.split('?')[0])
      leavingTransition.value = prevMenu?.leaveTransition?.trim() || ''
    }
    syncCurrentTab()
    syncActiveTop()
  },
  { immediate: true }
)

watch(
  () => userStore.authorizedMenus,
  () => {
    syncCurrentTab()
    syncActiveTop()
  }
)

function containsMenuPath(node: MenuNode, targetPath: string): boolean {
  if (node.path === targetPath) return true
  return (node.children || []).some((c) => containsMenuPath(c, targetPath))
}

function findFirstNavPath(node: MenuNode): string {
  if (node.redirect && !/^https?:\/\//i.test(node.redirect)) return node.redirect
  if (node.menuType === 'C' && node.path && node.openMode !== 'BLANK') return node.path
  for (const child of node.children || []) {
    const p = findFirstNavPath(child)
    if (p) return p
  }
  return ''
}

function syncActiveTop() {
  const target = activeMenuPath.value
  const targetBase = target.split('?')[0]
  for (const top of userStore.userMenus) {
    if (containsMenuPath(top, target) || (targetBase !== target && containsMenuPath(top, targetBase))) {
      activeTopId.value = top.id
      return
    }
  }
  if (!activeTopId.value && userStore.userMenus.length > 0) {
    activeTopId.value = userStore.userMenus[0].id
  }
}

onMounted(async () => {
  try {
    await userStore.ensureAccessLoaded()
  } catch {
    // 401 拦截器自动跳转登录
  }
})

/** 统一菜单点击调度：支持外链新窗口打开（不破坏高亮）、目录 redirect 与站内/iframe 跳转 */
function handleMenuSelect(index: string) {
  const node = userStore.findMenuByKey(index)
  if (node?.openMode === 'BLANK' || /^https?:\/\//i.test(index)) {
    const targetUrl = (node?.path || index).trim()
    if (/^https?:\/\//i.test(targetUrl)) {
      window.open(targetUrl, '_blank', 'noopener,noreferrer')
    }
    sideMenuRef.value?.updateActiveIndex(activeMenuPath.value)
    topMenuRef.value?.updateActiveIndex(activeMenuPath.value)
    return
  }
  if (node?.redirect && node.redirect !== index) {
    router.push(node.redirect)
    return
  }
  router.push(index)
}

function handleTopMixClick(node: MenuNode) {
  if (node.menuType === 'C' && node.openMode === 'BLANK' && /^https?:\/\//i.test(node.path)) {
    window.open(node.path, '_blank', 'noopener,noreferrer')
    return
  }
  activeTopId.value = node.id
  const target = findFirstNavPath(node)
  if (target) {
    router.push(target)
  }
}

function handleUserMenuCommand(cmd: string) {
  if (cmd === 'profile') {
    router.push('/profile')
  } else if (cmd === 'theme') {
    themeStore.drawerVisible = true
  } else if (cmd === 'logout') {
    handleLogout()
  }
}

async function handleLogout() {
  try {
    await ElMessageBox.confirm('确认退出当前登录会话吗？', '退出系统', {
      confirmButtonText: '退出',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  await userStore.logout()
  ElMessage.success('已安全退出系统')
  router.replace('/login')
}
</script>

<template>
  <div class="shell" :class="`layout-${layout}`">
    <!-- 左侧二级可折叠导航栏（side / mix 模式） -->
    <aside
      v-if="layout !== 'top'"
      class="sidebar slim-glass-chrome"
      :class="{ collapsed: themeStore.config.sidebarCollapsed }"
    >
      <div class="sidebar-brand" @click="router.push('/home')">
        <SlimBrandLogo :size="36" variant="solid" />
        <div v-if="!themeStore.config.sidebarCollapsed" class="brand-meta">
          <div class="brand-name">SlimAdmin</div>
          <div class="brand-sub">{{ t('layout.subtitle') }}</div>
        </div>
      </div>

      <div class="nav-scroll">
        <el-menu
          ref="sideMenuRef"
          class="slim-side-menu"
          :default-active="activeMenuPath"
          :collapse="themeStore.config.sidebarCollapsed"
          :collapse-transition="false"
          @select="handleMenuSelect"
        >
          <MenuTreeItems :nodes="sideTree" index-mode="path" />
        </el-menu>
      </div>
    </aside>

    <!-- 右侧主工作区列 -->
    <div class="main-col">
      <header class="topbar slim-glass-chrome">
        <div class="topbar-left">
          <div v-if="layout === 'top'" class="top-brand" @click="router.push('/home')">
            <SlimBrandLogo :size="34" variant="solid" />
            <strong class="brand-name">SlimAdmin</strong>
          </div>

          <button
            v-if="layout !== 'top'"
            type="button"
            class="collapse-btn"
            :title="themeStore.config.sidebarCollapsed ? '展开菜单' : '收起菜单'"
            :aria-label="themeStore.config.sidebarCollapsed ? '展开菜单' : '收起菜单'"
            @click="themeStore.toggleSidebar()"
          >
            <el-icon :size="18">
              <component :is="themeStore.config.sidebarCollapsed ? 'Expand' : 'Fold'" />
            </el-icon>
          </button>

          <!-- 顶部水平多级菜单（top 模式，支持超宽自动省略） -->
          <el-menu
            v-if="layout === 'top'"
            ref="topMenuRef"
            class="slim-top-menu"
            mode="horizontal"
            :default-active="activeMenuPath"
            @select="handleMenuSelect"
          >
            <MenuTreeItems :nodes="userStore.userMenus" index-mode="path" />
          </el-menu>

          <!-- 混合模式顶部一级模块（mix 模式） -->
          <nav v-else-if="layout === 'mix'" class="mix-nav">
            <button
              v-for="top in userStore.userMenus"
              :key="top.id"
              class="mix-btn"
              :class="{ active: activeTopId === top.id }"
              @click="handleTopMixClick(top)"
            >
              <el-icon><component :is="top.icon || 'Menu'" /></el-icon>
              <span>{{ top.menuName }}</span>
            </button>
          </nav>

          <!-- 面包屑 -->
          <div v-else-if="themeStore.config.showBreadcrumb" class="crumb">
            <span class="crumb-group">{{ crumbGroup }}</span>
            <span class="crumb-sep">/</span>
            <strong class="crumb-current">{{ crumbTitle }}</strong>
          </div>
        </div>

        <div class="topbar-right">
          <button
            type="button"
            class="top-search-btn"
            :title="`快捷搜索菜单 (${isMac ? '⌘K' : 'Ctrl+K'})`"
            @click="searchModalRef?.open()"
          >
            <el-icon class="top-search-icon"><Search /></el-icon>
            <span class="top-search-text">搜索菜单</span>
            <kbd class="top-search-kbd">{{ isMac ? '⌘K' : 'Ctrl K' }}</kbd>
          </button>

          <NotificationBell />

          <el-dropdown trigger="hover" @command="handleUserMenuCommand">
            <div class="top-user-trigger" @click="router.push('/profile')">
              <img v-if="avatarUrl" :src="avatarUrl" class="top-avatar-img" alt="avatar" />
              <div v-else class="top-avatar">{{ avatarLetter }}</div>
              <div class="top-user-text">
                <span class="top-username">{{ displayName }}</span>
                <span class="top-account">{{ displayAccount }}</span>
              </div>
              <el-icon class="top-caret"><ArrowDown /></el-icon>
            </div>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile">
                  <el-icon><User /></el-icon>
                  <span>{{ t('layout.profileEdit') }}</span>
                </el-dropdown-item>
                <el-dropdown-item command="theme" divided>
                  <el-icon><Brush /></el-icon>
                  <span>{{ t('layout.themeLayout') }}</span>
                </el-dropdown-item>
                <el-dropdown-item command="logout" divided>
                  <el-icon><SwitchButton /></el-icon>
                  <span>{{ t('layout.logout') }}</span>
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </header>

      <TabsBar v-if="themeStore.config.showTabs" />

      <main class="workspace" :class="{ 'is-iframe': isCurrentIframe }">
        <!-- 常驻多 iframe 保活层：切换 Tab 不卸载 DOM，关闭 Tab 即刻销毁 -->
        <IframeHost v-show="isCurrentIframe" :active-path="route.fullPath" :active-menu="currentMenu" />

        <!-- 常规 Vue 路由视图（支持单菜单级 keepAlive 与单页进出场动画） -->
        <div v-show="!isCurrentIframe" class="workspace-view-host">
          <router-view v-slot="{ Component }">
            <transition
              :enter-active-class="enterActiveClass"
              :leave-active-class="leaveActiveClass"
              mode="out-in"
            >
              <keep-alive :max="12" :include="cachedIncludeNames">
                <component
                  :is="resolveRouteView(Component)"
                  :key="`${route.fullPath}::${tabsStore.getTabRev(route.fullPath)}`"
                />
              </keep-alive>
            </transition>
          </router-view>
        </div>
      </main>
    </div>

    <ThemeDrawer />
    <MenuSearchModal ref="searchModalRef" />
  </div>
</template>

<style lang="scss" scoped>
.shell {
  height: 100vh;
  height: 100dvh;
  width: 100vw;
  display: flex;
  overflow: hidden;
}

.sidebar {
  width: 242px;
  background: var(--slim-bg-sidebar);
  border-right: 1px solid var(--slim-border);
  box-shadow: 1px 0 0 rgba(15, 23, 42, 0.02);
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
  transition:
    width 0.2s ease,
    background-color 0.2s ease;

  &.collapsed {
    width: 68px;

    .sidebar-brand {
      padding: 0;
      justify-content: center;
    }
  }
}

.sidebar-brand {
  height: 56px;
  padding: 0 16px;
  border-bottom: 1px solid var(--slim-border);
  display: flex;
  align-items: center;
  gap: 11px;
  cursor: pointer;
  user-select: none;
}

.top-avatar-img {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  object-fit: cover;
  flex-shrink: 0;
}

.brand-meta {
  min-width: 0;
}

.brand-name {
  font-size: 16px;
  font-weight: 700;
  color: var(--slim-text-primary);
  letter-spacing: 0.02em;
  line-height: 1.18;
}

.brand-sub {
  font-size: 11.5px;
  color: var(--slim-text-muted);
  letter-spacing: 0.04em;
  margin-top: 2px;
}

.nav-scroll {
  flex: 1;
  overflow-y: auto;
  padding: 12px 0;
}

.main-col {
  flex: 1;
  min-width: 0;
  min-height: 0;
  height: 100%;
  display: flex;
  flex-direction: column;
}

.topbar {
  @include flex-between(16px);
  height: 56px;
  padding: 0 22px;
  background: var(--slim-bg-surface);
  border-bottom: 1px solid var(--slim-border);
  flex-shrink: 0;

  &-left {
    display: flex;
    align-items: center;
    gap: 14px;
    min-width: 0;
    flex: 1;
  }

  &-right {
    display: flex;
    align-items: center;
    gap: 10px;
  }
}

.top-search-btn {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  height: 32px;
  padding: 0 10px 0 11px;
  border-radius: var(--slim-radius);
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-subtle);
  color: var(--slim-text-muted);
  font-size: 13px;
  cursor: pointer;
  transition:
    border-color 0.15s ease,
    background-color 0.15s ease,
    color 0.15s ease;

  &:hover {
    border-color: color-mix(in oklab, var(--slim-primary) 45%, var(--slim-border));
    background: var(--slim-bg-surface);
    color: var(--slim-text-primary);
  }

  &:focus-visible {
    outline: 2px solid var(--slim-primary);
    outline-offset: 1px;
  }

  @include respond-below(md) {
    .top-search-text,
    .top-search-kbd {
      display: none;
    }

    padding: 0 8px;
  }
}

.top-search-icon {
  font-size: 14px;
  color: var(--slim-text-secondary);
}

.top-search-kbd {
  padding: 1px 5px;
  border-radius: 4px;
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-surface);
  font-family: Consolas, monospace;
  font-size: 11px;
  line-height: 1.3;
  color: var(--slim-text-muted);
}

.slim-top-menu {
  flex: 1;
  min-width: 0;
}

.top-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
  margin-right: 12px;
}

.collapse-btn {
  @include flex-center;
  width: 34px;
  height: 34px;
  border-radius: var(--slim-radius);
  border: 1px solid transparent;
  background: transparent;
  color: var(--slim-text-secondary);
  cursor: pointer;
  transition:
    background-color 0.15s ease,
    color 0.15s ease;

  &:hover {
    background: var(--slim-bg-subtle);
    color: var(--slim-primary);
  }
}

.mix-nav {
  display: flex;
  align-items: center;
  gap: 6px;
  overflow-x: auto;
  scrollbar-width: none;

  &::-webkit-scrollbar {
    display: none;
  }
}

.mix-btn {
  flex-shrink: 0;
  white-space: nowrap;
  height: 36px;
  padding: 0 14px;
  border-radius: var(--slim-radius);
  border: none;
  background: transparent;
  color: var(--slim-text-secondary);
  font-size: 14px;
  font-weight: 500;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  cursor: pointer;
  transition:
    background-color 0.15s ease,
    color 0.15s ease;

  &:hover {
    background: var(--slim-bg-subtle);
    color: var(--slim-text-primary);
  }

  &.active {
    background: var(--slim-primary-soft);
    color: var(--slim-primary);
    font-weight: 600;
  }
}

.crumb {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;

  &-group {
    color: var(--slim-text-muted);
  }

  &-sep {
    color: var(--slim-border-strong);
  }

  &-current {
    color: var(--slim-text-primary);
    font-weight: 600;
  }
}

.top-user-trigger {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 4px 12px 4px 5px;
  border-radius: 99px;
  border: 1px solid transparent;
  background: transparent;
  cursor: pointer;
  transition:
    border-color 0.16s ease,
    background-color 0.16s ease;

  &:hover {
    border-color: var(--slim-border);
    background: var(--slim-bg-subtle);
  }
}

.top-avatar {
  @include flex-center;
  width: 30px;
  height: 30px;
  border-radius: 50%;
  background: linear-gradient(
    135deg,
    var(--slim-primary),
    color-mix(in oklab, var(--slim-primary) 78%, #0f172a)
  );
  color: #fff;
  font-size: 13px;
  font-weight: 700;
  box-shadow: 0 2px 6px color-mix(in oklab, var(--slim-primary) 26%, transparent);
}

.top-user-text {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}

.top-username {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--slim-text-primary);
}

.top-account {
  font-size: 11.5px;
  color: var(--slim-text-muted);
}

.top-caret {
  font-size: 13px;
  color: var(--slim-text-muted);
}

.workspace {
  flex: 1;
  min-height: 0;
  width: 100%;
  overflow-y: auto;
  padding: var(--slim-pad, 20px);

  &.is-iframe {
    padding: 0;
    overflow: hidden;
  }
}

.workspace-view-host {
  width: 100%;
  height: 100%;

  :deep(.slim-route-stage) {
    width: 100%;
    height: 100%;
  }
}
</style>
