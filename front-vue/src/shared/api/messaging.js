import api from '../../utils/api'

export const getMessageOverview = (config = {}) => api.get('/message/overview', config)

export const getMessageHistory = (params) => api.get('/message/history', { params })

export const sendPrivateMessage = (payload) => api.post('/message/private/send', payload)

export const sendGroupMessage = (groupId, payload) => api.post(`/message/group/${groupId}/send`, payload)

export const markPrivateThreadRead = (peerId) => api.post(`/message/read/${peerId}`)

export const markGroupThreadRead = (groupId) => api.post(`/message/group/${groupId}/read`)
