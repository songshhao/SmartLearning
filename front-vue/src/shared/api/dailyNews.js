const DAILY_NEWS_API_URL = 'https://60s.viki.moe/v2/60s'

const normalizeNewsList = (news) => {
  if (!Array.isArray(news)) {
    return []
  }

  return news
    .map((item) => (typeof item === 'string' ? item.trim() : ''))
    .filter(Boolean)
}

export const getDailyNews = async ({ signal } = {}) => {
  const response = await fetch(DAILY_NEWS_API_URL, { signal })
  if (!response.ok) {
    throw new Error(`HTTP ${response.status}`)
  }

  const payload = await response.json()
  const data = payload?.data || {}

  return {
    date: data?.date || '',
    news: normalizeNewsList(data?.news),
    tip: data?.tip || '',
    link: data?.link || '',
    image: data?.image || '',
    cover: data?.cover || '',
    dayOfWeek: data?.day_of_week || '',
    lunarDate: data?.lunar_date || ''
  }
}
