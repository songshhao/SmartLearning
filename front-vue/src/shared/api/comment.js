import api from '../../utils/api'

const SILENT_REQUEST = { skipGlobalErrorToast: true }

export const getContentComments = (articleId, page = 1, size = 20, parentId = '') => {
  const params = {
    articleId,
    page,
    size
  }

  if (parentId !== '' && parentId !== null && parentId !== undefined) {
    params.parentId = parentId
  }

  return api.get('/comment/list', { params })
}

export const createContentComment = (payload) => {
  return api.post('/comment', payload, SILENT_REQUEST)
}

export const likeContentComment = (commentId) => {
  return api.post(`/comment/${commentId}/like`, null, SILENT_REQUEST)
}

export const unlikeContentComment = (commentId) => {
  return api.delete(`/comment/${commentId}/like`, SILENT_REQUEST)
}

export const deleteContentComment = (commentId) => {
  return api.delete(`/comment/${commentId}`, SILENT_REQUEST)
}
