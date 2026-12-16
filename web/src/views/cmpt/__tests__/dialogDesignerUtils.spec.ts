import { describe, expect, it } from 'vitest'
import type { DialogFullConfig, ResourceFieldRecord } from '@/api/cmpt'
import {
  applyColumnFieldPick,
  applySearchFieldPick,
  buildDialogSavePayload,
  buildImportedColumns,
  cloneDialogDetail,
  createDialogColumn,
  createDialogSearchField,
  createEmptyDialogForm,
  resolveErrorText,
  resolveLabelField,
  resolveValueField,
  validateDialogForm
} from '../components/dialogDesignerUtils'

function makeField(fieldName: string, fieldLabel = '', isPk = false): ResourceFieldRecord {
  return {
    fieldName,
    fieldLabel,
    dataType: 'STRING',
    jdbcType: 'VARCHAR',
    fieldLength: 64,
    isPk,
    defaultOp: 'EQ',
    sortNo: 1
  }
}

describe('dialogDesignerUtils', () => {
  it('creates clean default form, column and search item models', () => {
    const form = createEmptyDialogForm()
    expect(form.selectionMode).toBe('SINGLE')
    expect(form.valueField).toBe('id')
    expect(form.labelField).toBe('')
    expect(form.dialogWidth).toBe('860px')
    expect(form.pageSize).toBe(10)
    expect(form.disabled).toBe(false)
    expect(form.returnFields).toEqual([])
    expect(form.displayColumns).toEqual([])
    expect(form.searchFields).toEqual([])

    expect(createDialogColumn()).toEqual({
      fieldName: '',
      label: '',
      width: '',
      minWidth: '120',
      dictType: ''
    })

    expect(createDialogSearchField()).toEqual({
      fieldName: '',
      label: '',
      queryOp: 'LIKE',
      controlType: 'INPUT',
      dictType: '',
      placeholder: ''
    })
  })

  it('deep clones dialog detail arrays so edits do not mutate source detail', () => {
    const source: DialogFullConfig = {
      ...createEmptyDialogForm(),
      id: 'dlg-1',
      dialogCode: 'picker:user',
      dialogName: '人员选择器',
      resId: 'res-1',
      labelField: 'real_name',
      returnFields: ['id', 'real_name'],
      displayColumns: [{ fieldName: 'real_name', label: '姓名', width: '', minWidth: '120', dictType: '' }],
      searchFields: [
        {
          fieldName: 'real_name',
          label: '姓名',
          queryOp: 'LIKE',
          controlType: 'INPUT',
          dictType: '',
          placeholder: '请输入姓名'
        }
      ]
    }

    const cloned = cloneDialogDetail(source)
    cloned.returnFields.push('org_name')
    cloned.displayColumns[0].label = '用户姓名'
    cloned.searchFields[0].placeholder = '搜索姓名'

    expect(source.returnFields).toEqual(['id', 'real_name'])
    expect(source.displayColumns[0].label).toBe('姓名')
    expect(source.searchFields[0].placeholder).toBe('请输入姓名')
  })

  it('resolves valueField preferring existing field, then primary key, then first field', () => {
    const fields = [
      makeField('code', '编码'),
      makeField('user_id', '用户主键', true),
      makeField('real_name', '姓名')
    ]

    expect(resolveValueField([], 'id')).toBe('id')
    expect(resolveValueField(fields, 'code')).toBe('code')
    expect(resolveValueField(fields, 'missing')).toBe('user_id')
    expect(resolveValueField([makeField('code', '编码'), makeField('real_name', '姓名')], '')).toBe('code')
  })

  it('resolves labelField preferring existing field, then name/title/label match, then second/first field', () => {
    const withName = [
      makeField('id', '主键', true),
      makeField('code', '编码'),
      makeField('org_title', '机构名称')
    ]
    expect(resolveLabelField([], 'name')).toBe('name')
    expect(resolveLabelField(withName, 'code')).toBe('code')
    expect(resolveLabelField(withName, '')).toBe('org_title')

    const withoutMatch = [makeField('id', '主键', true), makeField('code', '编码')]
    expect(resolveLabelField(withoutMatch, 'missing')).toBe('code')

    const single = [makeField('id', '主键', true)]
    expect(resolveLabelField(single, '')).toBe('id')
  })

  it('imports up to 6 non-system columns and deduplicates returnFields', () => {
    const fields = [
      makeField('ID', '主键', true),
      makeField('username', '账号'),
      makeField('password', '密码'),
      makeField('real_name', '姓名'),
      makeField('org_name', ''),
      makeField('phone', '手机号'),
      makeField('email', '邮箱'),
      makeField('status', '状态'),
      makeField('remark', '备注'),
      makeField('deleted', '删除标记'),
      makeField('update_by', '更新人'),
      makeField('update_time', '更新时间')
    ]

    const { displayColumns, returnFields } = buildImportedColumns(fields, 'ID', 'real_name')
    expect(displayColumns).toHaveLength(6)
    expect(displayColumns.map((c) => c.fieldName)).toEqual([
      'username',
      'real_name',
      'org_name',
      'phone',
      'email',
      'status'
    ])
    expect(displayColumns[0]).toEqual({
      fieldName: 'username',
      label: '账号',
      width: '',
      minWidth: '130',
      dictType: ''
    })
    expect(displayColumns[2].label).toBe('org_name')
    expect(returnFields).toEqual(['ID', 'real_name', 'username', 'org_name', 'phone', 'email', 'status'])
  })

  it('auto-fills column and search labels only when label is empty', () => {
    const fields = [makeField('real_name', '姓名'), makeField('code', '')]

    const col = createDialogColumn()
    col.fieldName = 'real_name'
    applyColumnFieldPick(col, fields)
    expect(col.label).toBe('姓名')

    col.fieldName = 'code'
    applyColumnFieldPick(col, fields)
    expect(col.label).toBe('姓名')

    const fallbackCol = createDialogColumn()
    fallbackCol.fieldName = 'code'
    applyColumnFieldPick(fallbackCol, fields)
    expect(fallbackCol.label).toBe('code')

    const sf = createDialogSearchField()
    sf.fieldName = 'real_name'
    applySearchFieldPick(sf, fields)
    expect(sf.label).toBe('姓名')
    expect(sf.placeholder).toBe('请输入姓名')

    sf.fieldName = 'code'
    applySearchFieldPick(sf, fields)
    expect(sf.label).toBe('姓名')
    expect(sf.placeholder).toBe('请输入姓名')
  })

  it('filters out blank columns and search fields when building save payload', () => {
    const form: DialogFullConfig = {
      ...createEmptyDialogForm(),
      dialogName: '机构选择器',
      dialogCode: 'picker:org',
      resId: 'res-org',
      valueField: 'id',
      labelField: 'org_name',
      displayColumns: [
        { fieldName: 'org_name', label: '机构名称' },
        { fieldName: '   ', label: '空列' }
      ],
      searchFields: [
        { fieldName: '', label: '空条件', queryOp: 'LIKE', controlType: 'INPUT' },
        { fieldName: 'org_code', label: '机构编码', queryOp: 'EQ', controlType: 'INPUT' }
      ]
    }

    const payload = buildDialogSavePayload(form)
    expect(payload.displayColumns).toEqual([{ fieldName: 'org_name', label: '机构名称' }])
    expect(payload.searchFields).toEqual([
      { fieldName: 'org_code', label: '机构编码', queryOp: 'EQ', controlType: 'INPUT' }
    ])
    expect(form.displayColumns).toHaveLength(2)
    expect(form.searchFields).toHaveLength(2)
  })

  it('validates required basic parameters and field mappings', () => {
    const form = createEmptyDialogForm()
    expect(validateDialogForm(form)).toBe('请完善弹窗名称、弹窗标识和绑定的数据资源')

    form.dialogName = '人员选择器'
    form.dialogCode = 'picker:user'
    form.resId = 'res-user'
    expect(validateDialogForm(form)).toBe('请指定键值字段与显示名字段')

    form.labelField = 'real_name'
    expect(validateDialogForm(form)).toBe('')
  })

  it('resolves error message while suppressing empty 401 unauthorized errors', () => {
    expect(resolveErrorText(new Error('弹窗标识已存在'), '保存失败')).toBe('弹窗标识已存在')
    expect(resolveErrorText({ code: 401, message: '' }, '保存失败')).toBe('')
    expect(resolveErrorText({ code: 500, message: '' }, '保存失败')).toBe('保存失败')
    expect(resolveErrorText(null, '加载失败')).toBe('加载失败')
  })
})
