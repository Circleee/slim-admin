<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { Clock, Search, TopRight } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import { scoreSearchMatch, toPinyinInitials } from '@/utils/pinyin'

interface SearchMenuItem {
  id: string
  title: string
  path: string
  group: string
  icon: string
  openMode?: string
  initials: string
}

const RECENT_STORAGE_KEY = 'slim-admin-recent-menus'
const MAX_RECENT_COUNT = 6

const router = useRouter()
const userStore = useUserStore()

const visible = ref(false)
const keyword = ref('')
const activeIndex = ref(0)
const inputRef = ref<HTMLInputElement | null>(null)
const listRef = ref<HTMLElement | null>(null)
const recentPaths = ref<string[]>(loadRecentPaths())

function loadRecentPaths(): string[] {
  try {
    const raw = localStorage.getItem(RECENT_STORAGE_KEY)
    if (!raw) return []
    const parsed = JSON.parse(raw) as unknown
    return Array.isArray(parsed)
      ? parsed.filter((p): p is string => typeof p === 'string').slice(0, MAX_RECENT_COUNT)
      : []
  } catch {
    return []
  }
}

function saveRecentPath(path: string) {
  const next = [path, ...recentPaths.value.filter((p) => p !== path)].slice(0, MAX_RECENT_COUNT)
  recentPaths.value = next
  try {
    localStorage.setItem(RECENT_STORAGE_KEY, JSON.stringify(next))
  } catch {
    // ignore storage errors
  }
}

function clearRecent() {
  recentPaths.value = []
  try {
    localStorage.removeItem(RECENT_STORAGE_KEY)
  } catch {
    // ignore
  }
}

/** 全部可搜索的可见已授权菜单（自动补齐系统首页与个人资料，不暴露隐藏详情页） */
const searchableMenus = computed<SearchMenuItem[]>(() => {
  const list: SearchMenuItem[] = []
  const seen = new Set<string>()

  const pushItem = (item: Omit<SearchMenuItem, 'initials'>) => {
    if (!item.path || seen.has(item.path)) return
    seen.add(item.path)
    list.push({
      ...item,
      initials: toPinyinInitials(item.title)
    })
  }

  pushItem({
    id: '__home__',
    title: '系统首页',
    path: '/home',
    group: '首页',
    icon: 'House',
    openMode: 'INTERNAL'
  })

  for (const m of userStore.flatLeafMenus) {
    if (m.visible === false) continue
    pushItem({
      id: m.id,
      title: m.title,
      path: m.path,
      group: m.group,
      icon: m.icon || 'Document',
      openMode: m.openMode
    })
  }

  pushItem({
    id: '__profile__',
    title: '个人资料',
    path: '/profile',
    group: '个人中心',
    icon: 'User',
    openMode: 'INTERNAL'
  })

  return list
})

const recentMenus = computed<SearchMenuItem[]>(() => {
  const byPath = new Map(searchableMenus.value.map((m) => [m.path, m]))
  return recentPaths.value.map((p) => byPath.get(p)).filter((item): item is SearchMenuItem => Boolean(item))
})

const displayItems = computed<SearchMenuItem[]>(() => {
  const q = keyword.value.trim()
  if (!q) {
    return recentMenus.value.length > 0 ? recentMenus.value : searchableMenus.value.slice(0, 8)
  }

  const scored: Array<{ item: SearchMenuItem; score: number }> = []
  for (const item of searchableMenus.value) {
    const titleScore = scoreSearchMatch(item.title, q) * 10
    const groupScore = scoreSearchMatch(item.group, q) * 4
    const pathScore = item.path.toLowerCase().includes(q.toLowerCase()) ? 6 : 0
    const total = Math.max(titleScore, groupScore, pathScore)
    if (total > 0) {
      scored.push({ item, score: total })
    }
  }

  scored.sort((a, b) => b.score - a.score)
  return scored.map((s) => s.item)
})

const showingRecent = computed(() => !keyword.value.trim() && recentMenus.value.length > 0)

watch(displayItems, () => {
  activeIndex.value = 0
})

function focusInput() {
  void nextTick(() => {
    inputRef.value?.focus({ preventScroll: true })
    window.requestAnimationFrame(() => {
      if (visible.value) {
        inputRef.value?.focus({ preventScroll: true })
      }
    })
  })
}

