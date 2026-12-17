<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  deleteAlertLevelApi,
  fetchAlertLevelList,
  formatSlaDuration,
  levelBadgeStyle,
  saveAlertLevelApi,
  toggleAlertLevelStatusApi,
  updateAlertLevelApi,
  type SupAlertLevelRecord
} from '@/api/supervise'
import { fetchRoleList, type RoleRecord } from '@/api/system'
import SlimDialogPicker from '@/components/common/SlimDialogPicker.vue'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()

const loading = ref(false)
const levels = ref<SupAlertLevelRecord[]>([])
const roleOptions = ref<RoleRecord[]>([])
const togglingId = ref('')

const COLOR_PRESETS = [
  { label: '警报红', hex: '#dc2626', tagType: 'danger' },
  { label: '高危橙', hex: '#ea580c', tagType: 'warning' },
  { label: '警示黄', hex: '#ca8a04', tagType: 'warning' },
  { label: '关注蓝', hex: '#2563eb', tagType: 'primary' },
  { label: '专项紫', hex: '#7c3aed', tagType: 'primary' },
  { label: '巡检青', hex: '#0d9488', tagType: 'success' }
] as const

const SLA_PRESETS = [
  { label: '30 分钟', value: 30 },
  { label: '1 小时', value: 60 },
  { label: '4 小时', value: 240 },
  { label: '24 小时', value: 1440 },
  { label: '72 小时', value: 4320 },
  { label: '不限时', value: 0 }
]

const drawerVisible = ref(false)
const isEdit = ref(false)
const isBuiltinEdit = ref(false)
const saving = ref(false)
const form = reactive({
  id: '',
  levelCode: '',
  levelName: '',
  colorHex: '#7c3aed',
  tagType: 'primary',
  sortNo: 5,
  defaultSilenceMinutes: 10,
  slaMinutes: 240,
  notifyInApp: true,
  notifyWebhookUrl: '',
  handlerRoleIds: [] as string[],
  handlerUserIds: [] as string[],
  description: '',
  enabled: true
})

async function loadData() {
  loading.value = true
  try {
    const [lvlList, roles] = await Promise.all([
      fetchAlertLevelList(),
      fetchRoleList().catch(() => [] as RoleRecord[])
    ])
    levels.value = lvlList
    roleOptions.value = roles.filter((r) => !r.disabled)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载报警等级失败')
  } finally {
    loading.value = false
  }
}

function openCreate() {
  isEdit.value = false
  isBuiltinEdit.value = false
  Object.assign(form, {
    id: '',
    levelCode: '',
    levelName: '',
    colorHex: '#7c3aed',
    tagType: 'primary',
    sortNo: levels.value.length + 1,
    defaultSilenceMinutes: 10,
    slaMinutes: 240,
    notifyInApp: true,
    notifyWebhookUrl: '',
    handlerRoleIds: [],
    handlerUserIds: [],
    description: '',
    enabled: true
  })
  drawerVisible.value = true
}

function openEdit(row: SupAlertLevelRecord) {
  isEdit.value = true
  isBuiltinEdit.value = Boolean(row.builtin)
  Object.assign(form, {
    id: row.id,
    levelCode: row.levelCode,
    levelName: row.levelName,
    colorHex: row.colorHex || '#2563eb',
    tagType: row.tagType || 'primary',
    sortNo: row.sortNo,
    defaultSilenceMinutes: row.defaultSilenceMinutes,
    slaMinutes: row.slaMinutes,
    notifyInApp: row.notifyInApp,
    notifyWebhookUrl: row.notifyWebhookUrl || '',
    handlerRoleIds: [...(row.handlerRoleIds || [])],
    handlerUserIds: [...(row.handlerUserIds || [])],
    description: row.description || '',
    enabled: row.enabled
  })
  drawerVisible.value = true
}

function pickColorPreset(hex: string, tagType: string) {
  form.colorHex = hex
  form.tagType = tagType
}

