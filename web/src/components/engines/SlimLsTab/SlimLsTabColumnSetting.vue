<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { RuntimeColumn } from '@/api/cmpt'
import { useUserStore } from '@/stores/user'

export interface ColumnPrefItem {
  fieldName: string
  visible: boolean
  fixed: '' | 'left' | 'right'
}

const props = defineProps<{
  listCode: string
  columns: RuntimeColumn[]
}>()

const emit = defineEmits<{
  change: [resolvedColumns: RuntimeColumn[]]
}>()

const userStore = useUserStore()
const prefs = ref<ColumnPrefItem[]>([])

const storageKey = computed(() => {
  const uid = userStore.userInfo?.userId || 'anon'
  return `slim-lstab-cols:${uid}:${props.listCode}`
})

const colLabelMap = computed(() => {
  const map = new Map<string, string>()
  for (const c of props.columns) {
    map.set(c.fieldName, c.label || c.fieldName)
  }
  return map
})

const visibleCount = computed(() => prefs.value.filter((p) => p.visible).length)

function buildDefaultPrefs(cols: RuntimeColumn[]): ColumnPrefItem[] {
  return cols.map((c) => ({
    fieldName: c.fieldName,
    visible: c.visible,
    fixed: c.fixed === 'left' || c.fixed === 'right' ? c.fixed : ''
  }))
}

function loadPrefs() {
  const defaults = buildDefaultPrefs(props.columns)
  if (!props.listCode || !props.columns.length) {
    prefs.value = defaults
    emitResolved()
    return
  }
  try {
    const raw = localStorage.getItem(storageKey.value)
    if (!raw) {
      prefs.value = defaults
      emitResolved()
      return
    }
    const saved = JSON.parse(raw) as ColumnPrefItem[]
    if (!Array.isArray(saved)) {
      prefs.value = defaults
      emitResolved()
      return
    }
    const validSet = new Set(props.columns.map((c) => c.fieldName))
    const merged: ColumnPrefItem[] = []
    const seen = new Set<string>()
    for (const item of saved) {
      if (!item?.fieldName || !validSet.has(item.fieldName) || seen.has(item.fieldName)) continue
      seen.add(item.fieldName)
      merged.push({
        fieldName: item.fieldName,
        visible: Boolean(item.visible),
        fixed: item.fixed === 'left' || item.fixed === 'right' ? item.fixed : ''
      })
    }
    for (const d of defaults) {
      if (!seen.has(d.fieldName)) {
        merged.push(d)
      }
    }
    if (!merged.some((p) => p.visible) && merged.length > 0) {
      merged[0].visible = true
    }
    prefs.value = merged
  } catch {
    prefs.value = defaults
  }
  emitResolved()
}

function persistAndEmit() {
  try {
    localStorage.setItem(storageKey.value, JSON.stringify(prefs.value))
  } catch {
    // ignore storage quota errors
  }
  emitResolved()
}

function emitResolved() {
  const colMap = new Map(props.columns.map((c) => [c.fieldName, c]))
  const out: RuntimeColumn[] = []
  for (const p of prefs.value) {
    if (!p.visible) continue
    const base = colMap.get(p.fieldName)
    if (!base) continue
    out.push({
      ...base,
      visible: true,
      fixed: p.fixed
    })
  }
  emit('change', out)
}

function handleToggleVisible(item: ColumnPrefItem, nextVal: boolean) {
  if (!nextVal && visibleCount.value <= 1) {
    item.visible = true
    ElMessage.warning('至少保留一个显示列')
    return
  }
  item.visible = nextVal
  persistAndEmit()
}

function moveCol(idx: number, delta: number) {
  const target = idx + delta
  if (target < 0 || target >= prefs.value.length) return
  const [moved] = prefs.value.splice(idx, 1)
  prefs.value.splice(target, 0, moved)
  persistAndEmit()
}

function togglePin(item: ColumnPrefItem, side: 'left' | 'right') {
  item.fixed = item.fixed === side ? '' : side
  persistAndEmit()
}

function resetDefault() {
  prefs.value = buildDefaultPrefs(props.columns)
  try {
    localStorage.removeItem(storageKey.value)
  } catch {
    // ignore
  }
  emitResolved()
  ElMessage.success('已恢复默认列设置')
}

watch(
  () => [props.listCode, props.columns] as const,
  () => {
    loadPrefs()
  },
  { immediate: true }
)
</script>

<template>
  <el-popover placement="bottom-end" :width="300" trigger="click">
    <template #reference>
      <el-button icon="Setting" title="列设置">列设置</el-button>
    </template>

    <div class="col-set-head">
      <span class="col-set-title">自定义展示列（{{ visibleCount }}/{{ prefs.length }}）</span>
      <el-button link type="primary" @click="resetDefault">恢复默认</el-button>
    </div>

    <div class="col-set-list">
      <div v-for="(item, idx) in prefs" :key="item.fieldName" class="col-set-row">
        <el-checkbox
          :model-value="item.visible"
          class="col-check"
          @change="(val: unknown) => handleToggleVisible(item, Boolean(val))"
        >
          <span class="col-name" :title="colLabelMap.get(item.fieldName)">
            {{ colLabelMap.get(item.fieldName) }}
          </span>
        </el-checkbox>

        <div class="col-ops">
          <el-tooltip content="左固定" placement="top">
            <el-button
              link
              :type="item.fixed === 'left' ? 'primary' : 'info'"
              @click="togglePin(item, 'left')"
            >
              左
            </el-button>
          </el-tooltip>
          <el-tooltip content="右固定" placement="top">
            <el-button
              link
              :type="item.fixed === 'right' ? 'primary' : 'info'"
              @click="togglePin(item, 'right')"
            >
              右
            </el-button>
          </el-tooltip>
          <el-button link icon="ArrowUp" :disabled="idx === 0" @click="moveCol(idx, -1)" />
          <el-button link icon="ArrowDown" :disabled="idx === prefs.length - 1" @click="moveCol(idx, 1)" />
        </div>
      </div>
    </div>
  </el-popover>
</template>

<style lang="scss" scoped>
.col-set-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 8px;
  margin-bottom: 8px;
  border-bottom: 1px solid var(--slim-border);
}
.col-set-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--slim-text-primary);
}
.col-set-list {
  max-height: 320px;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.col-set-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 2px 4px;
  border-radius: 6px;
}
.col-set-row:hover {
  background: var(--slim-bg-subtle);
}
.col-check {
  flex: 1;
  min-width: 0;
  margin-right: 0;
}
.col-name {
  display: inline-block;
  max-width: 145px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  vertical-align: middle;
}
.col-ops {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  flex-shrink: 0;
}
</style>
