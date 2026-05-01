/**
 * 文件说明：热门讨论组合式函数，负责拉取与缓存每日热议数据。
 */

import { ref } from 'vue'
import { getDailyNews } from '../shared/api/dailyNews'

const HOT_DISCUSSION_LIMIT = 3
const CACHE_DURATION_MS = 5 * 60 * 1000

// 把每日资讯接口数据转换成热议卡片所需结构。
const buildApiHotDiscussions = (newsList, newsDate) => {
  return (newsList || [])
    .map((item) => (typeof item === 'string' ? item.trim() : ''))
    .filter(Boolean)
    .slice(0, HOT_DISCUSSION_LIMIT)
    .map((title, index) => ({
      id: `news-${index}`,
      newsIndex: index,
      title,
      meta: `第 ${index + 1} 条 · ${newsDate || '每日更新'}`
    }))
}

const hotDiscussions = ref([])
const hotDiscussionLoading = ref(false)
const hotDiscussionError = ref('')
const hotDiscussionTip = ref('')
const hotDiscussionDate = ref('')

let pendingPromise = null
let lastUpdatedAt = 0

// 拉取并缓存每日热议数据，避免短时间重复请求。
const fetchDailyHotDiscussions = async ({ force = false } = {}) => {
  const now = Date.now()
  if (!force && hotDiscussions.value.length > 0 && now - lastUpdatedAt < CACHE_DURATION_MS) {
    return hotDiscussions.value
  }

  if (pendingPromise) {
    return pendingPromise
  }

  hotDiscussionLoading.value = true
  hotDiscussionError.value = ''

  pendingPromise = (async () => {
    try {
      const controller = new AbortController()
      const timeoutId = setTimeout(() => controller.abort(), 10000)
      let data

      try {
        data = await getDailyNews({ signal: controller.signal })
      } finally {
        clearTimeout(timeoutId)
      }

      const items = buildApiHotDiscussions(data.news, data.date || '')
      if (items.length === 0) {
        throw new Error('Daily news is empty')
      }

      hotDiscussions.value = items
      hotDiscussionDate.value = data.date || ''
      hotDiscussionTip.value = data.tip || ''
      lastUpdatedAt = Date.now()
      return hotDiscussions.value
    } catch (error) {
      console.error('Failed to fetch daily hot discussions', error)
      hotDiscussionError.value = '今日热议加载失败，请稍后重试'
      hotDiscussions.value = []
      hotDiscussionDate.value = ''
      hotDiscussionTip.value = ''
      return hotDiscussions.value
    } finally {
      hotDiscussionLoading.value = false
      pendingPromise = null
    }
  })()

  return pendingPromise
}

// 暴露每日热议状态与拉取方法。
export const useDailyHotDiscussions = () => {
  return {
    hotDiscussions,
    hotDiscussionLoading,
    hotDiscussionError,
    hotDiscussionTip,
    hotDiscussionDate,
    fetchDailyHotDiscussions,
    ensureDailyHotDiscussions: () => fetchDailyHotDiscussions({ force: false })
  }
}
