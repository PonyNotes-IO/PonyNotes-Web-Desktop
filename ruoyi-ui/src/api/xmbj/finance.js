import request from '@/utils/request'

/* ------------------------------ 订单管理 ------------------------------ */

// 订单列表（会员订阅即为业务订单）
export function listOrders(query) {
  return request({
    url: '/xmbj/finance/orders',
    method: 'get',
    params: query
  })
}

// 订单概览
export function getOrderStats(query) {
  return request({
    url: '/xmbj/finance/orders/stats',
    method: 'get',
    params: query
  })
}

// 售后退款：关闭对应订阅
export function refundOrder(id) {
  return request({
    url: '/xmbj/finance/orders/refund',
    method: 'post',
    params: { id }
  })
}

/* ------------------------------ 充值列表 ------------------------------ */

export function listRecharges(query) {
  return request({
    url: '/xmbj/finance/recharges',
    method: 'get',
    params: query
  })
}

export function getRechargeStats(query) {
  return request({
    url: '/xmbj/finance/recharges/stats',
    method: 'get',
    params: query
  })
}

/* ------------------------------ 资金流水 ------------------------------ */

export function listFlows(query) {
  return request({
    url: '/xmbj/finance/flows',
    method: 'get',
    params: query
  })
}

export function getFlowStats(query) {
  return request({
    url: '/xmbj/finance/flows/stats',
    method: 'get',
    params: query
  })
}