async function submitForm() {
  if (!form.levelCode.trim() || !form.levelName.trim()) {
    ElMessage.warning('请填写等级编码与等级名称')
    return
  }
  saving.value = true
  try {
    const payload = {
      levelCode: form.levelCode.trim().toUpperCase(),
      levelName: form.levelName.trim(),
      colorHex: form.colorHex,
      tagType: form.tagType,
      sortNo: form.sortNo,
      defaultSilenceMinutes: form.defaultSilenceMinutes,
      slaMinutes: form.slaMinutes,
      notifyInApp: form.notifyInApp,
      notifyWebhookUrl: form.notifyWebhookUrl.trim(),
      handlerRoleIds: form.handlerRoleIds,
      handlerUserIds: form.handlerUserIds,
      description: form.description.trim(),
      enabled: form.enabled
    }
    if (isEdit.value) {
      await updateAlertLevelApi({ id: form.id, ...payload })
    } else {
      await saveAlertLevelApi(payload)
    }
    ElMessage.success('保存成功')
    drawerVisible.value = false
    await Promise.all([loadData(), userStore.refreshAccess()])
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  } finally {
    saving.value = false
  }
}

async function handleToggle(row: SupAlertLevelRecord, enabled: boolean) {
  togglingId.value = row.id
  try {
    await toggleAlertLevelStatusApi(row.id, enabled)
    ElMessage.success(enabled ? '等级已启用' : '等级已停用')
    await Promise.all([loadData(), userStore.refreshAccess()])
  } catch (err: unknown) {
    row.enabled = !enabled
    ElMessage.error(err instanceof Error ? err.message : '切换失败')
  } finally {
    togglingId.value = ''
  }
}

async function handleDelete(row: SupAlertLevelRecord) {
  try {
    await ElMessageBox.confirm(
      `确认删除报警等级「${row.levelName}」吗？对应的分级子菜单将同步移除。`,
      '确认删除',
      {
        type: 'warning',
        confirmButtonText: '确认',
        cancelButtonText: '取消'
      }
    )
    await deleteAlertLevelApi(row.id)
    ElMessage.success('删除成功')
    await Promise.all([loadData(), userStore.refreshAccess()])
  } catch {
    // cancel or error
  }
}

function goLevelAlerts(row: SupAlertLevelRecord) {
  router.push(row.routePath || `/sup/alerts/${row.levelCode}`)
}

onMounted(loadData)
</script>

