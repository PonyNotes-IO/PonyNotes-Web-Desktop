import request from '@/utils/request'

// 操作日志（对齐后台原型 #/oplog）
export function listOperLogs(params) {
  return request({
    url: '/xmbj/oplog/list',
    method: 'get',
    params
  })
}

export function getOperLogStats(params) {
  return request({
    url: '/xmbj/oplog/stats',
    method: 'get',
    params
  })
}

export function listModules() {
  return request({
    url: '/xmbj/oplog/modules',
    method: 'get'
  })
}