watch(visible, (open) => {
  if (open) {
    keyword.value = ''
    activeIndex.value = 0
    focusInput()
  }
})

function scrollActiveIntoView() {
  void nextTick(() => {
    const container = listRef.value
    if (!container) return
    const target = container.querySelector<HTMLElement>('[data-active="true"]')
    target?.scrollIntoView({ block: 'nearest' })
  })
}

function selectItem(item: SearchMenuItem) {
  saveRecentPath(item.path)
  visible.value = false
  if (item.openMode === 'BLANK' || /^https?:\/\//i.test(item.path)) {
    if (/^https?:\/\//i.test(item.path)) {
      window.open(item.path, '_blank', 'noopener,noreferrer')
    }
    return
  }
  router.push(item.path)
}

function handleInputKeydown(e: KeyboardEvent) {
  if (e.isComposing) return
  const len = displayItems.value.length
  if (e.key === 'ArrowDown') {
    e.preventDefault()
    if (len > 0) {
      activeIndex.value = (activeIndex.value + 1) % len
      scrollActiveIntoView()
    }
  } else if (e.key === 'ArrowUp') {
    e.preventDefault()
    if (len > 0) {
      activeIndex.value = (activeIndex.value - 1 + len) % len
      scrollActiveIntoView()
    }
  } else if (e.key === 'Enter') {
    e.preventDefault()
    const current = displayItems.value[activeIndex.value]
    if (current) selectItem(current)
  }
}

function handleGlobalKeydown(e: KeyboardEvent) {
  if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
    e.preventDefault()
    e.stopPropagation()
    visible.value = !visible.value
  }
}

function open() {
  visible.value = true
  focusInput()
}

onMounted(() => {
  window.addEventListener('keydown', handleGlobalKeydown, true)
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', handleGlobalKeydown, true)
})

defineExpose({ open })
</script>

<template>
  <el-dialog
    v-model="visible"
    width="540px"
    top="12vh"
    :show-close="false"
    append-to-body
    class="menu-search-dialog"
    @open="focusInput"
    @opened="focusInput"
  >
    <div class="search-input-bar">
      <el-icon class="search-prefix-icon"><Search /></el-icon>
      <input
        ref="inputRef"
        v-model="keyword"
        type="search"
        autofocus
        class="search-native-input"
        autocomplete="off"
        autocorrect="off"
        autocapitalize="none"
        spellcheck="false"
        placeholder="搜索菜单名称、拼音首字母（如 yhgl）或路径..."
        aria-label="快捷搜索菜单"
        @keydown="handleInputKeydown"
      />
      <kbd class="esc-kbd" @click="visible = false">Esc</kbd>
    </div>

    <div class="search-section-head">
      <span class="section-label">
        <el-icon v-if="showingRecent"><Clock /></el-icon>
        <span>
          {{
            keyword.trim() ? `匹配结果（${displayItems.length}）` : showingRecent ? '最近访问' : '快捷直达'
          }}
        </span>
      </span>
      <button v-if="showingRecent" type="button" class="clear-recent-btn" @click="clearRecent">
        清空记录
      </button>
    </div>

    <div ref="listRef" class="search-list" role="listbox" aria-label="菜单搜索结果">
      <template v-if="displayItems.length > 0">
        <button
          v-for="(item, idx) in displayItems"
          :key="item.path"
          type="button"
          class="search-item"
          :class="{ active: idx === activeIndex }"
          :data-active="idx === activeIndex ? 'true' : undefined"
          role="option"
          :aria-selected="idx === activeIndex"
          @mouseenter="activeIndex = idx"
          @click="selectItem(item)"
        >
          <span class="item-icon-box">
            <el-icon><component :is="item.icon" /></el-icon>
          </span>
          <span class="item-main">
            <span class="item-title">
              <span>{{ item.title }}</span>
              <span v-if="item.initials" class="item-py">{{ item.initials }}</span>
            </span>
            <span class="item-meta">{{ item.group }} · {{ item.path }}</span>
          </span>
          <el-icon v-if="item.openMode === 'BLANK'" class="item-ext-icon"><TopRight /></el-icon>
          <span v-else-if="idx === activeIndex" class="item-enter-hint">↵</span>
        </button>
      </template>

      <div v-else class="search-empty">
        <el-empty :image-size="56" description="未找到匹配菜单，可尝试拼音首字母（如 yhgl / cdqx）" />
      </div>
    </div>

    <div class="search-footer">
      <span class="foot-tip">
        <kbd>↑</kbd>
        <kbd>↓</kbd>
        选择
      </span>
      <span class="foot-tip">
        <kbd>Enter</kbd>
        打开
      </span>
      <span class="foot-tip">
        <kbd>Esc</kbd>
        关闭
      </span>
    </div>
  </el-dialog>
