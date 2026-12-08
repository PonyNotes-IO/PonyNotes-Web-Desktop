import request, { download } from '@/utils/request'

// 共享链接列表（af_published_collab）
export function listShares(query) {
  return request({
    url: '/xmbj/share/list',
    method: 'get',
    params: query
  })
}

// 共享链接统计（与列表同一套筛选）
export function getShareStats(query) {
  return request({
    url: '/xmbj/share/stats',
    method: 'get',
    params: query
  })
}

// 单条分享详情（元信息，正文为 Yjs 二进制不含在内）
export function getShareDetail(workspaceId, viewId) {
  return request({
    url: '/xmbj/share/detail',
    method: 'get',
    params: { workspaceId, viewId }
  })
}

// 下载分享内容原文
export function downloadShareContent(workspaceId, viewId, fileName) {
  return download(
    '/xmbj/share/content',
    { workspaceId, viewId },
    (fileName || 'share') + '.bin'
  )
}

// 撤回单条
export function revokeShare(workspaceId, viewId) {
  return request({
    url: '/xmbj/share/revoke',
    method: 'post',
    params: { workspaceId, viewId }
  })
}

// 批量撤回
export function batchRevokeShare(items) {
  return request({
    url: '/xmbj/share/batchRevoke',
    method: 'post',
    data: items
  })
}

// 新建分享
export function createShare(query) {
  return request({
    url: '/xmbj/share/create',
    method: 'post',
    params: query
  })
}

// 撤回记录列表
export function listRevocations(query) {
  return request({
    url: '/xmbj/share/revocations',
    method: 'get',
    params: query
  })
}

// 撤回记录统计
export function getRevokeStats() {
  return request({
    url: '/xmbj/share/revokeStats',
    method: 'get'
  })
}

// 新建分享下拉选项（工作区 / 分享人）
export function getShareOptions() {
  return request({
    url: '/xmbj/share/options',
    method: 'get'
  })
}
