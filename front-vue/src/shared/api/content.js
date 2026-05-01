import api from '../../utils/api'

const SILENT_REQUEST = { skipGlobalErrorToast: true }

export const createContent = (payload) => api.post('/article', payload)

export const getContentDetail = (articleId) => api.get(`/article/${articleId}`)

export const updateContent = (articleId, payload) => api.put(`/article/${articleId}`, payload)

export const deleteContent = (articleId) => api.delete(`/article/${articleId}`, SILENT_REQUEST)

export const runContentAssistant = (payload) => {
  return api.post('/article/assistant', payload, {
    skipGlobalErrorToast: true,
    timeout: 240000
  })
}

export const updateContentSummaryAi = (articleId, summaryAi) => {
  return api.patch(`/article/${articleId}/summary-ai`, { summaryAi })
}

export const getUserContentFeed = (userId, params = {}) => {
  return api.get(`/article/user/${userId}/feed`, { params })
}

export const getCommunityContentFeed = (lastId, limit = 10) => {
  return api.get('/article/feed', {
    params: {
      ...(lastId ? { lastId } : {}),
      limit
    }
  })
}

export const getMyContentList = (page = 1, size = 10, status) => {
  return api.get('/article/my', {
    params: {
      page,
      size,
      ...(status ? { status } : {})
    }
  })
}

export const getFollowingContentFeed = (page = 1, size = 10) => {
  return api.get('/article/following/feed', {
    params: { page, size }
  })
}

export const toggleContentLike = (articleId) => {
  return api.post(`/article/${articleId}/like`, null, SILENT_REQUEST)
}

export const toggleContentCollect = (articleId) => {
  return api.post(`/article/${articleId}/collect`, null, SILENT_REQUEST)
}

export const shareContent = (articleId, channel = 'copylink') => {
  return api.post(`/article/${articleId}/share`, null, {
    ...SILENT_REQUEST,
    params: { channel }
  })
}

export const checkBatchContentStatus = (articleIds = []) => {
  return api.post('/article/batch-status', articleIds, SILENT_REQUEST)
}

export const recordContentView = (articleId, durationMs = 0) => {
  return api.post(`/article/${articleId}/view`, null, {
    ...SILENT_REQUEST,
    params: { durationMs }
  })
}

export const recordContentViewKeepalive = (articleId, durationMs = 0) => {
  if (typeof window === 'undefined' || !articleId) {
    return Promise.resolve(null)
  }

  const token = window.localStorage.getItem('token')
  const baseURL = String(api.defaults.baseURL || '').replace(/\/$/, '')
  const requestUrl = `${baseURL}/article/${articleId}/view?durationMs=${encodeURIComponent(durationMs)}`

  return fetch(requestUrl, {
    method: 'POST',
    keepalive: true,
    headers: token ? { Authorization: `Bearer ${token}` } : {}
  }).catch(() => null)
}
