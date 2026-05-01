import api from '../../utils/api'

const UPLOAD_TIMEOUT_MS = 120000

export const uploadImageAsset = (file, scene = 'article') => {
  const formData = new FormData()
  formData.append('file', file)

  return api.post('/upload/image', formData, {
    params: { scene },
    timeout: UPLOAD_TIMEOUT_MS,
    headers: {
      'Content-Type': 'multipart/form-data'
    }
  })
}

export const uploadVideoAsset = (file) => {
  const formData = new FormData()
  formData.append('file', file)

  return api.post('/upload/video', formData, {
    params: { scene: 'video' },
    timeout: UPLOAD_TIMEOUT_MS,
    headers: {
      'Content-Type': 'multipart/form-data'
    }
  })
}

export const uploadAvatarImage = (file) => uploadImageAsset(file, 'avatar')
export const uploadArticleImage = (file) => uploadImageAsset(file, 'article')
export const uploadCoverImage = (file) => uploadImageAsset(file, 'cover')
