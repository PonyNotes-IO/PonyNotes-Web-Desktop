import request from '@/utils/request'

export function listFiles(query) {
  return request({
    url: '/system/qiniu/file/list',
    method: 'get',
    params: query
  })
}

export function getStorageInfo() {
  return request({
    url: '/system/qiniu/storage/info',
    method: 'get'
  })
}

// deleteFile 与 getCapacityTrend 已随后端接口一并移除：
// 前者要求从未建过的 system:qiniu:remove 权限点（非超管恒 403），且能物理删除生产桶对象；
// 后者依赖 qiniu_capacity_history 表，而全站没有任何采集方，接口恒 500。