<template>
  <div v-loading="loading" class="level-page">
    <!-- 四色分级矩阵总览卡片（点击直达各等级独立台账） -->
    <section class="level-card-grid">
      <div
        v-for="lv in levels"
        :key="lv.id"
        class="slim-card level-card"
        :class="{ disabled: !lv.enabled }"
        :style="{ '--lv-color': lv.colorHex }"
        @click="goLevelAlerts(lv)"
      >
        <div class="lv-card-top">
          <div class="lv-title-wrap">
            <span class="lv-dot" />
            <strong class="lv-name">{{ lv.levelName }}</strong>
            <span class="lv-code slim-mono">{{ lv.levelCode }}</span>
          </div>
          <span class="lv-sla-pill">时限：{{ formatSlaDuration(lv.slaMinutes) }}</span>
        </div>

        <div class="lv-metrics">
          <div class="lv-metric-item">
            <span class="lv-metric-num slim-mono">{{ lv.openAlertCount }}</span>
            <span class="lv-metric-lbl">待处置预警</span>
          </div>
          <div class="lv-metric-item">
            <span class="lv-metric-num slim-mono" :class="{ 'is-overdue': lv.overdueAlertCount > 0 }">
              {{ lv.overdueAlertCount }}
            </span>
            <span class="lv-metric-lbl">已超时</span>
          </div>
          <div class="lv-metric-item">
            <span class="lv-metric-num slim-mono">{{ lv.ruleCount }}</span>
            <span class="lv-metric-lbl">关联规则</span>
          </div>
        </div>

        <div class="lv-card-foot">
          <div class="lv-owners" @click.stop>
            <template v-if="lv.handlerRoles.length || lv.handlerUsers.length">
              <span class="owner-prefix">分管：</span>
              <span v-for="r in lv.handlerRoles.slice(0, 2)" :key="'r' + r.id" class="owner-chip">
                {{ r.name }}
              </span>
              <span v-for="u in lv.handlerUsers.slice(0, 2)" :key="'u' + u.id" class="owner-chip is-user">
                {{ u.name }}
              </span>
              <span v-if="lv.handlerRoles.length + lv.handlerUsers.length > 4" class="owner-more">
                +{{ lv.handlerRoles.length + lv.handlerUsers.length - 4 }}
              </span>
            </template>
            <span v-else class="owner-open">未限制分管（全部有权人员可处置）</span>
          </div>
          <el-button v-perm="'sup:level:edit'" link type="primary" @click.stop="openEdit(lv)">
            配置策略
          </el-button>
        </div>
      </div>
    </section>

    <!-- 报警等级分级管理明细表 -->
    <section class="slim-card table-card">
      <div class="table-head">
        <div class="head-left">
          <span class="slim-display-title head-title">报警等级策略管理</span>
          <span class="head-total">共 {{ levels.length }} 条</span>
        </div>
        <div class="head-actions">
          <el-button @click="loadData">刷新</el-button>
          <el-button v-perm="'sup:level:edit'" type="primary" @click="openCreate">+ 新增报警等级</el-button>
        </div>
      </div>

      <div class="table-wrap">
        <el-table :data="levels" height="100%" stripe style="width: 100%">
          <el-table-column label="排序" width="72" align="center">
            <template #default="{ row }">
              <span class="slim-mono">{{ row.sortNo }}</span>
            </template>
          </el-table-column>
          <el-table-column label="报警等级" min-width="175">
            <template #default="{ row }">
              <div class="lvl-cell">
                <span class="lvl-pill" :style="levelBadgeStyle(row.colorHex)">
                  <span class="pill-dot" :style="{ background: row.colorHex }" />
                  <span>{{ row.levelName }}</span>
                </span>
                <span class="slim-mono sub-code">{{ row.levelCode }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="处置时限 (SLA)" width="150">
            <template #default="{ row }">{{ formatSlaDuration(row.slaMinutes) }}</template>
          </el-table-column>
          <el-table-column label="默认静默" width="110" align="center">
            <template #default="{ row }">
              <span class="slim-mono">{{ row.defaultSilenceMinutes }} 分钟</span>
            </template>
          </el-table-column>
          <el-table-column label="通知渠道" width="175">
            <template #default="{ row }">
              <div class="channel-tags">
                <el-tag :type="row.notifyInApp ? 'success' : 'info'" effect="light">
                  {{ row.notifyInApp ? '站内通知' : '不发站内' }}
                </el-tag>
                <el-tag v-if="row.notifyWebhookUrl" type="primary" effect="light">群机器人</el-tag>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="分管角色 / 责任人" min-width="230">
            <template #default="{ row }">
              <div v-if="row.handlerRoles.length || row.handlerUsers.length" class="owner-tags">
                <el-tag v-for="r in row.handlerRoles" :key="'r-' + r.id" type="warning" effect="light">
                  角色：{{ r.name }}
                </el-tag>
                <el-tag v-for="u in row.handlerUsers" :key="'u-' + u.id" type="primary" effect="light">
                  {{ u.name }}
                </el-tag>
              </div>
              <span v-else class="muted-txt">全部有权人员</span>
            </template>
          </el-table-column>
          <el-table-column label="待处置 / 规则" width="135" align="center">
            <template #default="{ row }">
              <span class="slim-mono">
                <strong :class="{ 'is-overdue': row.openAlertCount > 0 }">{{ row.openAlertCount }}</strong>
                <span class="muted-txt">/ {{ row.ruleCount }}</span>
              </span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="88" align="center">
            <template #default="{ row }">
              <el-switch
                v-model="row.enabled"
                :loading="togglingId === row.id"
                :disabled="!userStore.hasPerm('sup:level:edit')"
                @change="(val: string | number | boolean) => handleToggle(row, Boolean(val))"
              />
            </template>
          </el-table-column>
          <el-table-column label="操作" width="225" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="goLevelAlerts(row)">进入台账</el-button>
              <el-button v-perm="'sup:level:edit'" link type="primary" @click="openEdit(row)">
                配置策略
              </el-button>
              <el-button
                v-if="!row.builtin"
                v-perm="'sup:level:edit'"
                link
                type="danger"
                @click="handleDelete(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </section>

    <!-- 报警等级与分管策略抽屉 -->
    <el-drawer
      v-model="drawerVisible"
      :title="isEdit ? `配置报警等级 · ${form.levelName}` : '新增报警等级'"
      size="min(680px, 92vw)"
      destroy-on-close
    >
      <el-form label-width="126px">
        <div class="form-row-2">
          <el-form-item label="等级编码" required>
            <el-input v-model="form.levelCode" :disabled="isBuiltinEdit" placeholder="大写英文，如 PURPLE" />
          </el-form-item>
          <el-form-item label="等级名称" required>
            <el-input v-model="form.levelName" placeholder="如：红色预警" />
          </el-form-item>
        </div>

        <el-form-item label="等级主题色" required>
          <div class="color-picker-row">
            <el-color-picker v-model="form.colorHex" />
            <div class="preset-swatches">
              <button
                v-for="c in COLOR_PRESETS"
                :key="c.hex"
                type="button"
                class="swatch-btn"
                :class="{ active: form.colorHex.toLowerCase() === c.hex }"
                @click="pickColorPreset(c.hex, c.tagType)"
              >
                <span class="swatch-dot" :style="{ background: c.hex }" />
                <span>{{ c.label }}</span>
              </button>
            </div>
          </div>
        </el-form-item>

        <div class="form-row-2">
          <el-form-item label="严重排序号">
            <el-input-number v-model="form.sortNo" :min="1" :max="99" />
          </el-form-item>
          <el-form-item label="默认静默(分)">
            <el-input-number v-model="form.defaultSilenceMinutes" :min="0" :max="1440" />
          </el-form-item>
        </div>

        <el-form-item label="处置时限(分)">
          <div class="sla-field">
            <el-input-number v-model="form.slaMinutes" :min="0" :max="43200" :step="30" />
            <div class="chip-strip">
              <button
                v-for="p in SLA_PRESETS"
                :key="p.value"
                type="button"
                class="chip-btn"
                :class="{ active: form.slaMinutes === p.value }"
                @click="form.slaMinutes = p.value"
              >
                {{ p.label }}
              </button>
            </div>
          </div>
        </el-form-item>

        <el-form-item label="默认站内通知">
          <el-switch v-model="form.notifyInApp" />
          <span class="inline-hint">新建规则选择该等级时默认带入此通知开关</span>
        </el-form-item>

        <el-form-item label="专属群机器人">
          <el-input
            v-model="form.notifyWebhookUrl"
            placeholder="选填：该等级独立钉钉 / 企业微信 / 飞书群 Webhook 回调地址"
          />
        </el-form-item>

        <div class="owner-section">
          <div class="owner-section-head">
            <strong>分级责任绑定（分开管理与定向推送）</strong>
            <span class="owner-section-tip">
              配置后仅所选角色或责任人（及超级管理员）可处置该级别预警，且站内通知定向送达
            </span>
          </div>

          <el-form-item label="分管处理角色">
            <el-select
              v-model="form.handlerRoleIds"
              multiple
              filterable
              clearable
              placeholder="留空不限定角色"
              style="width: 100%"
            >
              <el-option v-for="r in roleOptions" :key="r.id" :label="r.roleName" :value="r.id" />
            </el-select>
          </el-form-item>

          <el-form-item label="指定责任人员" style="margin-bottom: 0">
            <SlimDialogPicker
              v-model="form.handlerUserIds"
              code="picker:user"
              multiple
              placeholder="留空不限定人员，点击选择具体责任人..."
            />
          </el-form-item>
        </div>

        <el-form-item label="响应要求说明">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="2"
            placeholder="描述该预警等级的触发定级标准与闭环处置要求"
          />
        </el-form-item>

        <el-form-item label="启用状态">
          <el-switch v-model="form.enabled" />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="drawerVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
      </template>
    </el-drawer>
  </div>
</template>

<style lang="scss" scoped>
.level-page {
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.level-card-grid {
  width: 100%;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  flex-shrink: 0;
}
.level-card {
  position: relative;
  padding: 15px 18px 13px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  cursor: pointer;
  overflow: hidden;
  transition:
    transform 0.16s ease,
    border-color 0.16s ease,
    box-shadow 0.2s ease;
}
.level-card::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 4px;
  background: var(--lv-color, var(--slim-primary));
}
.level-card:hover {
  transform: translateY(-2px);
  border-color: color-mix(in srgb, var(--lv-color, var(--slim-primary)) 45%, var(--slim-border));
  box-shadow: 0 12px 26px -12px rgba(15, 23, 42, 0.14);
}
.level-card.disabled {
  opacity: 0.6;
}
.lv-card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.lv-title-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}
.lv-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: var(--lv-color, var(--slim-primary));
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--lv-color, var(--slim-primary)) 22%, transparent);
  flex-shrink: 0;
}
.lv-name {
  font-size: 15px;
  color: var(--slim-text-primary);
}
.lv-code {
  font-size: 12px;
  color: var(--slim-text-muted);
}
.lv-sla-pill {
  font-size: 12px;
  padding: 2px 8px;
  border-radius: 99px;
  background: color-mix(in srgb, var(--lv-color, var(--slim-primary)) 10%, transparent);
  color: var(--lv-color, var(--slim-primary));
  font-weight: 500;
  white-space: nowrap;
}
.lv-metrics {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  padding: 8px 10px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
}
.lv-metric-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
}
.lv-metric-num {
  font-size: 20px;
  font-weight: 700;
  line-height: 1.2;
  color: var(--slim-text-primary);
}
.lv-metric-lbl {
  font-size: 12px;
  color: var(--slim-text-muted);
}
.is-overdue {
  color: #dc2626;
}
.lv-card-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-top: 8px;
  border-top: 1px dashed var(--slim-border);
  font-size: 12.5px;
}
.lv-owners {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
  min-width: 0;
}
.owner-prefix,
.owner-open,
.owner-more {
  color: var(--slim-text-muted);
  font-size: 12px;
}
.owner-chip {
  padding: 1px 7px;
  border-radius: 4px;
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  color: var(--slim-text-secondary);
  font-size: 12px;
}
.owner-chip.is-user {
  color: var(--slim-primary);
  border-color: color-mix(in srgb, var(--slim-primary) 28%, transparent);
  background: var(--slim-primary-soft);
}

