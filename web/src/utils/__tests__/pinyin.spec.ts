import { describe, expect, it } from 'vitest'
import { scoreSearchMatch, toPinyinInitials, toPinyinInitialVariants } from '../pinyin'

describe('pinyin search utilities', () => {
  it('extracts standard Chinese and alphanumeric initials', () => {
    expect(toPinyinInitials('用户管理')).toBe('yhgl')
    expect(toPinyinInitials('岗位管理')).toBe('gwgl')
    expect(toPinyinInitials('SQL脚本管理')).toBe('sqljbgl')
  })

  it('expands polyphone initial variants', () => {
    const popupVariants = toPinyinInitialVariants('弹窗')
    expect(popupVariants).toContain('tc')
    expect(popupVariants).toContain('dc')

    const paramVariants = toPinyinInitialVariants('参数配置')
    expect(paramVariants).toContain('cspz')
    expect(paramVariants).toContain('sspz')
  })

  it('ranks direct substring > continuous initials > subsequence > miss', () => {
    expect(scoreSearchMatch('用户管理', '用户')).toBe(3)
    expect(scoreSearchMatch('用户管理', 'yhgl')).toBe(2)
    expect(scoreSearchMatch('用户管理', 'yg')).toBe(1)
    expect(scoreSearchMatch('用户管理', 'zzz')).toBe(0)
    expect(scoreSearchMatch('用户管理', '   ')).toBe(0)
    expect(scoreSearchMatch('参数配置', 'ss')).toBe(2)
  })
})
