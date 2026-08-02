import { http } from '../http'

export interface PostRecord {
  id: string
  postCode: string
  postName: string
  sortNo: number
  disabled: boolean
  remark: string
  userCount: number
  createTime: string
}

export interface PostOption {
  id: string
  postCode: string
  postName: string
  disabled: boolean
}

export interface PostSavePayload {
  id?: string
  postCode: string
  postName: string
  sortNo?: number
  disabled?: boolean
  remark?: string
}

export async function fetchPostPage(params: {
  postCode?: string
  postName?: string
  disabled?: boolean
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: PostRecord[] }> {
  const res = await http.get('/sys/post/page', { params })
  return res.data.data
}

export async function fetchPostOptions(): Promise<PostOption[]> {
  const res = await http.get('/sys/post/options')
  return res.data.data
}

export async function savePostApi(payload: PostSavePayload): Promise<PostRecord> {
  const res = await http.post('/sys/post/save', payload)
  return res.data.data
}

export async function updatePostApi(payload: PostSavePayload): Promise<PostRecord> {
  const res = await http.put('/sys/post/update', payload)
  return res.data.data
}

export async function deletePostApi(id: string): Promise<void> {
  await http.delete(`/sys/post/${id}`)
}
