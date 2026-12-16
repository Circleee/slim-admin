import type { DialogColumnItem, DialogFullConfig, DialogSearchItem, ResourceFieldRecord } from '@/api/cmpt'

export type DialogDesignerTab = 'basic' | 'columns' | 'search'

/** 导入常用展示列时需要忽略的系统字段 */
const IGNORED_IMPORT_FIELDS = new Set(['id', 'deleted', 'password', 'update_by', 'update_time'])

export function createEmptyDialogForm(): DialogFullConfig {
  return {
    id: '',
    dialogCode: '',
    dialogName: '',
    resId: '',
    selectionMode: 'SINGLE',
    valueField: 'id',
    labelField: '',
    returnFields: [],
    displayColumns: [],
    searchFields: [],
    dialogWidth: '860px',
    pageSize: 10,
    disabled: false,
    remark: ''
  }
}

export function createDialogColumn(): DialogColumnItem {
  return { fieldName: '', label: '', width: '', minWidth: '120', dictType: '' }
}

export function createDialogSearchField(): DialogSearchItem {
  return {
    fieldName: '',
    label: '',
    queryOp: 'LIKE',
    controlType: 'INPUT',
    dictType: '',
    placeholder: ''
  }
}

/** 深拷贝详情，避免编辑时直接修改接口返回对象 */
export function cloneDialogDetail(detail: DialogFullConfig): DialogFullConfig {
  return {
    ...detail,
    returnFields: [...(detail.returnFields || [])],
    displayColumns: (detail.displayColumns || []).map((c) => ({ ...c })),
    searchFields: (detail.searchFields || []).map((s) => ({ ...s }))
  }
}

/** 当前键值字段不在资源字段中时，优先选主键，否则取第一个字段 */
export function resolveValueField(fields: ResourceFieldRecord[], current: string): string {
  if (!fields.length) return current
  if (current && fields.some((f) => f.fieldName === current)) return current
  return (fields.find((f) => f.isPk) || fields[0]).fieldName
}

/** 当前显示名字段不在资源字段中时，优先匹配 name/title/label，否则取第二个字段 */
export function resolveLabelField(fields: ResourceFieldRecord[], current: string): string {
  if (!fields.length) return current
  if (current && fields.some((f) => f.fieldName === current)) return current
  const hit = fields.find((f) => /name|title|label/i.test(f.fieldName)) || fields[1] || fields[0]
  return hit.fieldName
}

/** 从资源字段中挑选常用展示列（最多 6 个），并生成对应的返回字段 */
export function buildImportedColumns(
  fields: ResourceFieldRecord[],
  valueField: string,
  labelField: string
): { displayColumns: DialogColumnItem[]; returnFields: string[] } {
  const picked = fields.filter((f) => !IGNORED_IMPORT_FIELDS.has(f.fieldName.toLowerCase())).slice(0, 6)
  return {
    displayColumns: picked.map((f) => ({
      fieldName: f.fieldName,
      label: f.fieldLabel || f.fieldName,
      width: '',
      minWidth: '130',
      dictType: ''
    })),
    returnFields: Array.from(new Set([valueField, labelField, ...picked.map((f) => f.fieldName)]))
  }
}

/** 选择展示列字段后，若未填写列标题则自动回填资源字段标签 */
export function applyColumnFieldPick(col: DialogColumnItem, fields: ResourceFieldRecord[]): void {
  const hit = fields.find((f) => f.fieldName === col.fieldName)
  if (hit && !col.label) {
    col.label = hit.fieldLabel || hit.fieldName
  }
}

/** 选择查询条件字段后，若未填写标签则自动回填标签与默认占位提示 */
export function applySearchFieldPick(sf: DialogSearchItem, fields: ResourceFieldRecord[]): void {
  const hit = fields.find((f) => f.fieldName === sf.fieldName)
  if (hit && !sf.label) {
    sf.label = hit.fieldLabel || hit.fieldName
    sf.placeholder = `请输入${sf.label}`
  }
}

/** 提交前剔除未填写字段名的展示列与查询条件 */
export function buildDialogSavePayload(form: DialogFullConfig): DialogFullConfig {
  return {
    ...form,
    displayColumns: form.displayColumns.filter((c) => c.fieldName && c.fieldName.trim()),
    searchFields: form.searchFields.filter((s) => s.fieldName && s.fieldName.trim())
  }
}

/** 校验基本参数，返回首个错误提示；通过时返回空串 */
export function validateDialogForm(form: DialogFullConfig): string {
  if (!form.dialogName.trim() || !form.dialogCode.trim() || !form.resId) {
    return '请完善弹窗名称、弹窗标识和绑定的数据资源'
  }
  if (!form.valueField.trim() || !form.labelField.trim()) {
    return '请指定键值字段与显示名字段'
  }
  return ''
}

/** 解析请求异常提示：优先使用后端消息，401 交由全局拦截处理（返回空串） */
export function resolveErrorText(err: unknown, fallback: string): string {
  if (err && typeof err === 'object') {
    const { message, code } = err as { message?: unknown; code?: unknown }
    if (typeof message === 'string' && message) return message
    if (code === 401) return ''
  }
  return fallback
}
