<script setup>
import { computed, nextTick, onActivated, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { useToast } from '../../../composables/useToast'
import { useAuth } from '../../../composables/useAuth'
import { useDailyHotDiscussions } from '../../../composables/useDailyHotDiscussions'
import { checkBatchContentStatus, getCommunityContentFeed, toggleContentLike } from '../../../shared/api/content'
import { getHomeOverview } from '../../../shared/api/userExperience'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppStateBlock from '../../../shared/components/AppStateBlock.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'
import AppUserAvatar from '../../../shared/components/AppUserAvatar.vue'
import { normalizeMediaAssetUrl } from '../../../utils/mediaAssets'
import CommunityArticleCard from './components/CommunityArticleCard.vue'
import { getAvatarFallback, hasToken, readStoredUser } from '../shared/session'

const createEmptyHomeOverview = () => ({
  hero: {
    eyebrow: 'AI 协作社区',
    title: '围绕学习、创作与协作的社区首页',
    description: '这里会展示真实的社区推荐内容、聚合话题与创作入口。',
    primaryAction: { label: '立即发布视频', to: '/creator/video' },
    secondaryAction: { label: '查看学习小组', to: '/groups' },
    metrics: []
  },
  feed: [],
  spotlight: {
    title: '',
    description: '',
    primaryAction: { label: '查看详情', to: '/' },
    secondaryAction: { label: '返回首页', to: '/' },
    items: []
  }
})

const FEED_PAGE_SIZE = 10
const FEED_LOAD_OFFSET = 220
const protectedEntryPrefixes = [
  '/creator',
  '/groups',
  '/me',
  '/messages',
  '/follow',
  '/emotion',
  '/ai-tools',
  '/settings'
]

const user = computed(() => readStoredUser())
const isAuthenticated = computed(() => hasToken())
const { success, warning } = useToast()
const { requireAuthForAction, handleAuthError } = useAuth()
const loading = ref(true)
const loadFailed = ref(false)
const feedLoadFailed = ref(false)
const feedItems = ref([])
const feedLastId = ref(null)
const feedHasMore = ref(false)
const feedLoadingMore = ref(false)
const likePendingMap = ref({})
const pageData = ref(createEmptyHomeOverview())
const contentLoadAnchor = ref(null)
const {
  hotDiscussions,
  ensureDailyHotDiscussions,
  hotDiscussionError,
  hotDiscussionLoading,
  hotDiscussionDate,
} = useDailyHotDiscussions()

const normalizeAction = (action = {}, fallbackLabel, fallbackTo) => ({
  label: String(action?.label || fallbackLabel || '').trim() || '查看详情',
  to: String(action?.to || fallbackTo || '/').trim() || '/'
})

const resolveEntryTarget = (target) => {
  const nextTarget = String(target || '/').trim() || '/'
  if (isAuthenticated.value) {
    return nextTarget
  }

  const requiresAuth = protectedEntryPrefixes.some((prefix) => nextTarget === prefix || nextTarget.startsWith(`${prefix}/`))
  return requiresAuth ? '/login' : nextTarget
}

const extractStatValue = (item = {}, keyword = '') => {
  if (keyword === '点赞' && item.likes !== undefined) {
    return String(item.likes)
  }
  if (keyword === '评论' && item.comments !== undefined) {
    return String(item.comments)
  }
  if (keyword === '点赞' && item.likeCount !== undefined) {
    return String(item.likeCount)
  }
  if (keyword === '评论' && item.commentCount !== undefined) {
    return String(item.commentCount)
  }

  const stats = Array.isArray(item.stats) ? item.stats : []
  const matched = stats.find((stat) => String(stat || '').includes(keyword))
  if (!matched) {
    return '0'
  }

  return String(matched).replace(keyword, '').trim() || '0'
}

const normalizeCount = (value) => {
  const raw = String(value ?? '').trim().toLowerCase()
  if (!raw) {
    return 0
  }

  const numericValue = Number(raw)
  if (Number.isFinite(numericValue)) {
    return numericValue
  }

  const compactMatch = raw.match(/^(\d+(?:\.\d+)?)([wk])$/)
  if (!compactMatch) {
    return 0
  }

  const compactValue = Number(compactMatch[1])
  const multiplier = compactMatch[2] === 'w' ? 10000 : 1000
  return Math.round(compactValue * multiplier)
}

const formatCompactCount = (value) => {
  const nextValue = normalizeCount(value)
  if (nextValue >= 10000) {
    return `${(nextValue / 10000).toFixed(1)}w`
  }
  if (nextValue >= 1000) {
    return `${(nextValue / 1000).toFixed(1)}k`
  }
  return String(nextValue)
}

const resolveItemAccent = (item = {}) => {
  const rawAccent = String(item?.accent || item?.tone || '').trim()
  if (rawAccent) {
    return rawAccent
  }

  const rawType = String(item?.contentType || item?.mediaType || '').trim().toLowerCase()
  if (rawType === 'video') {
    return 'orange'
  }
  if (rawType === 'ai_article' || rawType === 'tool') {
    return 'cyan'
  }
  return 'primary'
}

const resolveItemBadge = (item = {}) => {
  const rawBadge = String(item?.badge || item?.category || '').trim()
  if (rawBadge) {
    return rawBadge
  }

  const rawType = String(item?.contentType || item?.mediaType || '').trim().toLowerCase()
  if (rawType === 'video') {
    return '视频创作'
  }
  if (rawType === 'ai_article' || rawType === 'tool') {
    return 'AI 写作'
  }
  return '深度解析'
}

const normalizeFeedItem = (item = {}) => {
  const likeCount = normalizeCount(item.likeCount ?? extractStatValue(item, '点赞'))
  const commentCount = normalizeCount(item.commentCount ?? extractStatValue(item, '评论'))

  return {
    id: item.id ?? item.articleId ?? null,
    articleId: item.articleId ?? item.id ?? null,
    authorId: item.authorId ?? item.userId ?? null,
    contentType: item.contentType || item.mediaType || '',
    mediaType: item.mediaType || item.contentType || '',
    mediaUrl: normalizeMediaAssetUrl(item.mediaUrl || item.videoUrl || ''),
    videoUrl: normalizeMediaAssetUrl(item.videoUrl || item.mediaUrl || ''),
    title: item.title || '未命名内容',
    author: item.author || item.authorName || '智学创作者',
    authorAvatar: item.authorAvatar || item.avatar || '',
    time: item.time || item.timeLabel || '刚刚更新',
    summary: item.summary || item.description || item.excerpt || '这条内容暂时还没有摘要。',
    coverUrl: normalizeMediaAssetUrl(item.coverUrl || item.cover || ''),
    likeCount,
    commentCount,
    likes: formatCompactCount(likeCount),
    comments: commentCount,
    isLiked: item.isLiked === true,
    badge: resolveItemBadge(item),
    accent: resolveItemAccent(item),
    to: item.to || ''
  }
}

const normalizeSpotlightItem = (item = {}, index = 0) => ({
  key: item.key || `spotlight-item-${index}`,
  title: String(item.title || '最新社区内容'),
  description: String(item.description || item.summary || '这条内容会展示来自真实聚合接口的摘要信息。'),
  accent: String(item.accent || item.tone || 'primary'),
  to: String(item.to || '')
})

const spotlightItemClass = (accent) => {
  const accentMap = {
    primary: 'border-blue-100 bg-blue-50/70',
    orange: 'border-orange-100 bg-orange-50/70',
    cyan: 'border-cyan-100 bg-cyan-50/70'
  }

  return accentMap[String(accent || '').trim()] || accentMap.primary
}

const normalizeHomePayload = (payload = {}) => {
  const nextData = createEmptyHomeOverview()
  const feed = Array.isArray(payload.feed)
    ? payload.feed
    : Array.isArray(payload.recommendedContents)
      ? payload.recommendedContents
      : []

  return {
    hero: {
      eyebrow: String(payload?.hero?.eyebrow || nextData.hero.eyebrow),
      title: String(payload?.hero?.title || nextData.hero.title),
      description: String(payload?.hero?.description || nextData.hero.description),
      primaryAction: normalizeAction(
        payload?.hero?.primaryAction,
        nextData.hero.primaryAction.label,
        nextData.hero.primaryAction.to
      ),
      secondaryAction: normalizeAction(
        payload?.hero?.secondaryAction,
        nextData.hero.secondaryAction.label,
        nextData.hero.secondaryAction.to
      ),
      metrics: Array.isArray(payload?.hero?.metrics) ? payload.hero.metrics : []
    },
    feed: feed.map((item) => normalizeFeedItem(item)),
    spotlight: {
      title: String(payload?.spotlight?.title || ''),
      description: String(payload?.spotlight?.description || ''),
      primaryAction: normalizeAction(payload?.spotlight?.primaryAction, '查看详情', '/'),
      secondaryAction: normalizeAction(payload?.spotlight?.secondaryAction, '返回首页', '/'),
      items: Array.isArray(payload?.spotlight?.items)
        ? payload.spotlight.items.map((item, index) => normalizeSpotlightItem(item, index))
        : []
    }
  }
}

const resolveArticleLink = (item, index) => {
  if (item?.to) {
    return item.to
  }

  const articleId = item?.id ?? item?.articleId
  if (articleId !== null && articleId !== undefined && articleId !== '') {
    return `/article/${articleId}`
  }

  return `/article/${index + 1}`
}

const spotlightItems = computed(() => {
  if (pageData.value.spotlight.items.length) {
    return pageData.value.spotlight.items
  }

  const sourceItems = feedItems.value.length ? feedItems.value : pageData.value.feed
  return sourceItems.slice(0, 3).map((item, index) => ({
    key: item.id ? `spotlight-feed-${item.id}` : `spotlight-feed-${index}`,
    title: item.title,
    description: `${item.badge} · ${item.likes} 点赞 · ${item.comments} 评论`,
    accent: item.accent,
    to: resolveArticleLink(item, index)
  }))
})
const heroPrimaryActionTo = computed(() => resolveEntryTarget(pageData.value.hero.primaryAction.to))
const heroSecondaryActionTo = computed(() => resolveEntryTarget(pageData.value.hero.secondaryAction.to))
const mySpaceEntryTo = computed(() => resolveEntryTarget('/me'))

const resolveHotDiscussionLink = (item, index = 0) => {
  const rawIndex = Number(item?.newsIndex)
  const safeIndex = Number.isInteger(rawIndex) && rawIndex >= 0 ? rawIndex : index
  const target = {
    name: 'DailyNewsDigestPage',
    params: { index: String(safeIndex + 1) }
  }

  if (hotDiscussionDate.value) {
    target.query = { date: hotDiscussionDate.value }
  }

  return target
}

const applyFeedBatchStatus = async (items = []) => {
  if (!hasToken() || !items.length) {
    return items
  }

  const articleIds = items
    .map((item) => {
      const articleId = item?.id ?? item?.articleId
      const numericId = Number(articleId)
      return Number.isNaN(numericId) ? null : numericId
    })
    .filter((id) => id !== null)

  if (!articleIds.length) {
    return items
  }

  try {
    const payload = await checkBatchContentStatus(articleIds)
    const likedMap = payload?.liked || {}

    return items.map((item) => {
      const articleId = item?.id ?? item?.articleId
      return {
        ...item,
        isLiked: Boolean(likedMap[String(articleId)] ?? likedMap[articleId] ?? item.isLiked)
      }
    })
  } catch {
    return items
  }
}

const updateLikeState = async (item) => {
  const articleId = item?.id ?? item?.articleId
  if (!articleId) {
    return
  }

  if (!hasToken()) {
    requireAuthForAction('点赞')
    return
  }

  if (likePendingMap.value[articleId]) {
    return
  }

  likePendingMap.value[articleId] = true

  try {
    const payload = await toggleContentLike(articleId)
    const nextLiked = payload?.isLiked ?? !item.isLiked
    const nextLikeCount = payload?.likeCount ?? item.likeCount + (nextLiked ? 1 : -1)

    item.isLiked = nextLiked
    item.likeCount = normalizeCount(nextLikeCount)
    item.likes = formatCompactCount(item.likeCount)
    success(nextLiked ? '已点赞这条动态' : '已取消点赞')
  } catch (error) {
    if (handleAuthError(error, '点赞')) {
      return
    }
    warning(error.message || '点赞失败，请稍后重试。')
  } finally {
    delete likePendingMap.value[articleId]
  }
}

const applyCommunityFeedPayload = async (payload = {}, append = false) => {
  const records = Array.isArray(payload?.list) ? payload.list : []
  const normalized = await applyFeedBatchStatus(records.map((item) => normalizeFeedItem(item)))

  feedItems.value = append ? [...feedItems.value, ...normalized] : normalized
  feedLastId.value = payload?.nextLastId ?? null
  feedHasMore.value = normalized.length >= FEED_PAGE_SIZE && payload?.nextLastId !== null && payload?.nextLastId !== undefined
}

const loadCommunityFeed = async ({ append = false } = {}) => {
  const requestLastId = append ? feedLastId.value : null

  if (append) {
    if (feedLoadingMore.value || !feedHasMore.value) {
      return
    }
    feedLoadingMore.value = true
  } else {
    feedLoadFailed.value = false
  }

  try {
    const payload = await getCommunityContentFeed(requestLastId, FEED_PAGE_SIZE)
    await applyCommunityFeedPayload(payload, append)
  } catch {
    if (!append) {
      feedItems.value = []
      feedLastId.value = null
      feedHasMore.value = false
      feedLoadFailed.value = true
      return
    }
    warning('加载更多失败，请稍后重试。')
  } finally {
    if (append) {
      feedLoadingMore.value = false
    }
  }
}

const maybeLoadMoreFeed = () => {
  if (loading.value || loadFailed.value || feedLoadFailed.value || typeof window === 'undefined') {
    return
  }

  if (!feedHasMore.value || feedLoadingMore.value || !contentLoadAnchor.value) {
    return
  }

  const rect = contentLoadAnchor.value.getBoundingClientRect()
  if (rect.top <= window.innerHeight + FEED_LOAD_OFFSET) {
    void loadCommunityFeed({ append: true })
  }
}

const loadHomePage = async () => {
  loading.value = true
  loadFailed.value = false
  feedLoadFailed.value = false

  const [overviewResult, feedResult] = await Promise.allSettled([
    getHomeOverview(),
    getCommunityContentFeed(null, FEED_PAGE_SIZE)
  ])

  if (overviewResult.status === 'fulfilled') {
    pageData.value = normalizeHomePayload(overviewResult.value)
  } else {
    pageData.value = createEmptyHomeOverview()
    loadFailed.value = true
  }

  if (feedResult.status === 'fulfilled') {
    await applyCommunityFeedPayload(feedResult.value, false)
  } else {
    feedItems.value = []
    feedLastId.value = null
    feedHasMore.value = false
    feedLoadFailed.value = true
  }

  loading.value = false
  await nextTick()
  maybeLoadMoreFeed()
}

onMounted(() => {
  loadHomePage()
  ensureDailyHotDiscussions()
  if (typeof window !== 'undefined') {
    window.addEventListener('scroll', maybeLoadMoreFeed, { passive: true })
    window.addEventListener('resize', maybeLoadMoreFeed)
  }
})

onActivated(() => {
  void nextTick().then(() => {
    maybeLoadMoreFeed()
  })
})

onBeforeUnmount(() => {
  if (typeof window !== 'undefined') {
    window.removeEventListener('scroll', maybeLoadMoreFeed)
    window.removeEventListener('resize', maybeLoadMoreFeed)
  }
})

watch(
  () => feedItems.value.length,
  async () => {
    await nextTick()
    maybeLoadMoreFeed()
  }
)
</script>

<template>
  <section class="mx-auto max-w-[1320px] space-y-6">
    <AppSurfaceCard
      variant="tint"
      padding="md"
      class="sl-mesh-banner relative overflow-hidden text-white"
    >
      <div class="relative z-10 grid gap-4 xl:grid-cols-[1.12fr_0.88fr] xl:items-end">
        <div class="space-y-3.5">
          <p class="text-[11px] font-black uppercase tracking-[0.38em] text-white/72">
            {{ pageData.hero.eyebrow }}
          </p>
          <div class="space-y-2.5">
            <h1 class="max-w-3xl text-[2rem] font-black leading-[1.08] tracking-tight md:text-[2.55rem]">
              {{ pageData.hero.title }}
            </h1>
            <p class="max-w-2xl text-[14px] leading-6 text-white/82 md:text-[15px]">
              {{ pageData.hero.description }}
            </p>
          </div>

          <div class="flex flex-wrap gap-2.5">
            <RouterLink
              :to="heroPrimaryActionTo"
              class="inline-flex items-center gap-2 rounded-full bg-white px-4 py-2 text-[13px] font-bold text-slate-900 shadow-xl shadow-black/10 hover:-translate-y-0.5"
            >
              <AppIcon name="movie" class="text-[18px]" />
              <span>{{ pageData.hero.primaryAction.label }}</span>
            </RouterLink>
            <RouterLink
              :to="heroSecondaryActionTo"
              class="inline-flex items-center gap-2 rounded-full border border-white/25 bg-white/12 px-4 py-2 text-[13px] font-bold text-white hover:-translate-y-0.5"
            >
              <AppIcon name="groups" class="text-[18px]" />
              <span>{{ pageData.hero.secondaryAction.label }}</span>
            </RouterLink>
          </div>
        </div>

        <div class="grid gap-2.5 self-end sm:grid-cols-3 xl:grid-cols-1">
          <div
            v-for="metric in pageData.hero.metrics"
            :key="metric.label"
            class="rounded-[18px] border border-white/15 bg-white/10 p-3.5 shadow-lg shadow-black/5"
          >
            <p class="text-[1.45rem] font-black leading-none">{{ metric.value }}</p>
            <p class="mt-1 text-[12px] text-white/72">{{ metric.label }}</p>
          </div>
        </div>
      </div>
    </AppSurfaceCard>

    <div class="grid gap-5 xl:grid-cols-[minmax(0,1fr)_18.5rem]">
      <div class="space-y-5">
        <AppSectionHeading
          eyebrow="Community Feed"
          title="围绕学习与发布的双主线内容流"
          description="首页主内容流会持续加载全站已发布文章，热门概览继续放在上方，下面直接承接全部真实内容。"
        >
          <template #actions>
            <RouterLink
              to="/daily-news/1"
              class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-3.5 py-2 text-[13px] font-semibold text-slate-600 hover:-translate-y-0.5"
            >
              <AppIcon name="newspaper" class="text-[18px]" />
              <span>浏览今日热议</span>
            </RouterLink>
          </template>
        </AppSectionHeading>

        <div v-if="loading" class="grid gap-5 md:grid-cols-2">
          <div v-for="index in 4" :key="index" class="h-[280px] animate-pulse rounded-[24px] bg-slate-100"></div>
        </div>

        <div v-else-if="feedItems.length" class="space-y-4">
          <div class="grid gap-5 md:grid-cols-2">
            <CommunityArticleCard
              v-for="(item, index) in feedItems"
              :key="item.id || item.title || index"
              :item="item"
              :article-link="resolveArticleLink(item, index)"
              :comment-link="{ path: resolveArticleLink(item, index), hash: '#comments' }"
              :like-pending="Boolean(likePendingMap[item.id || item.articleId])"
              @toggle-like="updateLikeState"
            />
          </div>

          <div v-if="feedLoadingMore" class="grid gap-5 md:grid-cols-2">
            <div class="h-[280px] animate-pulse rounded-[24px] bg-slate-100"></div>
            <div class="h-[280px] animate-pulse rounded-[24px] bg-slate-100"></div>
          </div>

          <div ref="contentLoadAnchor" class="h-3"></div>
          <p v-if="feedHasMore" class="text-center text-sm text-slate-400">
            继续下滑加载更多内容
          </p>
        </div>

        <AppSurfaceCard v-else variant="strong" padding="xl">
          <AppStateBlock
            icon="rss_feed"
            title="社区内容暂时还没有加载出来"
            :message="feedLoadFailed || loadFailed
              ? '社区文章流当前不可用，你可以稍后刷新重试。'
              : '当前还没有可展示的社区内容。'"
            action-label="刷新页面"
            @action="$router.go(0)"
          />
        </AppSurfaceCard>

        <AppSurfaceCard
          v-if="pageData.spotlight.title"
          variant="muted"
          padding="lg"
          class="overflow-hidden"
        >
          <div class="grid gap-5 lg:grid-cols-[1.15fr_0.85fr] lg:items-center">
            <div class="space-y-4">
              <span class="sl-chip sl-chip--orange">社区热议</span>
              <h3 class="text-[1.9rem] font-black tracking-tight text-slate-900">
                {{ pageData.spotlight.title }}
              </h3>
              <p class="max-w-2xl text-sm leading-6 text-slate-500">
                {{ pageData.spotlight.description }}
              </p>
              <div class="flex flex-wrap gap-3">
                <RouterLink
                  :to="pageData.spotlight.primaryAction.to"
                  class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-4 py-2.5 text-[13px] font-bold text-white hover:-translate-y-0.5"
                >
                  <AppIcon name="rocket_launch" class="text-[18px]" />
                  <span>{{ pageData.spotlight.primaryAction.label }}</span>
                </RouterLink>
                <RouterLink
                  :to="pageData.spotlight.secondaryAction.to"
                  class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2.5 text-[13px] font-bold text-slate-700 hover:-translate-y-0.5"
                >
                  <AppIcon name="visibility" class="text-[18px]" />
                  <span>{{ pageData.spotlight.secondaryAction.label }}</span>
                </RouterLink>
              </div>
            </div>

            <div class="rounded-[22px] border border-white/70 bg-white/75 p-4">
              <div class="grid gap-3 sm:grid-cols-3 lg:grid-cols-1">
                <component
                  :is="item.to ? RouterLink : 'div'"
                  v-for="item in spotlightItems"
                  :key="item.key"
                  :to="item.to || undefined"
                  class="rounded-[18px] border p-3 transition"
                  :class="[spotlightItemClass(item.accent), item.to ? 'hover:-translate-y-0.5' : '']"
                >
                  <p class="text-sm font-black text-slate-900">{{ item.title }}</p>
                  <p class="mt-2 text-xs leading-5 text-slate-500">{{ item.description }}</p>
                </component>
              </div>
            </div>
          </div>
        </AppSurfaceCard>
      </div>

      <aside class="space-y-5">
        <AppSurfaceCard variant="strong" padding="md">
          <div class="flex flex-col items-center text-center">
            <AppUserAvatar
              :src="user.avatar"
              :alt="user.nickname"
              :fallback="getAvatarFallback(user)"
              class="h-16 w-16 rounded-[20px] text-xl shadow-lg shadow-slate-900/5"
            />
            <h3 class="mt-3 text-lg font-black text-slate-900">{{ user.nickname }}</h3>
            <p class="mt-2 text-sm leading-6 text-slate-500">{{ user.headline }}</p>
            <div class="mt-5 flex flex-wrap justify-center gap-3">
              <RouterLink
                :to="mySpaceEntryTo"
                class="inline-flex items-center gap-2 rounded-full bg-blue-50 px-3.5 py-2 text-[13px] font-bold text-blue-600 hover:-translate-y-0.5"
              >
                <AppIcon name="person" class="text-[18px]" />
                <span>进入我的主页</span>
              </RouterLink>
              <RouterLink
                v-if="isAuthenticated"
                :to="{ path: '/messages', query: { tab: 'private' } }"
                class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-3.5 py-2 text-[13px] font-bold text-slate-600 hover:-translate-y-0.5"
              >
                <AppIcon name="chat_bubble" class="text-[18px]" />
                <span>打开消息中心</span>
              </RouterLink>
            </div>
          </div>
        </AppSurfaceCard>

        <AppSurfaceCard variant="strong" padding="md">
          <div class="flex items-center justify-between gap-3">
            <h3 class="flex items-center gap-2 text-sm font-black uppercase tracking-[0.28em] text-slate-400">
              <AppIcon name="trending_up" class="text-[18px] text-blue-600" />
              热门话题
            </h3>
            <RouterLink
              to="/daily-news/1"
              class="text-[12px] font-bold text-blue-600 hover:text-blue-700"
            >
              查看所有热门话题
            </RouterLink>
          </div>
          <div v-if="hotDiscussionLoading" class="mt-4 space-y-3">
            <div
              v-for="index in 3"
              :key="`hot-topic-loading-${index}`"
              class="h-[68px] animate-pulse rounded-[18px] bg-slate-100"
            ></div>
          </div>
          <div v-else-if="hotDiscussions.length" class="mt-4 space-y-3">
            <RouterLink
              v-for="(topic, index) in hotDiscussions"
              :key="topic.id || topic.title || index"
              :to="resolveHotDiscussionLink(topic, index)"
              class="flex items-start gap-3 rounded-[18px] px-2.5 py-2 hover:bg-slate-50"
            >
              <span class="text-lg font-black italic text-slate-300">{{ index + 1 }}</span>
              <div class="space-y-1">
                <p class="text-sm font-bold text-slate-900">{{ topic.title }}</p>
                <p class="text-xs text-slate-400">{{ topic.meta }}</p>
              </div>
            </RouterLink>
          </div>
          <p v-else class="mt-4 rounded-[18px] bg-slate-50 px-3.5 py-3 text-sm leading-6 text-slate-500">
            {{ hotDiscussionError || '当前还没有可展示的热门话题。' }}
          </p>
        </AppSurfaceCard>

        <AppStateBlock
          v-if="!isAuthenticated"
          icon="person_add"
          title="登录后解锁个性化内容流"
          message="把你自己的主页、消息中心、学习小组和视频发布入口全部串起来，首页也会开始按你的兴趣方向推荐内容。"
          action-label="立即登录"
          @action="$router.push('/login')"
        />
      </aside>
    </div>
  </section>
</template>
