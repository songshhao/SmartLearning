import api from '../utils/api'

// 获取游客可访问的站点公开设置。
export const getPublicSystemSettings = () => api.get('/system/public-settings')
