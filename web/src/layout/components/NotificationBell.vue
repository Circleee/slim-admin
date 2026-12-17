<script setup lang="ts">
import { computed, h, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElButton, ElMessage } from 'element-plus'
import { Bell, Check } from '@element-plus/icons-vue'
import {
  fetchMyMessageSummary,
  markAllMessagesReadApi,
  markMessageReadApi,
  type UserMessageRecord
} from '@/api/system'
import { subscribeSuperviseStream, type SseAlertPayload } from '@/api/supervise/stream'
import { openDialog } from '@/components/common/SlimDialog'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()

const popoverVisible = ref(false)
const activeTab = ref<'message' | 'alert'>('message')
const loading = ref(false)
const unreadMessageCount = ref(0)
const messages = ref<UserMessageRecord[]>([])
const liveAlerts = ref<Array<SseAlertPayload & { unread: boolean }>>([])

let unsubscribeSse: (() => void) | null = null

const unreadAlertCount = computed(() => liveAlerts.value.filter((a) => a.unread).length)
const totalUnread = computed(() => unreadMessageCount.value + unreadAlertCount.value)
const badgeText = computed(() => (totalUnread.value > 99 ? '99+' : String(totalUnread.value)))

function categoryLabel(cat: string): string {
  if (cat === 'FLOW') return '审批'
  if (cat === 'SUPERVISE') return '预警'
  if (cat === 'NOTICE') return '公告'
  return '系统'
}

async function loadInbox() {
  loading.value = true
  try {
    const summary = await fetchMyMessageSummary(15)
    unreadMessageCount.value = summary.unreadCount || 0
    messages.value = summary.recentItems || []
  } catch {
    // 静默容错，避免干扰主界面
  } finally {
    loading.value = false
  }
}

async function handleOpenMessage(item: UserMessageRecord) {
  popoverVisible.value = false
  if (!item.read) {
    try {
      await markMessageReadApi(item.id)
      item.read = true
      unreadMessageCount.value = Math.max(0, unreadMessageCount.value - 1)
      window.dispatchEvent(new CustomEvent('slim:message-updated', { detail: { source: 'bell' } }))
    } catch {
      // ignore
    }
  }
  const dlg = openDialog({
    title: item.title,
    width: '560px',
    hideFooter: true,
    component: {
      render() {
        const children = [
          h(
            'div',
            {
              style:
                'margin-bottom: 12px; font-size: 12.5px; color: var(--slim-text-muted); display: flex; gap: 12px;'
            },
            [
              h('span', `${categoryLabel(item.category)} · ${item.senderName || '系统消息'}`),
              h('span', item.createTime || '')
            ]
          ),
          h('div', { style: 'white-space: pre-wrap; font-size: 14px;' }, item.content || '（无正文内容）')
        ]
        if (item.targetRoute) {
          children.push(
            h('div', { style: 'margin-top: 18px; display: flex; justify-content: flex-end;' }, [
              h(
                ElButton,
                {
                  type: 'primary',
                  onClick: () => {
                    dlg.close()
                    router.push(item.targetRoute)
                  }
                },
                () => '前往处理'
              )
            ])
          )
        }
        return h('div', { style: 'line-height: 1.8; color: var(--slim-text-primary);' }, children)
      }
    }
  })
}

async function handleMarkAllRead() {
  if (activeTab.value === 'message') {
    if (unreadMessageCount.value === 0) return
    try {
      await markAllMessagesReadApi()
      unreadMessageCount.value = 0
      messages.value.forEach((m) => {
        m.read = true
      })
      window.dispatchEvent(new CustomEvent('slim:message-updated', { detail: { source: 'bell' } }))
      ElMessage.success('消息已全部标为已读')
    } catch (err: unknown) {
      ElMessage.error(err instanceof Error ? err.message : '操作失败')
    }
  } else {
    liveAlerts.value.forEach((a) => {
      a.unread = false
    })
  }
}

function handleOpenAlert(item: SseAlertPayload & { unread: boolean }) {
  item.unread = false
  popoverVisible.value = false
  router.push('/sup/center')
}

function goMore() {
  popoverVisible.value = false
  router.push(activeTab.value === 'message' ? '/sys/message' : '/sup/center')
}

function handleMessageUpdated(event: Event) {
  const detail = (event as CustomEvent<{ source?: string }>).detail
  if (detail?.source === 'bell') return
  loadInbox()
}

function handleVisibilityRefresh() {
  if (!document.hidden) {
    loadInbox()
  }
}

