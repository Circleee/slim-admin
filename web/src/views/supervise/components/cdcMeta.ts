import type { DatasourceOption } from '@/api/cmpt'
import type { CdcSourceRecord } from '@/api/supervise'

export type CdcTagType = 'primary' | 'success' | 'warning' | 'danger' | 'info'

export interface CaptureModeMeta {
  value: string
  label: string
  tagType: CdcTagType
  desc: string
}

export const CAPTURE_MODES: readonly CaptureModeMeta[] = [
  {
    value: 'DEBEZIUM_WAL',
    label: 'Debezium 逻辑日志',
    tagType: 'primary',
    desc: '嵌入式 Debezium 直连逻辑复制日志流，零入侵高并发（需数据库开启逻辑复制）'
  },
  {
    value: 'DEBEZIUM_MYSQL',
    label: 'Debezium Binlog',
    tagType: 'primary',
    desc: '嵌入式 Debezium 直连 Binlog 行镜像，支持跨库日志实时捕获'
  },
  {
    value: 'PG_TRIGGER',
    label: '触发器实时队列',
    tagType: 'success',
    desc: '零改库配置、无需重启数据库，一键装卸轻量触发器并捕获完整修改前后快照'
  },
  {
    value: 'SNAPSHOT_POLLING',
    label: '跨库快照轮询',
    tagType: 'warning',
    desc: '零 DDL 权限，通吃所有只读关系型数据库，按周期比对快照并计算字段级差异'
  },
  {
    value: 'WEBHOOK',
    label: 'Webhook 外部推流',
    tagType: 'info',
    desc: '标准化 HTTP 接入入口，无缝承接外部流引擎或第三方系统推流'
  }
]

const BUILTIN_TABLE_LABELS: Record<string, string> = {
  sys_user: '用户档案数据',
  sys_role: '角色权限数据',
  sys_org: '组织机构数据',
  sys_menu: '菜单资源数据',
  sys_config: '系统参数数据',
  sys_dict_type: '字典分类数据',
  sys_dict_data: '字典明细数据',
  sys_notice: '通知公告数据'
}

export function modeMeta(mode: string): CaptureModeMeta {
  return (
    CAPTURE_MODES.find((m) => m.value === mode) || {
      value: mode,
      label: mode,
      tagType: 'info',
      desc: ''
    }
  )
}

/**
 * 列表展示友好监听对象名，避免前端表格直接暴露内置 slim_admin.sys_* 物理表标识
 */
export function formatCdcTargetLabel(row: CdcSourceRecord, dsOptions: DatasourceOption[]): string {
  const ds = dsOptions.find((d) => d.id === row.dsId)
  const dsPrefix = ds ? ds.dsName : row.dsId === 'DEFAULT' || !row.dsId ? '主数据源' : row.dsId
  const tableKey = (row.tableName || '').trim().toLowerCase()
  const isInternalSchema = !row.schemaName || row.schemaName.trim().toLowerCase() === 'slim_admin'
  if (isInternalSchema && BUILTIN_TABLE_LABELS[tableKey]) {
    return `${dsPrefix} · ${BUILTIN_TABLE_LABELS[tableKey]}`
  }
  if (isInternalSchema) {
    return `${dsPrefix} · ${row.tableName || '-'}`
  }
  return `${row.schemaName}.${row.tableName}`
}
