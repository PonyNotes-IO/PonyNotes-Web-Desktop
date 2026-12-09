import request from '@/utils/request'

// 查询快速笔记列表
export function listNote(query) {
  return request({
    url: '/xmbj/note/list',
    method: 'get',
    params: query
  })
}

// 查询快速笔记详细（含原始 data JSON）
export function getNote(id) {
  return request({
    url: '/xmbj/note/' + id,
    method: 'get'
  })
}

// 说明：快速笔记正文是 App 端编辑器生成的 data(jsonb)，后台只读。
// 没有新增/修改/删除接口——早期代码生成器留下的写接口对着不存在的 id/content 列，
// 调用必 500，已在本次巡检中移除。
