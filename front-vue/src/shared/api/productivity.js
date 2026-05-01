import api from '../../utils/api'

const AI_REQUEST_OPTIONS = {
  skipGlobalErrorToast: true,
  timeout: 240000
}

export const getProductivityOverview = () => api.get('/user/profile/productivity-overview')

export const generateLearningPlan = (major, config = {}) => {
  return api.post('/user/profile/learning-plan', { major }, {
    ...AI_REQUEST_OPTIONS,
    ...config
  })
}

export const generateStudyCard = ({ title, content }, config = {}) => {
  return api.post('/user/profile/study-card', { title, content }, {
    ...AI_REQUEST_OPTIONS,
    ...config
  })
}

export const generateQuizBuilder = ({ title, content, questionCount }, config = {}) => {
  return api.post('/user/profile/quiz-builder', { title, content, questionCount }, {
    ...AI_REQUEST_OPTIONS,
    ...config
  })
}

export const generateWeeklyPlanRefine = ({ title, goal, context, dailyMinutes }, config = {}) => {
  return api.post('/user/profile/weekly-plan-refine', { title, goal, context, dailyMinutes }, {
    ...AI_REQUEST_OPTIONS,
    ...config
  })
}
