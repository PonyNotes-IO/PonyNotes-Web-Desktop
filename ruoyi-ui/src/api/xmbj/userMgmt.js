import request from '@/utils/request'

// 用户列表（PG af_user + 当前生效订阅）
export function listUsers(query) {
  return request({
    url: '/xmbj/userMgmt/list',
    method: 'get',
    params: query
  })
}

// 用户模块概览
export function getUserStats() {
  return request({
    url: '/xmbj/userMgmt/stats',
    method: 'get'
  })
}

// 登录详情列表（GoTrue auth.audit_log_entries，action=login，IP/UA 由 auth.sessions 配对补齐）
export function listSignIns(query) {
  return request({
    url: '/xmbj/userMgmt/logins',
    method: 'get',
    params: query
  })
}

// 登录详情概览
export function getSignInStats(query) {
  return request({
    url: '/xmbj/userMgmt/loginStats',
    method: 'get',
    params: query
  })
}