</template>

<style lang="scss">
.menu-search-dialog {
  .el-dialog__header {
    display: none !important;
  }

  .el-dialog__body {
    padding: 0 !important;
  }
}
</style>

<style lang="scss" scoped>
.search-input-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 14px 16px;
  border-bottom: 1px solid var(--slim-border);
  background: var(--slim-bg-surface);
}

.search-prefix-icon {
  font-size: 17px;
  color: var(--slim-primary);
  flex-shrink: 0;
}

.search-native-input {
  flex: 1;
  min-width: 0;
  border: none;
  outline: none;
  background: transparent;
  font-family: var(--slim-font-sans);
  font-size: 14.5px;
  color: var(--slim-text-primary);

  &::placeholder {
    color: var(--slim-text-muted);
  }

  &::-webkit-search-cancel-button {
    cursor: pointer;
  }
}

.esc-kbd {
  flex-shrink: 0;
  padding: 2px 7px;
  border-radius: 5px;
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-subtle);
  color: var(--slim-text-muted);
  font-family: Consolas, monospace;
  font-size: 11px;
  cursor: pointer;
}

.search-section-head {
  @include flex-between(8px);
  padding: 10px 16px 6px;
}

.section-label {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
  font-weight: 600;
  color: var(--slim-text-muted);
}

.clear-recent-btn {
  padding: 0;
  border: none;
  background: transparent;
  font-size: 12px;
  color: var(--slim-text-muted);
  cursor: pointer;
  transition: color 0.14s ease;

  &:hover {
    color: var(--slim-primary);
  }
}

.search-list {
  max-height: 336px;
  overflow-y: auto;
  padding: 4px 10px 10px;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.search-item {
  width: 100%;
  padding: 9px 12px;
  border-radius: var(--slim-radius);
  border: 1px solid transparent;
  background: transparent;
  display: flex;
  align-items: center;
  gap: 11px;
  text-align: left;
  cursor: pointer;
  transition:
    background-color 0.12s ease,
    border-color 0.12s ease;

  &.active {
    background: var(--slim-primary-soft);
    border-color: color-mix(in oklab, var(--slim-primary) 26%, var(--slim-border));

    .item-icon-box {
      background: var(--slim-primary);
      color: #ffffff;
    }

    .item-title {
      color: var(--slim-primary);
    }
  }
}

.item-icon-box {
  @include flex-center;
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  border-radius: calc(var(--slim-radius) * 0.85);
  background: var(--slim-bg-subtle);
  color: var(--slim-text-secondary);
  font-size: 15px;
  transition:
    background-color 0.12s ease,
    color 0.12s ease;
}

.item-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.item-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  font-weight: 600;
  color: var(--slim-text-primary);
}

.item-py {
  font-family: Consolas, monospace;
  font-size: 11px;
  font-weight: 500;
  color: var(--slim-text-muted);
  opacity: 0.78;
}

.item-meta {
  @include ellipsis;
  font-size: 12px;
  color: var(--slim-text-muted);
}

.item-ext-icon,
.item-enter-hint {
  flex-shrink: 0;
  font-size: 13px;
  color: var(--slim-primary);
  font-weight: 600;
}

.search-empty {
  padding: 16px 0;
}

.search-footer {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 9px 16px;
  border-top: 1px solid var(--slim-border);
  background: var(--slim-bg-subtle);
  font-size: 12px;
  color: var(--slim-text-muted);
}

.foot-tip {
  display: inline-flex;
  align-items: center;
  gap: 4px;

  kbd {
    padding: 1px 5px;
    border-radius: 4px;
    border: 1px solid var(--slim-border);
    background: var(--slim-bg-surface);
    font-family: Consolas, monospace;
    font-size: 11px;
    color: var(--slim-text-secondary);
  }
}
</style>
