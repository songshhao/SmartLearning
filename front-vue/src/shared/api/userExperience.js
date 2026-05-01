import api from '../../utils/api'

export const getHomeOverview = () => api.get('/user/home/overview')

export const getMySpace = () => api.get('/user/me/space')

export const getMySpaceContent = (tab, page = 1, size = 6) =>
  api.get('/user/me/space-content', { params: { tab, page, size } })

export const getProfileSettingsOverview = () => api.get('/user/me/settings-overview')

export const getUserShowcase = (userId) => api.get(`/user/${userId}/showcase`)
