import request from '@/utils/request'

// ---------- 会员列表（PG af_user_subscriptions + af_user + af_subscription_plans） ----------
export function listMembers(query) {
  return request({
    url: '/xmbj/member/list',
    method: 'get',
    params: query
  })
}

export function getMemberStats(query) {
  return request({
    url: '/xmbj/member/stats',
    method: 'get',
    params: query
  })
}

// 续费：billingType = monthly / yearly
export function renewMember(id, billingType) {
  return request({
    url: '/xmbj/member/renew',
    method: 'post',
    params: { id, billingType }
  })
}

// 关闭会员
export function cancelMember(id) {
  return request({
    url: '/xmbj/member/cancel',
    method: 'post',
    params: { id }
  })
}

// 手动开通
export function openMember(data) {
  return request({
    url: '/xmbj/member/open',
    method: 'post',
    params: data
  })
}

// ---------- 会员套餐 ----------
export function listPlans(query) {
  return request({
    url: '/xmbj/member/plans',
    method: 'get',
    params: query
  })
}

export function togglePlan(id, isActive) {
  return request({
    url: '/xmbj/member/plans/toggle',
    method: 'post',
    params: { id, isActive }
  })
}

export function savePlan(data) {
  return request({
    url: '/xmbj/member/plans/save',
    method: 'post',
    data
  })
}
