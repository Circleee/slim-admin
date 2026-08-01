const PINYIN_LETTERS = 'ABCDEFGHJKLMNOPQRSTWXYZ'
const PINYIN_BOUNDARIES = '阿芭擦搭蛾发噶哈讥喀垃妈拿哦啪期然撒塌挖昔压匝'
const zhCollator = new Intl.Collator('zh-Hans-CN', { sensitivity: 'base' })

/** 后台高频多音字首字母映射（优先常用读音，同时支持备选读音匹配） */
const POLYPHONE_INITIALS: Record<string, string[]> = {
  弹: ['t', 'd'],
  调: ['d', 't'],
  重: ['c', 'z'],
  行: ['x', 'h'],
  长: ['c', 'z'],
  查: ['c', 'z'],
  藏: ['c', 'z'],
  参: ['c', 's'],
  传: ['c', 'z'],
  降: ['j', 'x'],
  校: ['x', 'j'],
  解: ['j', 'x']
}

function resolveCharInitials(ch: string): string[] {
  if (/[a-zA-Z0-9]/.test(ch)) {
    return [ch.toLowerCase()]
  }
  if (POLYPHONE_INITIALS[ch]) {
    return POLYPHONE_INITIALS[ch]
  }
  if (ch < '\u4e00' || ch > '\u9fa5') {
    return ['']
  }
  for (let i = PINYIN_BOUNDARIES.length - 1; i >= 0; i--) {
    if (zhCollator.compare(ch, PINYIN_BOUNDARIES[i]) >= 0) {
      return [PINYIN_LETTERS[i].toLowerCase()]
    }
  }
  return ['']
}

/**
 * 提取字符串的拼音首字母串（如「用户管理」→ yhgl，「SQL脚本管理」→ sqljbgl）
 */
export function toPinyinInitials(text: string): string {
  return [...text].map((ch) => resolveCharInitials(ch)[0] || '').join('')
}

/**
 * 展开多音字备选首字母组合（上限 8 组防止极端长文本组合爆炸）
 */
export function toPinyinInitialVariants(text: string): string[] {
  let variants = ['']
  for (const ch of text) {
    const opts = resolveCharInitials(ch)
    if (opts.length === 1) {
      const token = opts[0]
      if (token) variants = variants.map((v) => v + token)
      continue
    }
    const next: string[] = []
    for (const prefix of variants) {
      for (const token of opts) {
        if (next.length < 8) {
          next.push(prefix + token)
        }
      }
    }
    variants = next
  }
  return variants
}

function isOrderedSubsequence(source: string, needle: string): boolean {
  let si = 0
  for (let ni = 0; ni < needle.length; ni++) {
    const found = source.indexOf(needle[ni], si)
    if (found === -1) return false
    si = found + 1
  }
  return true
}

/**
 * 判断候选文本是否命中搜索关键字（支持直连子串、拼音首字母连续子串与有序首字母跳字匹配）
 * 返回匹配权重：0 未命中，1 跳字首字母，2 连续首字母，3 原文子串
 */
export function scoreSearchMatch(text: string, rawQuery: string): number {
  const q = rawQuery.trim().toLowerCase()
  if (!q || !text) return 0
  const lower = text.toLowerCase()
  if (lower.includes(q)) return 3

  // 仅当查询包含字母或数字时启用拼音首字母匹配
  if (!/^[a-z0-9]+$/i.test(q)) return 0
  const variants = toPinyinInitialVariants(text)
  if (variants.some((v) => v.includes(q))) return 2
  if (q.length >= 2 && variants.some((v) => isOrderedSubsequence(v, q))) return 1
  return 0
}
