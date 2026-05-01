<script setup>
import { computed, onActivated, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { getUserFollowers, getUserFollowing } from '../../../api/user'
import { useToast } from '../../../composables/useToast'
import { checkBatchContentStatus, deleteContent, toggleContentLike } from '../../../shared/api/content'
import { getMySpace, getMySpaceContent } from '../../../shared/api/userExperience'
import AppUserAvatar from '../../../shared/components/AppUserAvatar.vue'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppStateBlock from '../../../shared/components/AppStateBlock.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'
import CommunityArticleCard from '../community/components/CommunityArticleCard.vue'
import UserRelationDialog from './components/UserRelationDialog.vue'
import { hasToken } from '../shared/session'

const router = useRouter()
const { success, warning } = useToast()
const MY_SPACE_PAGE_SIZE = 6
const CONTENT_LOAD_OFFSET = 220

const createEmptyTabState = () => ({
  items: [],
  page: 0,
  size: MY_SPACE_PAGE_SIZE,
  hasMore: false,
  initialized: false,
  loading: false,
  loadingMore: false
})

const createEmptyTabStates = () => ({
  articles: createEmptyTabState(),
  collections: createEmptyTabState(),
  likes: createEmptyTabState()
})

const createEmptyPageData = () => ({
  profile: {
    userId: null,
    nickname: '我的主页',
    avatar: '',
    badge: '智学用户',
    highlight: '',
    headline: '这里会展示你的真实资料、统计与内容。',
    bio: '',
    location: '',
    level: '',
    stats: []
  },
  interestTags: [],
  achievements: [],
  tabs: [],
  content: {
    articles: [],
    collections: [],
    likes: []
  }
})

const loading = ref(true)
const loadFailed = ref(false)
const pageData = ref(createEmptyPageData())
const activeTab = ref('articles')
const relationDialogOpen = ref(false)
const relationDialogType = ref('following')
const relationDialogItems = ref([])
const relationDialogLoading = ref(false)
const relationDialogLoadingMore = ref(false)
const relationDialogError = ref('')
const relationDialogPage = ref(1)
const relationDialogHasMore = ref(false)
const likePendingMap = ref({})
const deletePendingMap = ref({})
const deleteConfirmOpen = ref(false)
const deleteTargetItem = ref(null)
const tabStates = ref(createEmptyTabStates())
const contentLoadAnchor = ref(null)

const normalizeProfile = (profile = {}) => ({
  userId: profile.userId ?? null,
  nickname: String(profile.nickname || '我的主页'),
  avatar: String(profile.avatar || ''),
  badge: String(profile.badge || '智学用户'),
  highlight: String(profile.highlight || ''),
  headline: String(profile.headline || '这里会展示你的真实资料、统计与内容。'),
  bio: String(profile.bio || ''),
  location: String(profile.location || ''),
  level: String(profile.level || ''),
  stats: Array.isArray(profile.stats) ? profile.stats : []
})

const normalizeTab = (item = {}, fallbackKey = 'articles') => ({
  key: String(item.key || fallbackKey),
  label: String(item.label || '未命名分组'),
  count: Number(item.count || 0)
})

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

const normalizeCard = (item = {}, index = 0) => ({
  key: item.key || `card-${index}`,
  id: item.id ?? item.articleId ?? null,
  articleId: item.articleId ?? item.id ?? null,
  to: item.to || '',
  tone: item.tone || 'primary',
  accent: item.accent || item.tone || 'primary',
  badge: item.badge || item.category || item.meta || '内容',
  category: item.category || item.meta || '内容',
  title: item.title || '未命名内容',
  summary: item.summary || item.description || item.excerpt || '这条内容暂时还没有摘要。',
  description: item.description || item.summary || '这条内容暂时还没有摘要。',
  stats: Array.isArray(item.stats) ? item.stats : [],
  author: item.author || item.authorName || pageData.value.profile.nickname || '我的主页',
  authorId: item.authorId ?? pageData.value.profile.userId ?? null,
  authorAvatar: item.authorAvatar || item.avatar || pageData.value.profile.avatar || '',
  contentType: item.contentType || item.mediaType || '',
  mediaType: item.mediaType || item.contentType || '',
  mediaUrl: item.mediaUrl || item.videoUrl || '',
  videoUrl: item.videoUrl || item.mediaUrl || '',
  coverUrl: item.coverUrl || item.cover || '',
  likeCount: normalizeCount(item.likeCount ?? item.likes),
  likes: String(item.likes ?? '').trim() || formatCompactCount(item.likeCount ?? item.likes),
  commentCount: normalizeCount(item.commentCount ?? item.comments),
  comments: normalizeCount(item.commentCount ?? item.comments),
  isLiked: item.isLiked === true,
  time: item.time || item.meta || '',
  reviewStatus: item.reviewStatus || '',
  reviewStatusLabel: item.reviewStatusLabel || '',
  reviewStatusTone: item.reviewStatusTone || 'slate'
})

const normalizePayload = (payload = {}) => {
  const nextData = createEmptyPageData()
  const tabs = Array.isArray(payload.tabs) ? payload.tabs.map((item) => normalizeTab(item)) : []

  return {
    profile: normalizeProfile(payload.profile),
    interestTags: Array.isArray(payload.interestTags) ? payload.interestTags : nextData.interestTags,
    achievements: Array.isArray(payload.achievements) ? payload.achievements : nextData.achievements,
    tabs,
    content: {
      articles: (Array.isArray(payload?.content?.articles) ? payload.content.articles : []).map((item, index) =>
        normalizeCard(item, index)
      ),
      collections: (Array.isArray(payload?.content?.collections) ? payload.content.collections : []).map((item, index) =>
        normalizeCard(item, index)
      ),
      likes: (Array.isArray(payload?.content?.likes) ? payload.content.likes : []).map((item, index) =>
        normalizeCard(item, index)
      )
    }
  }
}

const syncActiveTab = () => {
  const validKeys = pageData.value.tabs.map((item) => item.key)
  if (!validKeys.length) {
    activeTab.value = 'articles'
    return
  }

  if (!validKeys.includes(activeTab.value)) {
    activeTab.value = validKeys[0]
  }
}

const resolveTabCount = (tabKey) => {
  const matchedTab = pageData.value.tabs.find((item) => item.key === tabKey)
  return Number(matchedTab?.count || 0)
}

const updateTabCount = (tabKey, nextCount) => {
  pageData.value = {
    ...pageData.value,
    tabs: pageData.value.tabs.map((item) =>
      item.key === tabKey
        ? { ...item, count: Math.max(0, Number(nextCount || 0)) }
        : item
    )
  }
}

const buildSeededTabState = (items = [], count = 0) => ({
  items,
  page: items.length ? 1 : 0,
  size: MY_SPACE_PAGE_SIZE,
  hasMore: count > items.length,
  initialized: items.length > 0 || count === 0,
  loading: false,
  loadingMore: false
})

const seedTabStatesFromOverview = () => {
  tabStates.value = {
    articles: buildSeededTabState(pageData.value.content.articles || [], resolveTabCount('articles')),
    collections: buildSeededTabState(pageData.value.content.collections || [], resolveTabCount('collections')),
    likes: buildSeededTabState(pageData.value.content.likes || [], resolveTabCount('likes'))
  }
}

const activeTabState = computed(() => tabStates.value[activeTab.value] || createEmptyTabState())
const activeItems = computed(() => activeTabState.value.items || [])
const activeTabHasMore = computed(() => Boolean(activeTabState.value.hasMore))
const activeTabLoadingMore = computed(() => Boolean(activeTabState.value.loadingMore))
const activeTabLoading = computed(() => Boolean(activeTabState.value.loading) && !activeItems.value.length)
const relationDialogTitle = computed(() =>
  relationDialogType.value === 'followers' ? '粉丝列表' : '关注列表'
)

const resolveRelationType = (item) => {
  const nextLabel = String(item?.label || '').trim()
  if (nextLabel === '关注') {
    return 'following'
  }
  if (nextLabel === '粉丝') {
    return 'followers'
  }
  return ''
}

const normalizeRelationItem = (item = {}) => ({
  id: item.id ?? null,
  avatar: String(item.avatar || ''),
  nickname: String(item.nickname || item.username || '智学用户'),
  username: String(item.username || '')
})

const closeRelationDialog = () => {
  relationDialogOpen.value = false
}

const loadRelationDialogPage = async ({ reset = false } = {}) => {
  const userId = pageData.value.profile.userId
  if (!userId) {
    return
  }

  if (reset) {
    relationDialogLoading.value = true
    relationDialogError.value = ''
    relationDialogItems.value = []
    relationDialogPage.value = 1
    relationDialogHasMore.value = false
  } else {
    if (relationDialogLoadingMore.value || !relationDialogHasMore.value) {
      return
    }
    relationDialogLoadingMore.value = true
  }

  try {
    const fetcher = relationDialogType.value === 'followers' ? getUserFollowers : getUserFollowing
    const payload = await fetcher(userId, relationDialogPage.value, 20)
    const nextItems = Array.isArray(payload?.list) ? payload.list.map((item) => normalizeRelationItem(item)) : []

    relationDialogItems.value = reset
      ? nextItems
      : [...relationDialogItems.value, ...nextItems]
    relationDialogHasMore.value = Boolean(payload?.hasMore)
    relationDialogPage.value = Number(payload?.page || relationDialogPage.value) + 1
  } catch (error) {
    relationDialogError.value = error.message || `${relationDialogTitle.value}加载失败`
    if (reset) {
      relationDialogItems.value = []
    }
  } finally {
    relationDialogLoading.value = false
    relationDialogLoadingMore.value = false
  }
}

const openRelationDialog = async (type) => {
  if (type !== 'following' && type !== 'followers') {
    return
  }

  relationDialogType.value = type
  relationDialogOpen.value = true
  await loadRelationDialogPage({ reset: true })
}

const mapItemsWithLikeState = (items = [], likedMap = {}) => (
  items.map((item) => {
    const articleId = item?.id ?? item?.articleId
    return {
      ...item,
      isLiked: Boolean(likedMap[String(articleId)] ?? likedMap[articleId] ?? item.isLiked)
    }
  })
)

const applyContentLikeStatus = async () => {
  if (!hasToken()) {
    return
  }

  const articleIds = Object.values(tabStates.value)
    .flatMap((state) => state.items || [])
    .map((item) => {
      const articleId = item?.id ?? item?.articleId
      const numericId = Number(articleId)
      return Number.isNaN(numericId) ? null : numericId
    })
    .filter((item) => item !== null)

  if (!articleIds.length) {
    return
  }

  try {
    const payload = await checkBatchContentStatus(articleIds)
    const likedMap = payload?.liked || {}

    tabStates.value = Object.fromEntries(
      Object.entries(tabStates.value).map(([tabKey, state]) => [
        tabKey,
        {
          ...state,
          items: mapItemsWithLikeState(state.items, likedMap)
        }
      ])
    )
  } catch {
  }
}

const mergeUniqueCards = (items = []) => {
  const deduped = []
  const seenKeys = new Set()

  items.forEach((item, index) => {
    const rawKey = item?.id ?? item?.articleId ?? item?.key ?? `fallback-${index}`
    const nextKey = String(rawKey)
    if (seenKeys.has(nextKey)) {
      return
    }
    seenKeys.add(nextKey)
    deduped.push(item)
  })

  return deduped
}

const syncLoadedLikeState = (articleId, nextLiked, nextLikeCount) => {
  tabStates.value = Object.fromEntries(
    Object.entries(tabStates.value).map(([tabKey, state]) => {
      const nextItems = state.items
        .map((currentItem) => {
          const currentArticleId = currentItem?.id ?? currentItem?.articleId
          if (String(currentArticleId) !== String(articleId)) {
            return currentItem
          }

          return {
            ...currentItem,
            isLiked: nextLiked,
            likeCount: normalizeCount(nextLikeCount),
            likes: formatCompactCount(nextLikeCount)
          }
        })
        .filter((currentItem) => {
          if (tabKey !== 'likes' || nextLiked) {
            return true
          }
          const currentArticleId = currentItem?.id ?? currentItem?.articleId
          return String(currentArticleId) !== String(articleId)
        })

      return [
        tabKey,
        {
          ...state,
          items: nextItems
        }
      ]
    })
  )
}

const loadTabPage = async (tabKey, { reset = false } = {}) => {
  const normalizedTab = ['articles', 'collections', 'likes'].includes(tabKey) ? tabKey : 'articles'
  const currentState = tabStates.value[normalizedTab] || createEmptyTabState()
  const nextPage = reset || !currentState.page ? 1 : currentState.page + 1
  const nextSize = currentState.size || MY_SPACE_PAGE_SIZE

  if (currentState.loading || currentState.loadingMore) {
    return
  }

  if (!reset) {
    if (currentState.initialized && !currentState.hasMore) {
      return
    }
  }

  tabStates.value = {
    ...tabStates.value,
    [normalizedTab]: {
      ...currentState,
      items: reset ? [] : currentState.items,
      page: reset ? 0 : currentState.page,
      hasMore: reset ? false : currentState.hasMore,
      initialized: reset ? false : currentState.initialized,
      loading: reset || (!currentState.initialized && !currentState.items.length),
      loadingMore: !reset && currentState.initialized && currentState.items.length > 0
    }
  }

  try {
    const payload = await getMySpaceContent(normalizedTab, nextPage, nextSize)
    const records = Array.isArray(payload?.records)
      ? payload.records.map((entry, index) => normalizeCard(entry, index))
      : []
    const mergedItems = reset || nextPage === 1
      ? records
      : mergeUniqueCards([...currentState.items, ...records])
    const nextTotal = Number(payload?.total ?? resolveTabCount(normalizedTab))

    updateTabCount(normalizedTab, nextTotal)
    tabStates.value = {
      ...tabStates.value,
      [normalizedTab]: {
        ...currentState,
        items: mergedItems,
        page: Number(payload?.page || nextPage),
        size: Number(payload?.size || nextSize),
        hasMore: Boolean(payload?.hasMore),
        initialized: true,
        loading: false,
        loadingMore: false
      }
    }
    await applyContentLikeStatus()
  } catch (error) {
    warning(error.message || '主页内容加载失败，请稍后重试。')
    tabStates.value = {
      ...tabStates.value,
      [normalizedTab]: {
        ...currentState,
        loading: false,
        loadingMore: false
      }
    }
  }
}

const maybeLoadMoreActiveTab = () => {
  if (loading.value || loadFailed.value || typeof window === 'undefined') {
    return
  }

  const state = tabStates.value[activeTab.value] || createEmptyTabState()
  if (!state.initialized) {
    if (state.loading) {
      return
    }
    if (resolveTabCount(activeTab.value) > 0) {
      void loadTabPage(activeTab.value, { reset: true })
    }
    return
  }

  if (!state.hasMore || state.loading || state.loadingMore || !contentLoadAnchor.value) {
    return
  }

  const rect = contentLoadAnchor.value.getBoundingClientRect()
  if (rect.top <= window.innerHeight + CONTENT_LOAD_OFFSET) {
    void loadTabPage(activeTab.value)
  }
}

const updateLikeState = async (item) => {
  const articleId = item?.id ?? item?.articleId
  if (!articleId) {
    return
  }

  if (!hasToken()) {
    warning('请先登录后再点赞。')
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

    syncLoadedLikeState(articleId, nextLiked, nextLikeCount)
    updateTabCount('likes', resolveTabCount('likes') + (nextLiked ? 1 : -1))
    success(nextLiked ? '已点赞这条内容' : '已取消点赞')
    maybeLoadMoreActiveTab()
  } catch (error) {
    warning(error.message || '点赞失败，请稍后重试。')
  } finally {
    delete likePendingMap.value[articleId]
  }
}

const resolveItemLink = (item) => {
  if (item?.to) {
    return item.to
  }

  if (item?.id !== null && item?.id !== undefined && item?.id !== '') {
    return `/article/${item.id}`
  }

  if (activeTab.value === 'collections') {
    return '/ai-tools'
  }

  return '/creator/video'
}

const loadMySpace = async () => {
  loading.value = true
  loadFailed.value = false

  try {
    const payload = await getMySpace()
    pageData.value = normalizePayload(payload)
    seedTabStatesFromOverview()
    await applyContentLikeStatus()
  } catch {
    pageData.value = createEmptyPageData()
    tabStates.value = createEmptyTabStates()
    loadFailed.value = true
  } finally {
    syncActiveTab()
    loading.value = false
    maybeLoadMoreActiveTab()
  }
}

const openDeleteConfirm = (item) => {
  if (!item?.id || deletePendingMap.value[item.id]) {
    return
  }
  deleteTargetItem.value = item
  deleteConfirmOpen.value = true
}

const closeDeleteConfirm = () => {
  const articleId = deleteTargetItem.value?.id
  if (articleId && deletePendingMap.value[articleId]) {
    return
  }
  deleteConfirmOpen.value = false
  deleteTargetItem.value = null
}

const removeOwnedContent = async () => {
  const articleId = deleteTargetItem.value?.id
  if (!articleId || deletePendingMap.value[articleId]) {
    return
  }

  deletePendingMap.value[articleId] = true
  try {
    await deleteContent(articleId)
    success('内容已删除')
    closeDeleteConfirm()
    await loadMySpace()
  } catch (error) {
    warning(error.message || '删除失败，请稍后重试。')
  } finally {
    delete deletePendingMap.value[articleId]
  }
}

const handleMySpaceRefresh = () => {
  loadMySpace()
}

onMounted(() => {
  loadMySpace()
  if (typeof window !== 'undefined') {
    window.addEventListener('my-space-refresh', handleMySpaceRefresh)
    window.addEventListener('scroll', maybeLoadMoreActiveTab, { passive: true })
    window.addEventListener('resize', maybeLoadMoreActiveTab)
  }
})

onActivated(() => {
  maybeLoadMoreActiveTab()
})

onBeforeUnmount(() => {
  if (typeof window !== 'undefined') {
    window.removeEventListener('my-space-refresh', handleMySpaceRefresh)
    window.removeEventListener('scroll', maybeLoadMoreActiveTab)
    window.removeEventListener('resize', maybeLoadMoreActiveTab)
  }
})

watch(activeTab, () => {
  maybeLoadMoreActiveTab()
})

watch(
  () => activeItems.value.length,
  () => {
    maybeLoadMoreActiveTab()
  }
)
</script>

<template>
  <section class="mx-auto max-w-[1320px] space-y-6">
    <div v-if="loading" class="grid gap-5 xl:grid-cols-[300px_minmax(0,1fr)]">
      <div class="h-[480px] animate-pulse rounded-[28px] bg-slate-100"></div>
      <div class="h-[480px] animate-pulse rounded-[28px] bg-slate-100"></div>
    </div>

    <template v-else>
      <AppSurfaceCard variant="tint" padding="lg" class="relative overflow-hidden">
        <div class="absolute inset-0 bg-[radial-gradient(circle_at_top_left,rgba(18,216,255,0.18),transparent_32%),linear-gradient(140deg,rgba(21,87,255,0.06),rgba(255,255,255,0.92))]"></div>
        <div class="relative z-10 flex flex-col gap-5 xl:flex-row xl:items-end xl:justify-between">
          <div class="flex flex-col gap-4 md:flex-row md:items-end">
            <AppUserAvatar
              :src="pageData.profile.avatar"
              :alt="pageData.profile.nickname"
              :fallback="pageData.profile.nickname"
              class="h-24 w-24 rounded-[26px] text-[1.7rem] shadow-xl shadow-blue-500/15 md:h-32 md:w-32"
            />
            <div class="space-y-4">
              <div class="flex flex-wrap items-center gap-3">
                <h1 class="text-[2rem] font-black tracking-tight text-slate-900 md:text-[2.4rem]">
                  {{ pageData.profile.nickname }}
                </h1>
                <span class="sl-chip sl-chip--primary">{{ pageData.profile.badge }}</span>
                <span v-if="pageData.profile.highlight" class="sl-chip sl-chip--orange">
                  {{ pageData.profile.highlight }}
                </span>
              </div>
              <p class="max-w-3xl text-sm leading-6 text-slate-500 md:text-[15px]">
                {{ pageData.profile.headline }}
              </p>
              <p
                v-if="pageData.profile.bio && pageData.profile.bio !== pageData.profile.headline"
                class="max-w-3xl text-sm leading-6 text-slate-400"
              >
                {{ pageData.profile.bio }}
              </p>
              <div class="flex flex-wrap gap-3">
                <span v-if="pageData.profile.level" class="sl-chip sl-chip--cyan">{{ pageData.profile.level }}</span>
                <span v-if="pageData.profile.location" class="sl-chip sl-chip--neutral">
                  {{ pageData.profile.location }}
                </span>
              </div>
            </div>
          </div>

          <div class="flex flex-wrap gap-3">
            <RouterLink
              to="/settings/profile"
              class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-4 py-2.5 text-[13px] font-bold text-white shadow-lg shadow-slate-900/10 hover:-translate-y-0.5"
            >
              <AppIcon name="edit_square" class="text-[18px]" />
              <span>编辑资料</span>
            </RouterLink>
            <RouterLink
              :to="{ path: '/messages', query: { tab: 'private' } }"
              class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2.5 text-[13px] font-bold text-slate-700 hover:-translate-y-0.5"
            >
              <AppIcon name="chat_bubble" class="text-[18px]" />
              <span>查看私信</span>
            </RouterLink>
          </div>
        </div>
      </AppSurfaceCard>

      <div class="grid gap-5 xl:grid-cols-[300px_minmax(0,1fr)]">
        <aside class="space-y-5">
          <AppSurfaceCard variant="strong" padding="md">
            <AppSectionHeading
              eyebrow="Profile Stats"
              title="主页影响力"
              description="把你的创作频率、粉丝反馈和成长等级呈现在一个清晰的展示面板里。"
            />
            <div class="mt-6 sl-stat-grid">
              <template v-for="item in pageData.profile.stats" :key="item.label">
                <button
                  v-if="resolveRelationType(item)"
                  type="button"
                  class="rounded-[18px] bg-slate-50 p-3 text-left transition hover:-translate-y-0.5 hover:bg-slate-100"
                  @click="openRelationDialog(resolveRelationType(item))"
                >
                  <p class="text-xl font-black text-slate-900">{{ item.value }}</p>
                  <p class="mt-1 text-xs font-semibold uppercase tracking-[0.24em] text-slate-400">
                    {{ item.label }}
                  </p>
                </button>
                <div
                  v-else
                  class="rounded-[18px] bg-slate-50 p-3"
                >
                  <p class="text-xl font-black text-slate-900">{{ item.value }}</p>
                  <p class="mt-1 text-xs font-semibold uppercase tracking-[0.24em] text-slate-400">
                    {{ item.label }}
                  </p>
                </div>
              </template>
            </div>
          </AppSurfaceCard>

          <AppSurfaceCard variant="strong" padding="md">
            <AppSectionHeading
              eyebrow="Interest Tags"
              title="兴趣标签"
              description="这些标签由当前资料与已发布内容聚合而成，用于驱动推荐与展示。"
            />
            <div v-if="pageData.interestTags.length" class="mt-5 flex flex-wrap gap-2">
              <span
                v-for="tag in pageData.interestTags"
                :key="tag"
                class="rounded-full border border-blue-100 bg-blue-50/70 px-3 py-1.5 text-[11px] font-bold text-blue-600"
              >
                {{ tag }}
              </span>
            </div>
            <p v-else class="mt-5 rounded-[18px] bg-slate-50 p-3 text-sm leading-6 text-slate-500">
              继续发布内容后，这里会逐步沉淀你的兴趣方向。
            </p>
          </AppSurfaceCard>

          <AppSurfaceCard variant="strong" padding="md">
            <AppSectionHeading
              eyebrow="Achievements"
              title="社区成就"
              description="这些成就由你当前的真实统计自动生成，不再依赖前端演示数据。"
            />
            <div class="mt-5 space-y-4">
              <div
                v-for="item in pageData.achievements"
                :key="item.title"
                class="flex items-start gap-3 rounded-[18px] bg-slate-50 p-3"
              >
                <span class="inline-flex h-10 w-10 items-center justify-center rounded-2xl bg-white text-blue-600 shadow-sm">
                  <AppIcon :name="item.icon" />
                </span>
                <div>
                  <p class="text-sm font-black text-slate-900">{{ item.title }}</p>
                  <p class="mt-1 text-xs leading-5 text-slate-500">{{ item.description }}</p>
                </div>
              </div>
            </div>
          </AppSurfaceCard>
        </aside>

        <div class="space-y-5">
          <AppSurfaceCard variant="strong" padding="md">
            <div class="flex flex-col gap-4">
              <AppSectionHeading
                eyebrow="Content Shelf"
                title="把内容与收藏分层收纳"
                description="这里已经直接接入用户聚合接口，专门展示你发布和收藏的真实内容。"
              />

              <div class="flex flex-wrap gap-2 border-b border-slate-100 pb-3.5">
                <button
                  v-for="tab in pageData.tabs"
                  :key="tab.key"
                  type="button"
                  class="rounded-full px-3.5 py-1.5 text-[13px] font-bold"
                  :class="activeTab === tab.key
                    ? 'bg-slate-900 text-white'
                    : 'bg-slate-100 text-slate-500 hover:bg-slate-200 hover:text-slate-900'"
                  @click="activeTab = tab.key"
                >
                  {{ tab.label }} ({{ tab.count }})
                </button>
              </div>

              <div v-if="activeItems.length" class="space-y-5">
                <div class="grid gap-5 md:grid-cols-2">
                  <div
                    v-for="(item, index) in activeItems"
                    :key="item.key || item.id || index"
                    class="relative"
                  >
                    <button
                      v-if="activeTab === 'articles' && item.id"
                      type="button"
                      class="absolute right-3 top-3 z-10 inline-flex h-9 w-9 items-center justify-center rounded-full border border-white/80 bg-white/95 text-rose-500 shadow-sm transition hover:-translate-y-0.5 hover:bg-white"
                      :disabled="Boolean(deletePendingMap[item.id])"
                      title="删除内容"
                      @click="openDeleteConfirm(item)"
                    >
                      <AppIcon name="delete" class="text-[18px]" />
                    </button>
                    <CommunityArticleCard
                      :item="item"
                      :article-link="resolveItemLink(item)"
                      :comment-link="{ path: resolveItemLink(item), hash: '#comments' }"
                      :like-pending="Boolean(likePendingMap[item.id || item.articleId])"
                      @toggle-like="updateLikeState"
                    />
                  </div>
                </div>

                <div v-if="activeTabLoadingMore" class="grid gap-5 md:grid-cols-2">
                  <div class="h-[280px] animate-pulse rounded-[28px] bg-slate-100"></div>
                  <div class="h-[280px] animate-pulse rounded-[28px] bg-slate-100"></div>
                </div>

                <div ref="contentLoadAnchor" class="h-3"></div>
                <p v-if="activeTabHasMore" class="text-center text-sm text-slate-400">
                  继续下滑加载更多内容
                </p>
              </div>

              <div v-else-if="activeTabLoading" class="grid gap-5 md:grid-cols-2">
                <div class="h-[280px] animate-pulse rounded-[28px] bg-slate-100"></div>
                <div class="h-[280px] animate-pulse rounded-[28px] bg-slate-100"></div>
              </div>

              <AppStateBlock
                v-else
                icon="movie"
                :title="loadFailed ? '主页内容加载失败' : '当前分组还没有内容'"
                :message="loadFailed
                  ? '用户聚合接口当前不可用，可以稍后重新进入页面。'
                  : '继续创作、收藏或点赞后，这里会继续按滚动节奏加载真实内容。'"
              />
            </div>
          </AppSurfaceCard>

          <AppStateBlock
            icon="movie"
            title="把主页内容继续扩展为创作工作流"
            message="下一步你可以把文章摘要重新组织为视频精品、发起学习小组协作，或者把个人资料完善为更完整的创作者名片。"
            action-label="前往发布视频"
            @action="router.push('/creator/video')"
          />
        </div>
      </div>
    </template>

    <UserRelationDialog
      :open="relationDialogOpen"
      :title="relationDialogTitle"
      :items="relationDialogItems"
      :loading="relationDialogLoading"
      :loading-more="relationDialogLoadingMore"
      :error-message="relationDialogError"
      :has-more="relationDialogHasMore"
      @close="closeRelationDialog"
      @load-more="loadRelationDialogPage()"
    />

    <div
      v-if="deleteConfirmOpen && deleteTargetItem"
      class="fixed inset-0 z-[70] flex items-center justify-center bg-slate-950/42 px-4 py-6"
      @click="closeDeleteConfirm"
    >
      <div
        class="w-full max-w-[440px] rounded-[28px] border border-slate-200 bg-white p-5 shadow-2xl shadow-slate-900/15"
        @click.stop
      >
        <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Delete</p>
        <h4 class="mt-2 text-xl font-black text-slate-900">确定删除这条内容吗？</h4>
        <p class="mt-3 text-sm leading-7 text-slate-500">
          删除后，这条已发布内容会从你的主页和详情页里移除。
        </p>
        <div class="mt-5 rounded-[20px] bg-slate-50/80 px-4 py-3 text-sm font-semibold text-slate-700">
          {{ deleteTargetItem.title }}
        </div>
        <div class="mt-5 flex justify-end gap-3">
          <button
            type="button"
            class="rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600"
            :disabled="Boolean(deletePendingMap[deleteTargetItem.id])"
            @click="closeDeleteConfirm"
          >
            取消
          </button>
          <button
            type="button"
            class="rounded-full bg-rose-500 px-4 py-2 text-sm font-black text-white disabled:opacity-60"
            :disabled="Boolean(deletePendingMap[deleteTargetItem.id])"
            @click="removeOwnedContent"
          >
            {{ deletePendingMap[deleteTargetItem.id] ? '删除中...' : '确认删除' }}
          </button>
        </div>
      </div>
    </div>
  </section>
</template>
