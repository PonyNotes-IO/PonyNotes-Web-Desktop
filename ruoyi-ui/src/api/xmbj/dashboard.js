// 首页看板：经营概览 + 活跃趋势 + 待办提醒
import request from '@/utils/request'

export function getDashboardOverview(days) {
  return request({
    url: '/xmbj/dashboard/overview',
    method: 'get',
    params: { days: days || 14 }
  })
}
