import { normalizeMediaAssetUrl } from '../../../utils/mediaAssets.js'

const DEFAULT_USER = {
  id: null,
  nickname: '智学体验官',
  avatar: '',
  headline: '专注 AI 学习、创作与社区协作',
  badge: '智学探索者',
  level: 'LV.5',
  role: 'USER'
}

const isClient = () => typeof window !== 'undefined'

export const normalizeUserProfile = (source = {}) => {
  const role = String(source.role || source.userRole || DEFAULT_USER.role).toUpperCase()
  const nickname =
    source.nickname ||
    source.username ||
    source.name ||
    source.account ||
    DEFAULT_USER.nickname

  return {
    id: source.id ?? source.userId ?? DEFAULT_USER.id,
    nickname,
    avatar: normalizeMediaAssetUrl(source.avatar || source.avatarUrl || source.photo || DEFAULT_USER.avatar),
    headline:
      source.headline ||
      source.bio ||
      source.signature ||
      source.description ||
      DEFAULT_USER.headline,
    badge:
      source.badge ||
      (role === 'ADMIN' ? '社区管理者' : DEFAULT_USER.badge),
    level: source.level || source.userLevel || DEFAULT_USER.level,
    role
  }
}

export const readStoredUser = () => {
  if (!isClient()) {
    return { ...DEFAULT_USER }
  }

  try {
    const raw = window.localStorage.getItem('user')
    if (!raw) {
      return { ...DEFAULT_USER }
    }

    return normalizeUserProfile(JSON.parse(raw))
  } catch {
    return { ...DEFAULT_USER }
  }
}

export const hasToken = () => {
  if (!isClient()) {
    return false
  }

  return Boolean(window.localStorage.getItem('token'))
}

export const storeUserProfile = (source = {}) => {
  const nextUser = normalizeUserProfile({
    ...readStoredUser(),
    ...source
  })

  if (isClient()) {
    window.localStorage.setItem('user', JSON.stringify(nextUser))
    window.dispatchEvent(new Event('user-login'))
  }

  return nextUser
}

export const persistAuthSession = ({ token, user = {}, fallbackNickname = '' }) => {
  if (isClient() && token) {
    window.localStorage.setItem('token', token)
  }

  return storeUserProfile({
    ...user,
    nickname: user.nickname || fallbackNickname || user.username
  })
}

export const clearAuthSession = () => {
  if (!isClient()) {
    return
  }

  window.localStorage.removeItem('token')
  window.localStorage.removeItem('user')
  window.dispatchEvent(new Event('user-login'))
}

export const getAvatarFallback = (user = {}) => {
  const profile = normalizeUserProfile(user)
  const label = String(profile.nickname || '').trim()
  return label ? label.slice(0, 1).toUpperCase() : '智'
}
