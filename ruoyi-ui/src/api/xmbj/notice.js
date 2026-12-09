import request from '@/utils/request'

// 系统通知（对齐后台原型 #/notices）
export function listNotices(params) {
  return request({
    url: '/xmbj/notice/list',
    method: 'get',
    params
  })
}

export function getNoticeStats(params) {
  return request({
    url: '/xmbj/notice/stats',
    method: 'get',
    params
  })
}

export function getNotice(noticeId) {
  return request({
    url: '/xmbj/notice/' + noticeId,
    method: 'get'
  })
}

export function saveNotice(data) {
  return request({
    url: data.noticeId ? '/xmbj/notice/update' : '/xmbj/notice/save',
    method: 'post',
    data
  })
}

export function publishNotice(noticeId) {
  return request({
    url: '/xmbj/notice/publish/' + noticeId,
    method: 'post'
  })
}

export function offlineNotice(noticeId) {
  return request({
    url: '/xmbj/notice/offline/' + noticeId,
    method: 'post'
  })
}

export function delNotice(noticeId) {
  return request({
    url: '/xmbj/notice/' + noticeId,
    method: 'delete'
  })
}
