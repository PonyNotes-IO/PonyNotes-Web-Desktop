import request from '@/utils/request'

// 空间列表
export function listWorkspace(query) {
  return request({
    url: '/xmbj/workspace/list',
    method: 'get',
    params: query
  })
}

// 空间详情
export function getWorkspace(workspaceId) {
  return request({
    url: '/xmbj/workspace/' + workspaceId,
    method: 'get'
  })
}

// 空间汇总（未删除口径）
export function getWorkspaceStats() {
  return request({
    url: '/xmbj/workspace/stats',
    method: 'get'
  })
}

// 说明：后台不提供空间的新增/修改/删除。
// af_workspace 是 20+ 张 App 表的 FK 父表（全部 ON DELETE CASCADE），
// 后台误删会连带清空整个空间的文档、成员与分享，且没有二次确认兜底。
// 需要改空间请走 App，或按 DBA 流程执行 SQL。
