<script setup lang="ts">
import { computed, onBeforeUnmount, reactive, watch } from 'vue'
import type { MenuNode } from '@/api/system'
import SlimLoading from '@/components/common/SlimLoading.vue'
import { useTabsStore } from '@/stores/tabs'

interface FrameItem {
  key: string
  path: string
  title: string
  frameSrc: string
  frameLoading: boolean
}

const props = defineProps<{
  activePath: string
  activeMenu: MenuNode | null
}>()

const tabsStore = useTabsStore()
const loadedMap = reactive<Record<string, boolean>>({})
const timerMap = new Map<string, number>()

function isSafeFrameUrl(url?: string): boolean {
  if (!url) return false
  const clean = url.trim()
  return /^https?:\/\//i.test(clean) || clean.startsWith('/')
}

/** 合并常驻标签页中的 iframe 与当前处于 hiddenTag 状态的内嵌页 */
const frameItems = computed<FrameItem[]>(() => {
  const list: FrameItem[] = []
  const seen = new Set<string>()

  for (const tab of tabsStore.openIframeTabs) {
    if (!isSafeFrameUrl(tab.frameSrc)) continue
    seen.add(tab.path)
    list.push({
      key: `${tab.path}::${tab.rev}`,
      path: tab.path,
      title: tab.title,
      frameSrc: tab.frameSrc!,
      frameLoading: tab.frameLoading !== false
    })
  }

  if (
    props.activeMenu?.openMode === 'IFRAME' &&
    isSafeFrameUrl(props.activeMenu.frameSrc) &&
    !seen.has(props.activePath)
  ) {
    const rev = tabsStore.getTabRev(props.activePath)
    list.push({
      key: `${props.activePath}::${rev}`,
      path: props.activePath,
      title: props.activeMenu.menuName,
      frameSrc: props.activeMenu.frameSrc,
      frameLoading: props.activeMenu.frameLoading !== false
    })
  }

  return list
})

function markLoaded(key: string) {
  loadedMap[key] = true
  const timer = timerMap.get(key)
  if (timer !== undefined) {
    window.clearTimeout(timer)
    timerMap.delete(key)
  }
}

watch(
  frameItems,
  (items) => {
    const activeKeys = new Set(items.map((item) => item.key))
    // 清理已关闭或已刷新的 iframe 状态与超时器
    for (const key of Object.keys(loadedMap)) {
      if (!activeKeys.has(key)) {
        delete loadedMap[key]
      }
    }
    for (const [key, timer] of timerMap.entries()) {
      if (!activeKeys.has(key)) {
        window.clearTimeout(timer)
        timerMap.delete(key)
      }
    }
    // 对新挂载且启用了加载动画的 iframe 启动兜底超时，避免目标站点慢或拦截时无限 loading
    for (const item of items) {
      if (item.frameLoading && !loadedMap[item.key] && !timerMap.has(item.key)) {
        const t = window.setTimeout(() => {
          markLoaded(item.key)
        }, 10000)
        timerMap.set(item.key, t)
      }
    }
  },
  { immediate: true }
)

onBeforeUnmount(() => {
  for (const timer of timerMap.values()) {
    window.clearTimeout(timer)
  }
  timerMap.clear()
})
</script>

<template>
  <div v-if="frameItems.length" class="iframe-host">
    <div v-for="item in frameItems" v-show="item.path === activePath" :key="item.key" class="iframe-pane">
      <SlimLoading
        v-if="item.frameLoading && !loadedMap[item.key]"
        overlay
        :text="`正在加载「${item.title}」`"
        subtext="请稍候..."
      />
      <iframe
        class="iframe-el"
        :src="item.frameSrc"
        :title="item.title"
        frameborder="0"
        referrerpolicy="no-referrer-when-downgrade"
        @load="markLoaded(item.key)"
      />
    </div>
  </div>
</template>

<style lang="scss" scoped>
.iframe-host {
  position: relative;
  width: 100%;
  height: 100%;
}

.iframe-pane {
  position: relative;
  width: 100%;
  height: 100%;
  background: var(--slim-bg-surface);
}

.iframe-el {
  display: block;
  width: 100%;
  height: 100%;
  border: 0;
  background: #ffffff;
}
</style>
