/**
 * 文件说明：通知相关 API 封装，统一调用后端接口。
 */

import api from '../utils/api'

// 获取通知未读数量。
export const getNotificationUnreadCount = (config = {}) => {
  return api.get('/notification/unread-count', config)
}

// 获取通知列表，支持分类、状态和富文本模式筛选。
export const getNotificationList = (
  { page = 1, size = 20, rich = true, type = 'all', status = 'all' } = {},
  config = {}
) => {
  return api.get('/notification/list', {
    ...config,
    params: {
      page,
      size,
      rich,
      type,
      status,
      ...(config.params || {})
    }
  })
}

// 将单条通知标记为已读。
export const markNotificationRead = (id) => {
  return api.post(`/notification/${id}/read`)
}

// 将全部通知标记为已读。
export const markAllNotificationsRead = () => {
  return api.post('/notification/read-all')
}

// 删除单条通知。
export const deleteNotification = (id) => api.delete(`/notification/${id}`)

// 批量标记多条通知为已读。
export const markNotificationsReadBatch = (ids) => {
  return api.post('/notification/read-batch', ids)
}
