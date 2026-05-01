import api from '../../utils/api'

export const analyzeEmotion = (payload) => api.post('/emotion/analyze', payload, {
  timeout: 150000
})

export const getMyEmotionRecords = () => api.get('/emotion/my-records')