watch(
  () => userStore.hasPerm('sup:alert:list'),
  (allowed) => {
    if (allowed && !unsubscribeSse) {
      unsubscribeSse = subscribeSuperviseStream({
        onAlert: (alert) => {
          liveAlerts.value.unshift({ ...alert, unread: true })
          if (liveAlerts.value.length > 20) {
            liveAlerts.value.pop()
          }
          loadInbox()
        }
      })
    } else if (!allowed && unsubscribeSse) {
      unsubscribeSse()
      unsubscribeSse = null
    }
  },
  { immediate: true }
)

onMounted(() => {
  loadInbox()
  document.addEventListener('visibilitychange', handleVisibilityRefresh)
  window.addEventListener('slim:message-updated', handleMessageUpdated)
  window.addEventListener('slim:notice-updated', handleMessageUpdated)
})

onBeforeUnmount(() => {
  document.removeEventListener('visibilitychange', handleVisibilityRefresh)
  window.removeEventListener('slim:message-updated', handleMessageUpdated)
  window.removeEventListener('slim:notice-updated', handleMessageUpdated)
  unsubscribeSse?.()
  unsubscribeSse = null
})
</script>

<template>
  <el-popover
    v-model:visible="popoverVisible"
    placement="bottom-end"
    :width="380"
    trigger="click"
    popper-class="slim-bell-popper"
    @show="loadInbox"
  >
    <template #reference>
      <button
        type="button"
        class="top-bell-btn"
        title="消息通知"
        :aria-label="totalUnread > 0 ? `消息通知，${totalUnread} 条未读` : '消息通知'"
      >
        <el-icon :size="17"><Bell /></el-icon>
        <span v-if="totalUnread > 0" class="bell-badge">{{ badgeText }}</span>
      </button>
    </template>

    <div class="bell-panel">
      <div class="bell-head">
        <div class="bell-tabs" role="tablist">
          <button
            type="button"
            role="tab"
            :aria-selected="activeTab === 'message'"
            class="bell-tab"
            :class="{ active: activeTab === 'message' }"
            @click="activeTab = 'message'"
          >
            <span>我的消息</span>
            <span v-if="unreadMessageCount > 0" class="tab-count">{{ unreadMessageCount }}</span>
          </button>
          <button
            v-if="userStore.hasPerm('sup:alert:list')"
            type="button"
            role="tab"
            :aria-selected="activeTab === 'alert'"
            class="bell-tab"
            :class="{ active: activeTab === 'alert' }"
            @click="activeTab = 'alert'"
          >
            <span>实时预警</span>
            <span v-if="unreadAlertCount > 0" class="tab-count is-warn">{{ unreadAlertCount }}</span>
          </button>
        </div>

        <button
          type="button"
          class="bell-read-all"
          :disabled="activeTab === 'message' ? unreadMessageCount === 0 : unreadAlertCount === 0"
          @click="handleMarkAllRead"
        >
          <el-icon><Check /></el-icon>
          <span>全部已读</span>
        </button>
      </div>

      <div v-loading="loading && activeTab === 'message'" class="bell-list">
        <template v-if="activeTab === 'message'">
          <button
            v-for="item in messages"
            :key="item.id"
            type="button"
            class="bell-item"
            :class="{ 'is-unread': !item.read }"
            @click="handleOpenMessage(item)"
          >
            <span
              class="item-dot"
              :class="{ hidden: item.read, 'is-warn': item.level === 'URGENT' }"
              aria-hidden="true"
            />
            <div class="item-main">
              <div class="item-title-row">
                <span class="item-title">{{ item.title }}</span>
                <span class="item-type" :class="{ 'is-warn': item.category === 'SUPERVISE' }">
                  {{ categoryLabel(item.category) }}
                </span>
              </div>
              <div class="item-time">{{ item.createTime }}</div>
            </div>
          </button>
          <div v-if="!loading && messages.length === 0" class="bell-empty">暂无站内消息</div>
        </template>

        <template v-else>
          <button
            v-for="(item, idx) in liveAlerts"
            :key="`${item.id || idx}-${item.createTime}`"
            type="button"
            class="bell-item"
            :class="{ 'is-unread': item.unread }"
            @click="handleOpenAlert(item)"
          >
            <span class="item-dot is-warn" :class="{ hidden: !item.unread }" aria-hidden="true" />
            <div class="item-main">
              <div class="item-title-row">
                <span class="item-title">{{ item.title || item.ruleName || '数据监督预警' }}</span>
                <span class="item-type is-warn">{{ item.severityName || item.severity || '预警' }}</span>
              </div>
              <div class="item-time">{{ item.createTime || '刚刚' }}</div>
            </div>
          </button>
          <div v-if="liveAlerts.length === 0" class="bell-empty">实时预警已连接，当前暂无新预警</div>
        </template>
      </div>

      <div class="bell-foot">
        <button type="button" class="bell-more" @click="goMore">
          {{ activeTab === 'message' ? '前往我的消息 →' : '前往预警台账查看 →' }}
        </button>
      </div>
    </div>
  </el-popover>
