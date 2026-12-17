<script setup lang="ts">
import { ref } from 'vue'
import type { UserMessageRecord } from '@/api/system'
import HomeEmptyIllustration from './HomeEmptyIllustration.vue'

defineProps<{
  messages: UserMessageRecord[]
  unreadCount: number | null
  loadError?: boolean
}>()

const emit = defineEmits<{
  readMessage: [item: UserMessageRecord]
  readAll: []
  jump: [path: string]
}>()

const detailVisible = ref(false)
const activeItem = ref<UserMessageRecord | null>(null)

function shortTime(raw?: string): string {
  if (!raw) return ''
  const s = raw.trim()
  return s.length >= 16 ? s.slice(5, 16) : s
}

function categoryLabel(cat: string): string {
  if (cat === 'FLOW') return '审批'
  if (cat === 'SUPERVISE') return '预警'
  if (cat === 'NOTICE') return '公告'
  return '系统'
}

function categoryTagType(cat: string): 'primary' | 'danger' | 'success' | 'info' {
  if (cat === 'FLOW') return 'primary'
  if (cat === 'SUPERVISE') return 'danger'
  if (cat === 'NOTICE') return 'success'
  return 'info'
}

function handleClickRow(item: UserMessageRecord) {
  activeItem.value = item
  detailVisible.value = true
  if (!item.read) {
    emit('readMessage', item)
  }
}

function handleDetailJump() {
  if (!activeItem.value?.targetRoute) return
  const target = activeItem.value.targetRoute
  detailVisible.value = false
  emit('jump', target)
}
</script>

<template>
  <div class="slim-card panel">
    <div class="panel-head">
      <div class="head-left">
        <span class="title-bar" />
        <h3>最新站内消息</h3>
        <span v-if="unreadCount && unreadCount > 0" class="unread-badge slim-mono">
          {{ unreadCount }} 未读
        </span>
      </div>
      <div class="head-actions">
        <el-button v-if="unreadCount && unreadCount > 0" link type="primary" @click="emit('readAll')">
          全部已读
        </el-button>
        <el-button link type="primary" @click="emit('jump', '/sys/message')">全部消息</el-button>
      </div>
    </div>

    <div class="panel-body">
      <div v-if="messages.length" class="msg-list">
        <div
          v-for="item in messages"
          :key="item.id"
          class="msg-row"
          :class="{ 'is-unread': !item.read }"
          @click="handleClickRow(item)"
        >
          <span
            class="msg-dot"
            :class="{ active: !item.read, urgent: !item.read && item.level === 'URGENT' }"
            aria-hidden="true"
          />
          <el-tag :type="categoryTagType(item.category)" effect="light">
            {{ categoryLabel(item.category) }}
          </el-tag>
          <span class="msg-title" :title="item.title">{{ item.title }}</span>
          <span class="msg-time slim-mono">{{ shortTime(item.createTime) }}</span>
        </div>
      </div>

      <div v-else class="panel-empty">
        <HomeEmptyIllustration kind="notice-empty" />
        <div class="empty-title">{{ loadError ? '站内消息加载失败' : '暂无站内消息' }}</div>
        <div class="empty-desc">
          {{
            loadError
              ? '当前无法获取站内消息，请点击页面右上角「刷新态势」重试'
              : '审批待办、数据预警与系统公告将在此统一汇总'
          }}
        </div>
      </div>
    </div>

    <el-dialog v-model="detailVisible" :title="activeItem?.title || '消息详情'" width="540px">
      <template v-if="activeItem">
        <div class="dialog-meta">
          <el-tag :type="categoryTagType(activeItem.category)" effect="light">
            {{ categoryLabel(activeItem.category) }}
          </el-tag>
          <span>{{ activeItem.senderName || '系统消息' }}</span>
          <span class="slim-mono">{{ activeItem.createTime }}</span>
        </div>
        <div class="dialog-body">{{ activeItem.content || '（无正文内容）' }}</div>
      </template>
      <template #footer>
        <el-button @click="detailVisible = false">取消</el-button>
        <el-button v-if="activeItem?.targetRoute" type="primary" @click="handleDetailJump">
          前往处理
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style lang="scss" scoped>
.panel {
  height: 100%;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.panel-head {
  padding: 13px 18px;
  border-bottom: 1px solid var(--slim-border);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.head-left {
  display: flex;
  align-items: center;
  gap: 10px;
}

.title-bar {
  width: 3px;
  height: 15px;
  border-radius: 2px;
  background: var(--slim-primary);
}

.panel-head h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 700;
  color: var(--slim-text-primary);
}

.unread-badge {
  padding: 2px 8px;
  border-radius: 999px;
  background: color-mix(in srgb, #dc2626 12%, transparent);
  color: #dc2626;
  font-size: 12px;
  font-weight: 600;
}

.head-actions {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.panel-body {
  flex: 1;
  min-height: 220px;
  padding: 8px 12px;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
}

.msg-list {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.msg-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 10px;
  border-radius: var(--slim-radius);
  cursor: pointer;
  transition: background-color 0.14s ease;

  &:hover {
    background: var(--slim-bg-subtle);
  }

  &.is-unread .msg-title {
    font-weight: 600;
    color: var(--slim-text-primary);
  }
}

.msg-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: transparent;
  flex-shrink: 0;

  &.active {
    background: var(--slim-primary);
  }

  &.urgent {
    background: #dc2626;
  }
}

.msg-title {
  flex: 1;
  min-width: 0;
  font-size: 13.5px;
  color: var(--slim-text-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.msg-time {
  font-size: 12px;
  color: var(--slim-text-muted);
  flex-shrink: 0;
}

.panel-empty {
  flex: 1;
  min-height: 190px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  padding: 16px;
}

.empty-title {
  margin-top: 8px;
  font-size: 14px;
  font-weight: 600;
  color: var(--slim-text-primary);
}

.empty-desc {
  margin-top: 4px;
  font-size: 12.5px;
  color: var(--slim-text-muted);
}

.dialog-meta {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
  font-size: 13px;
  color: var(--slim-text-muted);
}

.dialog-body {
  white-space: pre-wrap;
  line-height: 1.8;
  font-size: 14px;
  color: var(--slim-text-primary);
}
</style>
