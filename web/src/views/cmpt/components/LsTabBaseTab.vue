<script setup lang="ts">
import { computed } from 'vue'
import type { LstabFullConfig, ResourceFieldRecord, ResourceRecord } from '@/api/cmpt'

const props = defineProps<{
  form: LstabFullConfig
  isEdit: boolean
  resourceOptions: ResourceRecord[]
  currentResFields: ResourceFieldRecord[]
}>()

const emit = defineEmits<{
  resourceChange: [resId: string]
}>()

const boundResource = computed(() => props.resourceOptions.find((r) => r.id === props.form.resId) || null)
const canEnableWrite = computed(() =>
  Boolean(boundResource.value && boundResource.value.resType === 'TABLE' && !boundResource.value.isView)
)
</script>

<template>
  <div class="base-stack">
    <section class="designer-card">
      <div class="card-section-head">
        <span class="section-bar" />
        <span class="section-title">核心标识与数据绑定</span>
      </div>
      <el-form label-width="124px" class="base-form">
        <div class="base-grid">
          <el-form-item label="列表名称" required>
            <el-input v-model="form.listName" placeholder="例如：用户台账列表" />
          </el-form-item>
          <el-form-item label="列表标识" required>
            <el-input
              v-model="form.listCode"
              :disabled="Boolean(form.builtin)"
              placeholder="唯一编码，如 demo:user:list"
            />
          </el-form-item>
          <el-form-item label="绑定数据资源" :required="!isEdit">
            <div v-if="isEdit" class="res-readonly-box">
              <div class="res-readonly-main">
                <el-tag
                  v-if="boundResource"
                  :type="boundResource.resType === 'SQL' ? 'warning' : 'primary'"
                  effect="light"
                >
                  {{ boundResource.resType === 'SQL' ? 'SQL' : '表' }}
                </el-tag>
                <span class="res-readonly-name">
                  {{ boundResource ? boundResource.resName : form.resId || '未绑定数据资源' }}
                </span>
              </div>
              <span v-if="boundResource?.resCode" class="opt-code">{{ boundResource.resCode }}</span>
            </div>
            <el-select
              v-else
              v-model="form.resId"
              filterable
              placeholder="请选择已登记的数据表或 SQL 脚本"
              style="width: 100%"
              @change="(val: string) => emit('resourceChange', val)"
            >
              <el-option
                v-for="r in resourceOptions"
                :key="r.id"
                :label="`[${r.resType === 'SQL' ? 'SQL' : '表'}] ${r.resName}`"
                :value="r.id"
              >
                <div class="opt-pair">
                  <span>
                    <el-tag
                      :type="r.resType === 'SQL' ? 'warning' : 'primary'"
                      effect="light"
                      style="margin-right: 6px"
                    >
                      {{ r.resType === 'SQL' ? 'SQL' : '表' }}
                    </el-tag>
                    {{ r.resName }}
                  </span>
                  <span class="opt-code">{{ r.resCode }}</span>
                </div>
              </el-option>
            </el-select>
          </el-form-item>
          <el-form-item label="行主键字段">
            <el-input v-model="form.rowKey" placeholder="默认 id" />
          </el-form-item>
          <el-form-item label="默认排序字段">
            <el-select
              v-model="form.defaultSortField"
              clearable
              filterable
              placeholder="可选"
              style="width: 100%"
            >
              <el-option
                v-for="rf in currentResFields"
                :key="rf.fieldName"
                :label="`${rf.fieldLabel} (${rf.fieldName})`"
                :value="rf.fieldName"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="默认排序方向">
            <el-radio-group v-model="form.defaultSortOrder">
              <el-radio-button value="DESC">降序</el-radio-button>
              <el-radio-button value="ASC">升序</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="每页条数">
            <el-input-number v-model="form.pageSize" :min="5" :max="200" style="width: 160px" />
          </el-form-item>
          <el-form-item label="分页选项">
            <el-input v-model="form.pageSizes" placeholder="10,20,50,100" />
          </el-form-item>
          <el-form-item label="操作列宽">
            <el-input-number
              v-model="form.operColWidth"
              :min="0"
              :max="480"
              :step="10"
              style="width: 160px"
            />
          </el-form-item>
          <el-form-item label="模型状态">
            <el-switch
              v-model="form.disabled"
              :disabled="Boolean(form.builtin)"
              active-text="停用"
              inactive-text="启用"
            />
          </el-form-item>
        </div>
        <el-form-item label="用途说明" style="margin-bottom: 0">
          <el-input
            v-model="form.remark"
            type="textarea"
            :rows="2"
            placeholder="选填：描述列表适用场景与业务用途"
          />
        </el-form-item>
      </el-form>
    </section>

    <section class="designer-card">
      <div class="card-section-head">
        <span class="section-bar" />
        <span class="section-title">交互与展示能力</span>
      </div>
      <div class="toggle-tile-grid">
        <label class="toggle-tile" :class="{ active: form.showSearch }">
          <el-checkbox v-model="form.showSearch">显示查询区</el-checkbox>
          <span class="tile-desc">在表格顶部展示动态条件搜索栏</span>
        </label>
        <label class="toggle-tile" :class="{ active: form.showIndex }">
          <el-checkbox v-model="form.showIndex">显示序号列</el-checkbox>
          <span class="tile-desc">自动按当前页码生成连续行号</span>
        </label>
        <label class="toggle-tile" :class="{ active: form.showSelection }">
          <el-checkbox v-model="form.showSelection">开启多选框</el-checkbox>
          <span class="tile-desc">允许勾选多行触发批量操作</span>
        </label>
        <label class="toggle-tile" :class="{ active: form.showPager }">
          <el-checkbox v-model="form.showPager">开启分页</el-checkbox>
          <span class="tile-desc">底部展示统一中文分页导航栏</span>
        </label>
        <label class="toggle-tile" :class="{ active: form.enableExport }">
          <el-checkbox v-model="form.enableExport">允许导出数据</el-checkbox>
          <span class="tile-desc">工具栏展示一键导出数据按钮</span>
        </label>
        <label class="toggle-tile" :class="{ active: form.fixedOper }">
          <el-checkbox v-model="form.fixedOper">右侧固定操作列</el-checkbox>
          <span class="tile-desc">横向滚动时保持操作按钮固定可见</span>
        </label>
        <label class="toggle-tile" :class="{ active: form.showSummary }">
          <el-checkbox v-model="form.showSummary">显示表尾合计行</el-checkbox>
          <span class="tile-desc">按筛选条件全量聚合求和、均值或计数列</span>
        </label>
        <label class="toggle-tile" :class="{ active: form.allowWrite, disabled: !canEnableWrite }">
          <el-checkbox v-model="form.allowWrite" :disabled="!canEnableWrite">允许单表增删改</el-checkbox>
          <span class="tile-desc">
            {{
              canEnableWrite
                ? '启用内置新增/编辑抽屉与单表删除接口'
                : '仅物理数据表资源支持写入（视图/SQL 仅限只读）'
            }}
          </span>
        </label>
      </div>
    </section>
  </div>
