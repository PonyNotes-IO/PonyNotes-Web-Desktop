import request from '@/utils/request'

/* ------------------------------ 管理员 ------------------------------ */

// 管理员列表
export function listAdmins(query) {
  return request({
    url: '/xmbj/auth/admins',
    method: 'get',
    params: query
  })
}

// 管理员概览
export function getAdminStats(query) {
  return request({
    url: '/xmbj/auth/admins/stats',
    method: 'get',
    params: query
  })
}

// 分配角色
export function assignRoles(data) {
  return request({
    url: '/xmbj/auth/admins/assign',
    method: 'post',
    data
  })
}

// 启用 / 停用
export function updateAdminStatus(userId, status) {
  return request({
    url: '/xmbj/auth/admins/status',
    method: 'post',
    params: { userId, status }
  })
}

// 新增管理员
export function createAdmin(data) {
  return request({
    url: '/xmbj/auth/admins/create',
    method: 'post',
    data
  })
}

/* ------------------------------ 角色权限 ------------------------------ */

export function listRoles(query) {
  return request({
    url: '/xmbj/auth/roles',
    method: 'get',
    params: query
  })
}

export function getRoleStats() {
  return request({
    url: '/xmbj/auth/roles/stats',
    method: 'get'
  })
}

// 权限树（含该角色已勾选的菜单 id）
export function getRoleMenuTree(roleId) {
  return request({
    url: '/xmbj/auth/roles/menuTree',
    method: 'get',
    params: { roleId }
  })
}

// 保存角色权限
export function saveRoleMenus(roleId, menuIds) {
  return request({
    url: '/xmbj/auth/roles/' + roleId + '/menus',
    method: 'post',
    data: { menuIds }
  })
}

// 角色成员
export function getRoleMembers(roleId) {
  return request({
    url: '/xmbj/auth/roles/' + roleId + '/members',
    method: 'get'
  })
}

// 新建角色
export function createRole(data) {
  return request({
    url: '/xmbj/auth/roles/create',
    method: 'post',
    data
  })
}

// 角色启停
export function updateRoleStatus(roleId, status) {
  return request({
    url: '/xmbj/auth/roles/' + roleId + '/status',
    method: 'post',
    params: { status }
  })
}
