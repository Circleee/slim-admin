import { onMounted, reactive, ref, type Ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { HttpError } from '@/api/http'

export interface PagePayload<T> {
  total: number
  records: T[]
}

export interface UseTablePageOptions<T, Q extends object> {
  /** 返回查询条件初始值，用于初始化与重置 */
  defaultQuery: () => Q
  /** 分页拉取函数 */
  fetcher: (params: Q & { pageNum: number; pageSize: number }) => Promise<PagePayload<T>>
  /** 默认每页条数，默认 20 */
  defaultPageSize?: number
  /** 是否在 onMounted 自动加载，默认 true */
  immediate?: boolean
  /** 加载失败兜底文案 */
  errorText?: string
}

export function disabledFilter(value: string | null | undefined) {
  return value === 'true' || value === 'false' ? { disabled: value === 'true' } : {}
}

function isSilentUnauthorizedError(err: unknown): boolean {
  const httpErr = err as HttpError | null
  if (httpErr?.code === 401 || httpErr?.status === 401) return true
  return err instanceof Error && err.message === ''
}

export function useTablePage<T, Q extends object>(options: UseTablePageOptions<T, Q>) {
  const list = ref<T[]>([]) as Ref<T[]>
  const total = ref(0)
  const loading = ref(false)
  const pageNum = ref(1)
  const pageSize = ref(options.defaultPageSize ?? 20)
  const query = reactive(options.defaultQuery()) as Q
  let requestSeq = 0

  async function loadTable() {
    const seq = ++requestSeq
    loading.value = true
    try {
      const res = await options.fetcher({
        ...query,
        pageNum: pageNum.value,
        pageSize: pageSize.value
      })
      if (seq !== requestSeq) return
      list.value = res?.records ?? []
      total.value = res?.total ?? 0
    } catch (err: unknown) {
      if (seq !== requestSeq) return
      if (!isSilentUnauthorizedError(err)) {
        ElMessage.error(
          err instanceof Error && err.message ? err.message : options.errorText || '加载数据失败'
        )
      }
    } finally {
      if (seq === requestSeq) {
        loading.value = false
      }
    }
  }

  function handleSearch() {
    pageNum.value = 1
    return loadTable()
  }

  function resetQuery() {
    const fresh = options.defaultQuery()
    const queryRec = query as Record<string, unknown>
    const freshRec = fresh as Record<string, unknown>
    for (const key of Object.keys(queryRec)) {
      if (!(key in freshRec)) {
        delete queryRec[key]
      }
    }
    Object.assign(query, fresh)
    pageNum.value = 1
    return loadTable()
  }

  async function confirmDelete(
    targetName: string,
    deleteFn: () => Promise<void>,
    opts?: { title?: string; message?: string; successText?: string }
  ) {
    try {
      await ElMessageBox.confirm(
        opts?.message || `确认删除「${targetName}」吗？`,
        opts?.title || '删除确认',
        {
          confirmButtonText: '确认删除',
          cancelButtonText: '取消',
          type: 'warning'
        }
      )
    } catch {
      return false
    }
    try {
      await deleteFn()
      ElMessage.success(opts?.successText || '删除成功')
      if (list.value.length <= 1 && pageNum.value > 1) {
        pageNum.value -= 1
      }
      await loadTable()
      return true
    } catch (err: unknown) {
      if (!isSilentUnauthorizedError(err)) {
        ElMessage.error(err instanceof Error && err.message ? err.message : '删除失败')
      }
      return false
    }
  }

  if (options.immediate !== false) {
    onMounted(loadTable)
  }

  return {
    list,
    total,
    loading,
    query,
    pageNum,
    pageSize,
    loadTable,
    handleSearch,
    resetQuery,
    confirmDelete
  }
}
