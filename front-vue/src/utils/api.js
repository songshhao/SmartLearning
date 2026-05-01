/**
 * 文件说明：Axios 请求封装，统一注入 Token、处理错误并规范响应格式。
 */

import axios from 'axios'
import { addToast } from '../composables/useToast'

const MSG = {
  requestFailed: '请求失败，请稍后重试',
  unauthorized: '登录状态已过期，请重新登录',
  forbidden: '拒绝访问：您没有权限',
  banned: '你的账号已被封禁！',
  notFound: '接口不存在（404）',
  timeout: '请求超时，请稍后重试',
  network: '网络异常，请检查后端是否启动'
}

const BANNED_HINTS = [
  '封禁',
  '仅支持浏览',
  '无法发送消息',
  '抱歉，您的账号已被',
  'chat_banned',
  'banned'
]

const isBanned403Message = (message) => {
  const text = String(message || '').toLowerCase()
  if (!text) return false
  return BANNED_HINTS.some((hint) => text.includes(String(hint).toLowerCase()))
}

const normalizeBaseURL = (raw) => {
  const value = String(raw || '').trim()
  if (!value) return ''

  if (/^https?:\/\//i.test(value)) {
    return value.replace(/\/+$/, '')
  }

  const normalizedPath = value.replace(/^\/+/, '').replace(/\/+$/, '')
  return `/${normalizedPath}`
}

const resolveBaseURL = () => {
  const fromEnv = normalizeBaseURL(import.meta.env.VITE_API_BASE_URL)
  if (fromEnv) return fromEnv
  return '/api'
}

const api = axios.create({
  baseURL: resolveBaseURL(),
  timeout: 10000,
  headers: {
    'Content-Type': 'application/json'
  }
})

api.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem('token')
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  },
  (error) => Promise.reject(error)
)

api.interceptors.response.use(
  (response) => {
    const res = response.data
    if (res?.code === 200 || res?.code === undefined) {
      return res?.data !== undefined ? res.data : res
    }
    return Promise.reject(new Error(res?.message || MSG.requestFailed))
  },
  (error) => {
    let errMsg = MSG.requestFailed
    const skipGlobalErrorToast = error?.config?.skipGlobalErrorToast === true

    if (error.response) {
      const status = error.response.status
      const serverMsg = error.response.data?.message

      if (status === 401) {
        errMsg = serverMsg || MSG.unauthorized
        if (!skipGlobalErrorToast) {
          addToast(errMsg, 'warning')
        }
        localStorage.removeItem('token')
        localStorage.removeItem('user')
      } else if (status === 403) {
        const isBanned = isBanned403Message(serverMsg)
        errMsg = isBanned ? MSG.banned : (serverMsg || MSG.forbidden)
        if (!skipGlobalErrorToast) {
          addToast(errMsg, isBanned ? 'error' : 'warning')
        }
      } else if (status === 404) {
        errMsg = serverMsg || MSG.notFound
      } else if (serverMsg) {
        errMsg = serverMsg
      }
    } else if (error.code === 'ECONNABORTED' || String(error.message || '').toLowerCase().includes('timeout')) {
      errMsg = MSG.timeout
    } else {
      errMsg = MSG.network
    }

    return Promise.reject(new Error(errMsg))
  }
)

export default api
