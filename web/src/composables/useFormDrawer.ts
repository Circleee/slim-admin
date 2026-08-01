import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import type { HttpError } from '@/api/http'

export interface UseFormDrawerOptions<F extends object, R = Partial<F>> {
  /** 返回表单初始值，用于初始化与新增重置 */
  defaultForm: () => F
  /** 编辑态行数据到表单数据的映射，默认浅拷贝覆盖 */
  mapEdit?: (row: R) => Partial<F>
  /** 打开新增抽屉后的附加初始化（如清空附属选择状态） */
  onOpenCreate?: (form: F) => void
  /** 打开编辑抽屉后的附加初始化（如回填附属选择状态） */
  onOpenEdit?: (row: R, form: F) => void
  /** 提交前校验：返回非空字符串时弹出 warning 并拦截，返回 false 时静默拦截 */
  validate?: (form: F, isEdit: boolean) => string | boolean | void | Promise<string | boolean | void>
  /** 执行提交保存（若返回字符串，将覆盖默认成功提示） */
  onSubmit: (form: F, isEdit: boolean) => Promise<string | void>
  /** 保存成功后的回调（通常传入 loadTable） */
  onSuccess?: () => void | Promise<void>
  /** 成功提示文案（传空字符串可关闭自动提示） */
  successText?: string | ((isEdit: boolean) => string)
  /** 保存失败兜底文案 */
  errorText?: string
}

function resetReactiveForm<F extends object>(target: F, fresh: F, patch: Partial<F>) {
  const rec = target as Record<string, unknown>
  const freshRec = fresh as Record<string, unknown>
  for (const key of Object.keys(rec)) {
    if (!(key in freshRec)) {
      delete rec[key]
    }
  }
  Object.assign(target, fresh, patch)
}

function isSilentUnauthorizedError(err: unknown): boolean {
  const httpErr = err as HttpError | null
  if (httpErr?.code === 401 || httpErr?.status === 401) return true
  return err instanceof Error && err.message === ''
}

/**
 * 封装后台管理页通用的抽屉/弹窗表单状态机（打开新增、打开编辑、提交防重、loading 与错误处理）
 */
export function useFormDrawer<F extends object, R = Partial<F>>(options: UseFormDrawerOptions<F, R>) {
  const visible = ref(false)
  const isEdit = ref(false)
  const saving = ref(false)
  const form = reactive(options.defaultForm()) as F

  function openCreate(initialPatch?: Partial<F>) {
    isEdit.value = false
    const fresh = options.defaultForm()
    resetReactiveForm(form, fresh, initialPatch ?? {})
    options.onOpenCreate?.(form)
    visible.value = true
  }

  function openEdit(row: R) {
    isEdit.value = true
    const fresh = options.defaultForm()
    const mapped = options.mapEdit ? options.mapEdit(row) : (row as unknown as Partial<F>)
    resetReactiveForm(form, fresh, mapped)
    options.onOpenEdit?.(row, form)
    visible.value = true
  }

  function close() {
    visible.value = false
  }

  async function submit(): Promise<boolean> {
    if (saving.value) return false
    if (options.validate) {
      const check = await options.validate(form, isEdit.value)
      if (typeof check === 'string' && check) {
        ElMessage.warning(check)
        return false
      }
      if (check === false) {
        return false
      }
    }
    saving.value = true
    try {
      const customMsg = await options.onSubmit(form, isEdit.value)
      const fallbackMsg =
        typeof options.successText === 'function'
          ? options.successText(isEdit.value)
          : (options.successText ?? '保存成功')
      const finalMsg = typeof customMsg === 'string' ? customMsg : fallbackMsg
      if (finalMsg) {
        ElMessage.success(finalMsg)
      }
      visible.value = false
      await options.onSuccess?.()
      return true
    } catch (err: unknown) {
      if (!isSilentUnauthorizedError(err)) {
        ElMessage.error(err instanceof Error && err.message ? err.message : options.errorText || '保存失败')
      }
      return false
    } finally {
      saving.value = false
    }
  }

  return {
    visible,
    isEdit,
    saving,
    form,
    openCreate,
    openEdit,
    close,
    submit
  }
}
