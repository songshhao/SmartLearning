<script setup>
import { computed, nextTick, onActivated, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { useAuth } from '../../../composables/useAuth'
import { useToast } from '../../../composables/useToast'
import { checkBatchContentStatus, getFollowingContentFeed, toggleContentLike } from '../../../shared/api/content'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppStateBlock from '../../../shared/components/AppStateBlock.vue'
import { normalizeMediaAssetUrl } from '../../../utils/mediaAssets'
import CommunityArticleCard from './components/CommunityArticleCard.vue'
import { hasToken } from '../shared/session'

const PAGE_SIZE = 6
const FEED_LOAD_OFFSET = 220

const router = useRouter()
const { success, info, warning } = useToast()
const { requireAuthForAction, handleAuthError } = useAuth()

const loading = ref(true)
const loadFailed = ref(false)
const loadingMore = ref(false)
const currentPage = ref(1)
const totalPages = ref(1)
const articles = ref([])
const likePendingMap = ref({})
const contentLoadAnchor = ref(null)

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
  return '关注作者'
}

const stripRichText = (source = '') => {
  return String(source || '')
    .replace(/<[^>]+>/g, ' ')
    .replace(/[#>*`~_-]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
}

const formatTimeLabel = (value, fallback = '刚刚更新') => {
  if (!value) {
    return fallback
  }

  const nextDate = new Date(value)
  if (Number.isNaN(nextDate.getTime())) {
    return fallback
  }

  const diffHours = Math.round((Date.now() - nextDate.getTime()) / (1000 * 60 * 60))
  if (diffHours <= 0) {
    return '刚刚更新'
  }
  if (diffHours < 24) {
    return `${diffHours} 小时前`
  }

  const diffDays = Math.round(diffHours / 24)
  if (diffDays === 1) {
    return '昨天'
  }
  if (diffDays < 7) {
    return `${diffDays} 天前`
  }

  return nextDate.toLocaleDateString('zh-CN', {
    month: 'numeric',
    day: 'numeric'
  })
}

const normalizeArticle = (item = {}) => {
  const likeCount = normalizeCount(item.likeCount ?? item.likes)
  const commentCount = normalizeCount(item.commentCount ?? item.comments)

  return {
    id: item.id ?? item.articleId ?? null,
    articleId: item.articleId ?? item.id ?? null,
    authorId: item.authorId ?? item.userId ?? null,
    contentType: item.contentType || item.mediaType || '',
    mediaType: item.mediaType || item.contentType || '',
    mediaUrl: normalizeMediaAssetUrl(item.mediaUrl || item.videoUrl || ''),
    videoUrl: normalizeMediaAssetUrl(item.videoUrl || item.mediaUrl || ''),
    title: String(item.title || '').trim() || '未命名内容',
    authorName: String(item.authorName || item.author || '').trim() || '关注作者',
    authorAvatar: normalizeMediaAssetUrl(item.authorAvatar || item.avatar || ''),
    timeLabel: String(item.timeLabel || item.createTimeLabel || formatTimeLabel(item.createTime)).trim(),
    summary: String(item.summary || item.description || item.excerpt || '').trim()
      || stripRichText(item.content).slice(0, 120)
      || '这条关注动态暂时还没有摘要。',
    coverUrl: normalizeMediaAssetUrl(item.coverUrl || item.cover || ''),
    likeCount,
    commentCount,
    likes: formatCompactCount(likeCount),
    badge: resolveItemBadge(item),
    accent: resolveItemAccent(item),
    isLiked: item.isLiked === true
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

const applyRemotePage = async (pageNo, append = false) => {
  const payload = await getFollowingContentFeed(pageNo, PAGE_SIZE)
  const records = Array.isArray(payload?.records) ? payload.records : []
  const normalized = await applyFeedBatchStatus(records.map((item) => normalizeArticle(item)))

  currentPage.value = Number(payload?.current || pageNo)
  totalPages.value = Math.max(1, Number(payload?.pages || 1))
  articles.value = append ? [...articles.value, ...normalized] : normalized
}

const loadFeed = async () => {
  loading.value = true
  loadFailed.value = false

  try {
    await applyRemotePage(1, false)
  } catch (error) {
    currentPage.value = 1
    totalPages.value = 1
    articles.value = []
    loadFailed.value = true
    info(error.message || '关注动态加载失败，请稍后重试。')
  } finally {
    loading.value = false
  }
}

const loadMore = async () => {
  if (loadingMore.value || currentPage.value >= totalPages.value) {
    return
  }

  loadingMore.value = true
  try {
    await applyRemotePage(currentPage.value + 1, true)
  } catch (error) {
    warning(error.message || '加载更多失败，请稍后重试。')
  } finally {
    loadingMore.value = false
  }
}

const maybeLoadMore = () => {
  if (loading.value || loadFailed.value || typeof window === 'undefined') {
    return
  }

  if (!hasMore.value || loadingMore.value || !contentLoadAnchor.value) {
    return
  }

  const rect = contentLoadAnchor.value.getBoundingClientRect()
  if (rect.top <= window.innerHeight + FEED_LOAD_OFFSET) {
    void loadMore()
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

const hasMore = computed(() => currentPage.value < totalPages.value)

const handleFollowStatusChanged = (event) => {
  const detail = event?.detail || {}
  if (detail.followed === false && detail.userId !== undefined && detail.userId !== null) {
    articles.value = articles.value.filter((item) => String(item.authorId ?? '') !== String(detail.userId))
    void loadFeed()
    return
  }

  if (detail.followed === true) {
    void loadFeed()
  }
}

onMounted(async () => {
  await loadFeed()
  if (typeof window !== 'undefined') {
    window.addEventListener('scroll', maybeLoadMore, { passive: true })
    window.addEventListener('resize', maybeLoadMore)
    window.addEventListener('user-follow-status-changed', handleFollowStatusChanged)
  }
})

onActivated(() => {
  void nextTick().then(() => {
    maybeLoadMore()
  })
})

onBeforeUnmount(() => {
  if (typeof window !== 'undefined') {
    window.removeEventListener('scroll', maybeLoadMore)
    window.removeEventListener('resize', maybeLoadMore)
    window.removeEventListener('user-follow-status-changed', handleFollowStatusChanged)
  }
})

watch(
  () => articles.value.length,
  async () => {
    await nextTick()
    maybeLoadMore()
  }
)
</script>

<template>
  <section class="mx-auto max-w-[1320px] space-y-6">
    <AppSectionHeading
      eyebrow="Following Feed"
      title="只看关注作者的全部动态"
      description="这里会持续加载你关注的人发布的所有内容，文章卡片样式和社区首页保持一致，只保留关注关系内的真实动态流。"
    >
      <template #actions>
        <RouterLink
          to="/"
          class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-3.5 py-2 text-[13px] font-semibold text-slate-600 hover:-translate-y-0.5"
        >
          <AppIcon name="home" class="text-[18px]" />
          <span>回到社区首页</span>
        </RouterLink>
      </template>
    </AppSectionHeading>

    <div v-if="loading" class="grid gap-5 md:grid-cols-2">
      <div
        v-for="index in 4"
        :key="`following-loading-${index}`"
        class="h-[280px] animate-pulse rounded-[24px] bg-slate-100"
      ></div>
    </div>

    <template v-else-if="articles.length">
      <div class="grid gap-5 md:grid-cols-2">
        <CommunityArticleCard
          v-for="(item, index) in articles"
          :key="item.id || item.title || index"
          :item="item"
          :article-link="resolveArticleLink(item, index)"
          :comment-link="{ path: resolveArticleLink(item, index), hash: '#comments' }"
          :like-pending="Boolean(likePendingMap[item.id || item.articleId])"
          @toggle-like="updateLikeState"
        />
      </div>

      <div v-if="loadingMore" class="grid gap-5 md:grid-cols-2">
        <div class="h-[280px] animate-pulse rounded-[24px] bg-slate-100"></div>
        <div class="h-[280px] animate-pulse rounded-[24px] bg-slate-100"></div>
      </div>

      <div ref="contentLoadAnchor" class="h-3"></div>
      <p v-if="hasMore" class="text-center text-sm text-slate-400">
        继续下滑加载更多动态
      </p>
    </template>

    <AppStateBlock
      v-else
      icon="rss_feed"
      title="关注动态暂时还没有内容"
      :message="loadFailed
        ? '关注内容接口当前不可用，你可以稍后刷新重试。'
        : '你关注的人暂时还没有发布新文章，可以先回社区首页看看推荐内容。'"
      action-label="回社区首页"
      @action="router.push('/')"
    />
  </section>
</template>
