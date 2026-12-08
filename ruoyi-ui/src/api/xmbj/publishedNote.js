import request from '@/utils/request'

// 查询发布笔记列表
export function listPublishedNote(query) {
  return request({
    url: '/xmbj/publishedNote/list',
    method: 'get',
    params: query
  })
}

// 查询发布笔记详情（含提取出的正文）
export function getPublishedNote(workspaceId, viewId) {
  return request({
    url: '/xmbj/publishedNote/detail',
    method: 'get',
    params: { workspaceId, viewId }
  })
}

// 审核单条
export function auditPublishedNote(data) {
  return request({
    url: '/xmbj/publishedNote/audit',
    method: 'post',
    data: data
  })
}

// 批量审核
export function auditPublishedNoteBatch(data) {
  return request({
    url: '/xmbj/publishedNote/auditBatch',
    method: 'post',
    data: data
  })
}

// 下架
export function offlinePublishedNote(data) {
  return request({
    url: '/xmbj/publishedNote/offline',
    method: 'post',
    data: data
  })
}

// 恢复上架
export function restorePublishedNote(data) {
  return request({
    url: '/xmbj/publishedNote/restore',
    method: 'post',
    data: data
  })
}

// 审核总览：KPI 计数 + 近 N 天审核量趋势
export function getPublishedNoteOverview(days) {
  return request({
    url: '/xmbj/publishedNote/overview',
    method: 'get',
    params: { days: days || 14 }
  })
}