</template>

<style lang="scss" scoped>
.base-stack {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.designer-card {
  padding: 16px 18px;
  border-radius: var(--slim-radius);
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-surface);
}
.card-section-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 14px;
}
.section-bar {
  width: 3px;
  height: 14px;
  border-radius: 2px;
  background: var(--slim-primary);
}
.section-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--slim-text-primary);
}
.base-form :deep(.el-form-item__label) {
  white-space: nowrap;
}
.base-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 22px;
}
.res-readonly-box {
  width: 100%;
  min-height: var(--el-component-size, 32px);
  padding: 2px 11px;
  border-radius: var(--el-input-border-radius, var(--slim-radius));
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-subtle);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  box-sizing: border-box;
}
.res-readonly-main {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}
.res-readonly-name {
  color: var(--slim-text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.toggle-tile-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}
.toggle-tile {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px 14px;
  border-radius: var(--slim-radius);
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-subtle);
  cursor: pointer;
  transition: all 0.16s ease;
}
.toggle-tile:hover {
  border-color: color-mix(in srgb, var(--slim-primary) 45%, var(--slim-border));
}
.toggle-tile.active {
  border-color: color-mix(in srgb, var(--slim-primary) 45%, transparent);
  background: color-mix(in srgb, var(--slim-primary) 6%, var(--slim-bg-surface));
}
.toggle-tile.disabled {
  opacity: 0.65;
  cursor: not-allowed;
}
.tile-desc {
  font-size: 12px;
  color: var(--slim-text-muted);
  padding-left: 24px;
}
.opt-pair {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.opt-code {
  font-size: 12px;
  color: var(--slim-text-muted);
  font-family: Consolas, monospace;
}
</style>