.table-card {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.table-head {
  padding: 12px 18px;
  border-bottom: 1px solid var(--slim-border);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-shrink: 0;
}
.head-left {
  display: flex;
  align-items: center;
  gap: 12px;
}
.head-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--slim-text-primary);
}
.head-total {
  font-size: 13px;
  color: var(--slim-text-muted);
}
.head-actions {
  display: flex;
  gap: 8px;
}
.table-wrap {
  flex: 1;
  min-height: 0;
  padding: 8px 14px 14px;
}

.lvl-cell {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}
.lvl-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 10px;
  border-radius: 6px;
  border: 1px solid transparent;
  font-size: 13px;
  font-weight: 600;
  white-space: nowrap;
}
.pill-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
}
.sub-code {
  font-size: 12px;
  color: var(--slim-text-muted);
}
.channel-tags,
.owner-tags {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}
.muted-txt {
  color: var(--slim-text-muted);
  font-size: 13px;
}

.form-row-2 {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}
.color-picker-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}
.preset-swatches {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}
.swatch-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  border-radius: 99px;
  border: 1px solid var(--slim-border-strong);
  background: var(--slim-bg-surface);
  color: var(--slim-text-secondary);
  font-size: 12.5px;
  cursor: pointer;
  transition: all 0.15s ease;
}
.swatch-btn:hover,
.swatch-btn.active {
  border-color: var(--slim-primary);
  color: var(--slim-primary);
  background: var(--slim-primary-soft);
}
.swatch-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
}
.sla-field {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.chip-strip {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}
.chip-btn {
  padding: 3px 10px;
  border-radius: 99px;
  border: 1px solid var(--slim-border-strong);
  background: var(--slim-bg-surface);
  color: var(--slim-text-secondary);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.15s ease;
}
.chip-btn:hover,
.chip-btn.active {
  border-color: var(--slim-primary);
  color: var(--slim-primary);
  background: var(--slim-primary-soft);
}
.inline-hint {
  margin-left: 10px;
  font-size: 12.5px;
  color: var(--slim-text-muted);
}
.owner-section {
  margin-bottom: 18px;
  padding: 14px 16px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.owner-section-head {
  display: flex;
  flex-direction: column;
  gap: 3px;
  font-size: 13.5px;
  color: var(--slim-text-primary);
}
.owner-section-tip {
  font-size: 12px;
  color: var(--slim-text-muted);
}

@media (max-width: 1280px) {
  .level-card-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 680px) {
  .level-card-grid {
    grid-template-columns: 1fr;
  }
}
</style>
