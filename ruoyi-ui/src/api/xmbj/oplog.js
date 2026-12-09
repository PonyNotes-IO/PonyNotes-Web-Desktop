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

// 单条明细：审计追溯要看完整入参 / 返回 / 错误信息
export function getOperLogDetail(operId) {
  return request({
    url: '/xmbj/oplog/' + operId,
    method: 'get'
  })
}
