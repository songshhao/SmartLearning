/**
 * 文件说明：管理员相关 API 封装，统一调用后端接口。
 */

import api from '../utils/api'

// 获取后台仪表盘概览数据。
export const getAdminDashboard = () => api.get('/admin/dashboard')

// 获取后台文章审核列表。
export const getAdminArticleList = (params = {}) => {
  return api.get('/admin/article/list', { params })
}



// 获取后台文章详情。
export const getAdminArticleDetail = (id) => {
  return api.get('/admin/article/' + id)
}

// 审核单篇文章。
export const reviewAdminArticle = (id, approve, reason = '') => {
  const params = { approve: !!approve }
  if (reason && reason.trim()) {
    params.reason = reason.trim()
  }
  return api.post(`/admin/article/${id}/review`, null, { params })
}

// 删除后台指定文章。
export const deleteAdminArticle = (id) => api.delete(`/admin/article/${id}`)

// 批量审核文章。
export const batchReviewAdminArticle = (articleIds = [], approve = true, reason = '') => {
  return api.post('/admin/article/batch/review', {
    articleIds,
    approve: !!approve,
    reason: reason || ''
  })
}

// 批量删除文章。
export const batchDeleteAdminArticle = (articleIds = []) => {
  return api.post('/admin/article/batch/delete', { articleIds })
}

// 获取后台用户列表。
export const getAdminUserList = (params = {}) => {
  return api.get('/admin/user/list', { params })
}

// 获取后台活跃用户列表。
export const getAdminActiveUserList = (params = {}) => {
  return api.get('/admin/user/list/active', { params })
}

// 封禁指定用户。
export const banAdminUser = (id, reason = '') => {
  const params = {}
  if (reason && reason.trim()) {
    params.reason = reason.trim()
  }
  return api.post(`/admin/user/${id}/ban`, null, { params })
}
// 解除指定用户封禁。
export const unbanAdminUser = (id, reason = '') => {
  const params = {}
  if (reason && reason.trim()) {
    params.reason = reason.trim()
  }
  return api.post(`/admin/user/${id}/unban`, null, { params })
}

// 重置指定用户密码。
export const resetAdminUserPassword = (id) => {
  return api.post(`/admin/user/${id}/reset-password`)
}

// 批量更新用户状态。
export const batchUpdateAdminUserStatus = (userIds = [], status = 1, reason = '') => {
  return api.post('/admin/user/batch/status', { userIds, status, reason: reason || '' })
}
// 获取后台用户详情。
export const getAdminUserDetail = (id) => api.get(`/admin/user/${id}`)

// 更新后台用户资料。
export const updateAdminUser = (id, payload = {}) => {
  return api.put(`/admin/user/${id}`, payload)
}

// 获取后台标签列表。
export const getAdminTagList = (params = {}) => {
  return api.get('/admin/tag/list', { params })
}

// 创建标签。
export const createAdminTag = (name) => {
  return api.post('/admin/tag', null, { params: { name } })
}

// 重命名标签。
export const renameAdminTag = (id, name) => {
  return api.put(`/admin/tag/${id}`, null, { params: { name } })
}

// 删除标签。
export const deleteAdminTag = (id) => {
  return api.delete(`/admin/tag/${id}`)
}

// 获取后台趋势统计。
export const getAdminTrend = (days = 7) => {
  return api.get('/admin/statistics/trend', { params: { days } })
}

// 获取全局 AI 配置。
export const getAdminAiConfig = () => api.get('/admin/ai/config')

// 更新全局 AI 配置。
export const updateAdminAiConfig = (payload = {}) => api.put('/admin/ai/config', payload)

// 测试全局 AI 配置。
export const testAdminAiConfig = (payload = {}) => api.post('/admin/ai/config/test', payload)

// 获取系统设置。
export const getAdminSystemSettings = () => api.get('/admin/system/settings')

// 获取系统日志。
export const getAdminSystemLogs = () => api.get('/admin/system/logs')

// 更新系统设置。
export const updateAdminSystemSettings = (payload = {}) => {
  return api.put('/admin/system/settings', payload)
}
