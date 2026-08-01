import type { AxiosResponse } from 'axios'

const XLSX_MIME = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'

export interface ExcelImportRowError {
  rowNum: number
  key: string
  type: 'SKIPPED' | 'FAILED' | string
  reason: string
}

export interface ExcelImportResult {
  totalRows: number
  createdCount: number
  updatedCount: number
  skippedCount: number
  failedCount: number
  errors: ExcelImportRowError[]
}

function parseFilename(disposition?: string): string {
  if (!disposition) return ''
  const utf8Match = disposition.match(/filename\*=UTF-8''([^;]+)/i)
  if (utf8Match && utf8Match[1]) {
    try {
      return decodeURIComponent(utf8Match[1].trim())
    } catch {
      return utf8Match[1].trim()
    }
  }
  const plainMatch = disposition.match(/filename="?([^";]+)"?/i)
  if (plainMatch && plainMatch[1]) {
    try {
      return decodeURIComponent(plainMatch[1].trim())
    } catch {
      return plainMatch[1].trim()
    }
  }
  return ''
}

/**
 * 统一处理后端返回的 Excel（.xlsx）Blob 下载响应，自动识别 JSON 业务报错与服务端文件名
 */
export async function saveExcelResponse(res: AxiosResponse<Blob>, fallbackFilename: string): Promise<void> {
  const data = res.data
  if (data instanceof Blob && data.type && data.type.toLowerCase().includes('json')) {
    const text = await data.text()
    let message = '导出失败'
    try {
      const parsed = JSON.parse(text)
      if (parsed?.message) message = parsed.message
    } catch {
      // ignore
    }
    throw new Error(message)
  }

  const headerName = parseFilename(res.headers?.['content-disposition'])
  const filename =
    headerName || (fallbackFilename.endsWith('.xlsx') ? fallbackFilename : `${fallbackFilename}.xlsx`)
  const blob = data instanceof Blob ? data : new Blob([data], { type: XLSX_MIME })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  URL.revokeObjectURL(url)
}
