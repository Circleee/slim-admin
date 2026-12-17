<script setup lang="ts">
import { formatSlaDuration, type LevelCountItem, type SupAlertLevelRecord } from '@/api/supervise'

defineProps<{
  lockedLevelCode: string
  currentLevel: SupAlertLevelRecord | null
  currentLevelStat: LevelCountItem | null
  sseConnected: boolean
}>()

const emit = defineEmits<{
  goCenter: []
  goLevelConfig: []
}>()
</script>

<template>
  <section class="slim-card level-hero" :style="{ '--lv-color': currentLevel?.colorHex || '#2563eb' }">
    <div class="lh-main">
      <div class="lh-title-row">
        <span class="lh-dot" />
        <h2 class="lh-title">{{ currentLevel?.levelName || `${lockedLevelCode} 预警` }}</h2>
        <span class="lh-code slim-mono">{{ lockedLevelCode }}</span>
        <el-tag v-if="currentLevel" :type="currentLevel.canHandle ? 'success' : 'info'" effect="light">
          {{ currentLevel.canHandle ? '您有本级处置权限' : '非本级分管人（仅查看）' }}
        </el-tag>
        <span class="sse-pill" :class="{ online: sseConnected }">
          <span class="dot" />
          <span>{{ sseConnected ? '实时监听中' : '重连中' }}</span>
        </span>
      </div>
      <div v-if="currentLevel?.description" class="lh-desc">{{ currentLevel.description }}</div>
      <div class="lh-meta-row">
        <span>
          处置时限：
          <strong>{{ formatSlaDuration(currentLevel?.slaMinutes) }}</strong>
        </span>
        <span class="meta-sep">·</span>
        <span>
          默认静默：
          <strong>{{ currentLevel?.defaultSilenceMinutes ?? 5 }} 分钟</strong>
        </span>
        <span class="meta-sep">·</span>
        <span>
          分管责任：
          <template
            v-if="currentLevel && (currentLevel.handlerRoles.length || currentLevel.handlerUsers.length)"
          >
            <span v-for="r in currentLevel.handlerRoles" :key="'r' + r.id" class="owner-pill">
              角色：{{ r.name }}
            </span>
            <span v-for="u in currentLevel.handlerUsers" :key="'u' + u.id" class="owner-pill is-user">
              {{ u.name }}
            </span>
          </template>
          <strong v-else>全部有权人员</strong>
        </span>
      </div>
    </div>

    <div class="lh-right">
      <div class="lh-stat-strip">
        <div class="lh-stat">
          <span class="lh-stat-num slim-mono">
            {{ currentLevelStat?.openCount ?? currentLevel?.openAlertCount ?? 0 }}
          </span>
          <span class="lh-stat-lbl">待处置</span>
        </div>
        <div class="lh-stat">
          <span
            class="lh-stat-num slim-mono"
            :class="{ 'text-danger': (currentLevelStat?.overdueCount ?? 0) > 0 }"
          >
            {{ currentLevelStat?.overdueCount ?? currentLevel?.overdueAlertCount ?? 0 }}
          </span>
          <span class="lh-stat-lbl">已超时</span>
        </div>
        <div class="lh-stat">
          <span class="lh-stat-num slim-mono">{{ currentLevelStat?.todayCount ?? 0 }}</span>
          <span class="lh-stat-lbl">今日新增</span>
        </div>
      </div>
      <div class="lh-actions">
        <el-button @click="emit('goCenter')">全部台账</el-button>
        <el-button v-perm="'sup:level:list'" type="primary" plain @click="emit('goLevelConfig')">
          配置本级策略
        </el-button>
      </div>
    </div>
  </section>
</template>

<style lang="scss" scoped>
.level-hero {
  position: relative;
  flex-shrink: 0;
  padding: 16px 20px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 16px;
  overflow: hidden;
  border-left: 4px solid var(--lv-color, var(--slim-primary));
  background: linear-gradient(
    90deg,
    color-mix(in srgb, var(--lv-color, var(--slim-primary)) 8%, var(--slim-bg-surface)),
    var(--slim-bg-surface) 58%
  );
}
.lh-main {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
  flex: 1;
}
.lh-title-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}
.lh-dot {
  width: 11px;
  height: 11px;
  border-radius: 50%;
  background: var(--lv-color, var(--slim-primary));
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--lv-color, var(--slim-primary)) 22%, transparent);
}
.lh-title {
  margin: 0;
  font-size: 18px;
  font-weight: 700;
  color: var(--slim-text-primary);
}
.lh-code {
  font-size: 12px;
  color: var(--slim-text-muted);
}
.lh-desc {
  font-size: 13px;
  color: var(--slim-text-secondary);
}
.lh-meta-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  font-size: 12.5px;
  color: var(--slim-text-secondary);
}
.meta-sep {
  color: var(--slim-border-strong);
}
.owner-pill {
  display: inline-block;
  margin-left: 4px;
  padding: 1px 7px;
  border-radius: 4px;
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  font-size: 12px;
  color: var(--slim-text-primary);
}
.owner-pill.is-user {
  color: var(--slim-primary);
  background: var(--slim-primary-soft);
  border-color: color-mix(in srgb, var(--slim-primary) 26%, transparent);
}
.lh-right {
  display: flex;
  align-items: center;
  gap: 18px;
  flex-wrap: wrap;
}
.lh-stat-strip {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 8px 16px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
}
.lh-stat {
  display: flex;
  flex-direction: column;
  align-items: center;
  min-width: 52px;
}
.lh-stat-num {
  font-size: 20px;
  font-weight: 700;
  color: var(--slim-text-primary);
  line-height: 1.2;
}
.lh-stat-lbl {
  font-size: 12px;
  color: var(--slim-text-muted);
}
.text-danger {
  color: var(--slim-danger);
}
.sse-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: var(--slim-text-muted);
}
.sse-pill.online {
  color: var(--slim-success);
}
.sse-pill .dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: currentColor;
}
.lh-actions {
  display: flex;
  gap: 8px;
}
</style>
