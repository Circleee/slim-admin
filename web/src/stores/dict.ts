import { defineStore } from 'pinia'
import { reactive } from 'vue'
import { TOKEN_KEY } from '@/api/http'
import { fetchDictByType, type DictDataRecord } from '@/api/system'

export interface DictTreeNode extends DictDataRecord {
  children: DictTreeNode[]
}

/**
 * 将扁平字典项组装为树形结构：
 * - 静态字典通过 id / parentId 关联
 * - 动态表字典的 id 默认等于键值列（dictValue），parentId 为上级关联列值
 * - parentId 为空、'0' 或在当前集合中找不到上级时作为根节点
 */
export function buildDictTree(items: DictDataRecord[]): DictTreeNode[] {
  if (!items || !items.length) return []
  const nodeMap = new Map<string, DictTreeNode>()
  const nodes: DictTreeNode[] = items.map((item) => {
    const node: DictTreeNode = { ...item, children: [] }
    if (item.id) nodeMap.set(item.id, node)
    if (item.dictValue && !nodeMap.has(item.dictValue)) {
      nodeMap.set(item.dictValue, node)
    }
    return node
  })

  const roots: DictTreeNode[] = []
  for (const node of nodes) {
    const pid = (node.parentId || '').trim()
    if (!pid || pid === '0' || pid === node.id || pid === node.dictValue) {
      roots.push(node)
      continue
    }
    const parent = nodeMap.get(pid)
    if (parent && parent !== node) {
      parent.children.push(node)
    } else {
      roots.push(node)
    }
  }
  return roots
}

export const useDictStore = defineStore('dict', () => {
  const map = reactive<Record<string, DictDataRecord[]>>({})
  const inflight = new Map<string, Promise<DictDataRecord[]>>()

  async function loadDict(dictType: string, force = false): Promise<DictDataRecord[]> {
    if (!dictType || !localStorage.getItem(TOKEN_KEY)) return []
    if (!force && map[dictType]) {
      return map[dictType]
    }
    if (!force && inflight.has(dictType)) {
      return inflight.get(dictType)!
    }
    const p = fetchDictByType(dictType)
      .then((items) => {
        map[dictType] = items
        return items
      })
      .finally(() => {
        inflight.delete(dictType)
      })
    inflight.set(dictType, p)
    return p
  }

  function getItems(dictType: string): DictDataRecord[] {
    if (!map[dictType] && !inflight.has(dictType) && localStorage.getItem(TOKEN_KEY)) {
      void loadDict(dictType)
    }
    return map[dictType] || []
  }

  function getTree(dictType: string): DictTreeNode[] {
    return buildDictTree(getItems(dictType))
  }

  function isTreeDict(dictType: string): boolean {
    return getItems(dictType).some((i) => Boolean(i.parentId && i.parentId !== '0'))
  }

  function getItem(dictType: string, value: string | number | undefined | null): DictDataRecord | undefined {
    const val = value === undefined || value === null ? '' : String(value)
    return getItems(dictType).find((i) => i.dictValue === val)
  }

  function getLabel(dictType: string, value: string | number | undefined | null, fallback = '-'): string {
    if (value === undefined || value === null || value === '') return fallback
    const item = getItem(dictType, value)
    return item ? item.dictLabel : String(value)
  }

  function clearCache(dictType?: string) {
    if (dictType) {
      delete map[dictType]
    } else {
      Object.keys(map).forEach((k) => delete map[k])
    }
  }

  return { map, loadDict, getItems, getTree, isTreeDict, getItem, getLabel, clearCache }
})