</template>

<style lang="scss" scoped>
.top-bell-btn {
  position: relative;
  width: 34px;
  height: 34px;
  border-radius: var(--slim-radius);
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-subtle);
  color: var(--slim-text-secondary);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition:
    border-color 0.16s ease,
    color 0.16s ease,
    background-color 0.16s ease;

  &:hover {
    border-color: var(--slim-primary);
    color: var(--slim-primary);
    background: var(--slim-bg-surface);
  }
}

.bell-badge {
  position: absolute;
  top: -5px;
  right: -5px;
  min-width: 17px;
  height: 17px;
  padding: 0 4px;
  border-radius: 999px;
  background: #dc2626;
  color: #ffffff;
  font-size: 10.5px;
  font-weight: 700;
  line-height: 17px;
  text-align: center;
  box-shadow: 0 0 0 2px var(--slim-bg-surface);
}

.bell-panel {
  display: flex;
  flex-direction: column;
}

.bell-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--slim-border);
}

.bell-tabs {
  display: inline-flex;
  gap: 6px;
}

.bell-tab {
  border: 0;
  padding: 4px 9px;
  border-radius: 6px;
  background: transparent;
  color: var(--slim-text-secondary);
  font-family: var(--slim-font-sans);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 5px;

  &.active {
    background: var(--slim-primary-soft);
    color: var(--slim-primary);
    font-weight: 600;
  }
}

.tab-count {
  min-width: 16px;
  padding: 0 5px;
  border-radius: 999px;
  background: var(--slim-primary);
  color: #ffffff;
  font-size: 11px;
  line-height: 16px;

  &.is-warn {
    background: #dc2626;
  }
}

.bell-read-all {
  border: 0;
  padding: 3px 6px;
  background: transparent;
  color: var(--slim-primary);
  font-family: var(--slim-font-sans);
  font-size: 12.5px;
  display: inline-flex;
  align-items: center;
  gap: 3px;
  cursor: pointer;

  &:disabled {
    color: var(--slim-text-muted);
    cursor: not-allowed;
  }
}

.bell-list {
  max-height: 320px;
  overflow-y: auto;
  padding: 6px 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.bell-item {
  width: 100%;
  border: 0;
  background: transparent;
  padding: 9px 8px;
  border-radius: 8px;
  text-align: left;
  cursor: pointer;
  display: flex;
  align-items: flex-start;
  gap: 8px;
  transition: background-color 0.15s ease;

  &:hover {
    background: var(--slim-bg-subtle);
  }

  &.is-unread .item-title {
    font-weight: 600;
    color: var(--slim-text-primary);
  }
}

.item-dot {
  width: 7px;
  height: 7px;
  margin-top: 6px;
  border-radius: 50%;
  background: var(--slim-primary);
  flex-shrink: 0;

  &.is-warn {
    background: #dc2626;
  }

  &.hidden {
    opacity: 0;
  }
}

.item-main {
  flex: 1;
  min-width: 0;
}

.item-title-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.item-title {
  font-size: 13px;
  color: var(--slim-text-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.item-type {
  flex-shrink: 0;
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 4px;
  background: var(--slim-bg-subtle);
  color: var(--slim-text-secondary);

  &.is-warn {
    background: #fef2f2;
    color: #b91c1c;
  }
}

.item-time {
  margin-top: 3px;
  font-size: 11.5px;
  color: var(--slim-text-muted);
}

.bell-empty {
  padding: 36px 12px;
  text-align: center;
  font-size: 13px;
  color: var(--slim-text-muted);
}

.bell-foot {
  padding-top: 8px;
  border-top: 1px solid var(--slim-border);
  text-align: center;
}

.bell-more {
  border: 0;
  background: transparent;
  color: var(--slim-primary);
  font-family: var(--slim-font-sans);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;

  &:hover {
    text-decoration: underline;
    text-underline-offset: 3px;
  }
}
</style>
