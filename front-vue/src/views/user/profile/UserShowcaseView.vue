<script setup>
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { followUser, getFollowStatus, getUserFollowers, getUserFollowing, unfollowUser } from '../../../api/user'
import { useToast } from '../../../composables/useToast'
import { checkBatchContentStatus, toggleContentLike } from '../../../shared/api/content'
import { getUserShowcase } from '../../../shared/api/userExperience'
import AppUserAvatar from '../../../shared/components/AppUserAvatar.vue'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppStateBlock from '../../../shared/components/AppStateBlock.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'
import CommunityArticleCard from '../community/components/CommunityArticleCard.vue'
import UserRelationDialog from './components/UserRelationDialog.vue'
import { hasToken } from '../shared/session'

const route = useRoute()
const router = useRouter()
const { success, warning, error: toastError } = useToast()

const createEmptyPageData = () => ({
  viewerId: 0,
  profile: {
    userId: null,
    nickname: '用户主页',
    avatar: '',
    badge: '社区作者',
    highlight: '',
    headline: '这里会展示该用户的公开资料与作品。',
    bio: '',
    location: '',
    level: '',
    stats: []
  },
  interestTags: [],
  achievements: [],
  tabs: [],
  content: {
    works: [],
    collections: []
  }
})

const remoteData = ref(createEmptyPageData())
const loading = ref(true)
const loadFailed = ref(false)
const activeTab = ref('works')
const followLoading = ref(false)
const isFollowing = ref(false)
const likePendingMap = ref({})
const relationDialogOpen = ref(false)
const relationDialogType = ref('following')
const relationDialogItems = ref([])
const relationDialogLoading = ref(false)
const relationDialogLoadingMore = ref(false)
const relationDialogError = ref('')
const relationDialogPage = ref(1)
const relationDialogHasMore = ref(false)

const normalizeProfile = (profile = {}) => ({
  userId: profile.userId ?? null,
  nickname: String(profile.nickname || '用户主页'),
  avatar: String(profile.avatar || ''),
  badge: String(profile.badge || '社区作者'),
  highlight: String(profile.highlight || ''),
  headline: String(profile.headline || '这里会展示该用户的公开资料与作品。'),
  bio: String(profile.bio || ''),
  location: String(profile.location || ''),
  level: String(profile.level || ''),
  stats: Array.isArray(profile.stats) ? profile.stats : []
})

const normalizeTab = (item = {}, fallbackKey = 'works') => ({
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
  key: item.key || `showcase-${index}`,
  id: item.id ?? item.articleId ?? null,
  articleId: item.articleId ?? item.id ?? null,
  to: item.to || '',
  tone: item.tone || 'primary',
  accent: item.accent || item.tone || 'primary',
  badge: item.badge || item.category || item.meta || '内容',
  category: item.category || item.meta || '内容',
  title: item.title || '未命名作品',
  summary: item.summary || item.description || item.excerpt || '这条内容暂时还没有摘要。',
  description: item.description || item.summary || item.excerpt || '这条内容暂时还没有摘要。',
  stats: Array.isArray(item.stats) ? item.stats : [],
  authorName: item.authorName || item.author || '智学作者',
  author: item.author || item.authorName || '智学作者',
  authorId: item.authorId ?? null,
  authorAvatar: item.authorAvatar || item.avatar || '',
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
  time: item.time || item.timeLabel || item.meta || ''
})

const normalizePayload = (payload = {}) => ({
  viewerId: Number(payload.viewerId || 0),
  profile: normalizeProfile(payload.profile),
  interestTags: Array.isArray(payload.interestTags) ? payload.interestTags : [],
  achievements: Array.isArray(payload.achievements) ? payload.achievements : [],
  tabs: Array.isArray(payload.tabs) ? payload.tabs.map((item) => normalizeTab(item)) : [],
  content: {
    works: (Array.isArray(payload?.content?.works) ? payload.content.works : []).map((item, index) =>
      normalizeCard(item, index)
    ),
    collections: (Array.isArray(payload?.content?.collections) ? payload.content.collections : []).map((item, index) =>
      normalizeCard(item, index)
    )
  }
})

const syncActiveTab = () => {
  const validKeys = remoteData.value.tabs.map((item) => item.key)
  if (!validKeys.length) {
    activeTab.value = 'works'
    return
  }

  if (!validKeys.includes(activeTab.value)) {
    activeTab.value = validKeys[0]
  }
}

const activeItems = computed(() => remoteData.value.content[activeTab.value] || [])
const isOwner = computed(() => {
  const viewerId = String(remoteData.value.viewerId || '')
  const profileId = String(remoteData.value.profile.userId || route.params.userId || '')
  return viewerId !== '' && profileId !== '' && viewerId === profileId
})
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
  const userId = remoteData.value.profile.userId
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
  if (!isOwner.value || (type !== 'following' && type !== 'followers')) {
    return
  }

  relationDialogType.value = type
  relationDialogOpen.value = true
  await loadRelationDialogPage({ reset: true })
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

  return '/groups'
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

  const articleIds = [...remoteData.value.content.works, ...remoteData.value.content.collections]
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

    remoteData.value = {
      ...remoteData.value,
      content: {
        ...remoteData.value.content,
        works: mapItemsWithLikeState(remoteData.value.content.works, likedMap),
        collections: mapItemsWithLikeState(remoteData.value.content.collections, likedMap)
      }
    }
  } catch {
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

    item.isLiked = nextLiked
    item.likeCount = normalizeCount(nextLikeCount)
    item.likes = formatCompactCount(item.likeCount)
    success(nextLiked ? '已点赞这条内容' : '已取消点赞')
  } catch (error) {
    toastError(error.message || '点赞失败，请稍后重试')
  } finally {
    delete likePendingMap.value[articleId]
  }
}

const loadFollowStatus = async (userId) => {
  if (!hasToken() || isOwner.value) {
    isFollowing.value = false
    return
  }

  try {
    const payload = await getFollowStatus(userId)
    isFollowing.value = Boolean(
      payload?.isFollowing ?? payload?.isFollowed ?? payload?.followed ?? payload === true
    )
  } catch {
    isFollowing.value = false
  }
}

const loadShowcase = async (userId) => {
  loading.value = true
  loadFailed.value = false

  try {
    const payload = await getUserShowcase(userId)
    remoteData.value = normalizePayload(payload)
    await applyContentLikeStatus()
  } catch (error) {
    remoteData.value = createEmptyPageData()
    loadFailed.value = true
    toastError(error.message || '用户展示页加载失败')
  } finally {
    syncActiveTab()
    await loadFollowStatus(userId)
    loading.value = false
  }
}

const toggleFollowState = async () => {
  const userId = route.params.userId
  if (!hasToken()) {
    warning('请先登录后再关注用户')
    router.push('/login')
    return
  }

  if (isOwner.value) {
    return
  }

  followLoading.value = true
  try {
    if (isFollowing.value) {
      await unfollowUser(userId)
      isFollowing.value = false
      success('已取消关注')
    } else {
      await followUser(userId)
      isFollowing.value = true
      success('关注成功')
    }

    await loadShowcase(userId)
  } catch (error) {
    toastError(error.message || '关注状态更新失败')
  } finally {
    followLoading.value = false
  }
}

watch(
  () => route.params.userId,
  async (userId) => {
    await loadShowcase(userId)
  },
  { immediate: true }
)
</script>

<template>
  <section class="mx-auto max-w-[1240px] space-y-6">
    <div v-if="loading" class="grid gap-5 xl:grid-cols-[292px_minmax(0,1fr)]">
      <div class="h-[460px] animate-pulse rounded-[28px] bg-slate-100"></div>
      <div class="h-[460px] animate-pulse rounded-[28px] bg-slate-100"></div>
    </div>

    <template v-else>
      <AppSurfaceCard variant="tint" padding="lg" class="relative overflow-hidden">
        <div class="absolute inset-0 bg-[radial-gradient(circle_at_top_right,rgba(18,216,255,0.22),transparent_26%),linear-gradient(135deg,rgba(21,87,255,0.08),rgba(255,255,255,0.94))]"></div>
        <div class="relative z-10 flex flex-col gap-5 xl:flex-row xl:items-end xl:justify-between">
          <div class="flex flex-col gap-4 md:flex-row md:items-end">
            <AppUserAvatar
              :src="remoteData.profile.avatar"
              :alt="remoteData.profile.nickname"
              :fallback="remoteData.profile.nickname"
              class="h-24 w-24 rounded-[26px] text-[1.7rem] shadow-xl shadow-blue-500/15 md:h-32 md:w-32"
            />
            <div class="space-y-4">
              <div class="flex flex-wrap items-center gap-3">
                <h1 class="text-[2rem] font-black tracking-tight text-slate-900 md:text-[2.35rem]">
                  {{ remoteData.profile.nickname }}
                </h1>
                <span class="sl-chip sl-chip--primary">{{ remoteData.profile.badge }}</span>
                <span v-if="remoteData.profile.highlight" class="sl-chip sl-chip--cyan">
                  {{ remoteData.profile.highlight }}
                </span>
              </div>
              <p class="max-w-3xl text-sm leading-6 text-slate-500 md:text-[15px]">
                {{ remoteData.profile.headline }}
              </p>
              <p
                v-if="remoteData.profile.bio && remoteData.profile.bio !== remoteData.profile.headline"
                class="max-w-3xl text-sm leading-6 text-slate-400"
              >
                {{ remoteData.profile.bio }}
              </p>
              <div class="flex flex-wrap gap-3">
                <span v-if="remoteData.profile.level" class="sl-chip sl-chip--orange">{{ remoteData.profile.level }}</span>
                <span class="sl-chip sl-chip--neutral">用户 ID #{{ route.params.userId }}</span>
              </div>
            </div>
          </div>

          <div class="flex flex-wrap gap-3">
            <button
              v-if="!isOwner"
              type="button"
              class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-4 py-2.5 text-[13px] font-bold text-white shadow-lg shadow-slate-900/10 hover:-translate-y-0.5 disabled:opacity-65"
              :disabled="followLoading"
              @click="toggleFollowState"
            >
              <AppIcon :name="isFollowing ? 'person_remove' : 'person_add'" class="text-[18px]" />
              <span>{{ followLoading ? '处理中...' : (isFollowing ? '取消关注' : '关注 TA') }}</span>
            </button>
            <button
              v-if="!isOwner"
              type="button"
              class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2.5 text-[13px] font-bold text-slate-700 hover:-translate-y-0.5"
              @click="router.push({
                path: '/messages',
                query: {
                  tab: 'private',
                  kind: 'private',
                  id: String(route.params.userId),
                  name: remoteData.profile.nickname,
                  intro: remoteData.profile.headline
                }
              })"
            >
              <AppIcon name="chat_bubble" class="text-[18px]" />
              <span>进入私聊</span>
            </button>
          </div>
        </div>
      </AppSurfaceCard>

      <div class="grid gap-5 xl:grid-cols-[292px_minmax(0,1fr)]">
        <aside class="space-y-5">
          <AppSurfaceCard variant="strong" padding="md">
            <AppSectionHeading
              eyebrow="Public Stats"
              title="公开影响力"
              description="公开主页更适合强调身份、社群贡献与代表作品，不再使用登录用户专属侧栏。"
            />
            <div class="mt-6 sl-stat-grid">
              <template v-for="item in remoteData.profile.stats" :key="item.label">
                <button
                  v-if="isOwner && resolveRelationType(item)"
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
              eyebrow="Open Tags"
              title="公开标签"
              description="这些标签由真实资料和已发布内容聚合而成。"
            />
            <div v-if="remoteData.interestTags.length" class="mt-5 flex flex-wrap gap-2">
              <span
                v-for="tag in remoteData.interestTags"
                :key="tag"
                class="rounded-full border border-cyan-100 bg-cyan-50/70 px-3 py-1.5 text-[11px] font-bold text-cyan-700"
              >
                {{ tag }}
              </span>
            </div>
            <p v-else class="mt-5 rounded-[18px] bg-slate-50 p-3 text-sm leading-6 text-slate-500">
              当前还没有足够的公开内容来生成标签。
            </p>
          </AppSurfaceCard>

          <AppSurfaceCard variant="strong" padding="md">
            <AppSectionHeading
              eyebrow="Community Footprint"
              title="社区足迹"
              description="强调创作者在社区里留下的成果与持续性。"
            />
            <div class="mt-5 space-y-4">
              <div
                v-for="item in remoteData.achievements"
                :key="item.title"
                class="flex items-start gap-3 rounded-[18px] bg-slate-50 p-3"
              >
                <span class="inline-flex h-10 w-10 items-center justify-center rounded-2xl bg-white text-cyan-700 shadow-sm">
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

        <AppSurfaceCard variant="strong" padding="md">
          <div class="flex flex-col gap-4">
            <AppSectionHeading
              eyebrow="Showcase Shelf"
              title="公开内容展示"
              description="这里直接承接 `/api/user/{id}/showcase` 的真实聚合结果，展示该用户公开发布和公开收藏的内容。"
            />

            <div class="flex flex-wrap gap-2 border-b border-slate-100 pb-3.5">
              <button
                v-for="tab in remoteData.tabs"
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

            <div v-if="activeItems.length" class="grid gap-5 md:grid-cols-2">
              <CommunityArticleCard
                v-for="(item, index) in activeItems"
                :key="item.key || item.id || index"
                :item="item"
                :article-link="resolveItemLink(item)"
                :comment-link="{ path: resolveItemLink(item), hash: '#comments' }"
                :like-pending="Boolean(likePendingMap[item.id || item.articleId])"
                @toggle-like="updateLikeState"
              />
            </div>

            <AppStateBlock
              v-else
              icon="collections_bookmark"
              :title="loadFailed ? '用户展示页加载失败' : '这个分组还没有公开内容'"
              :message="loadFailed
                ? '展示聚合接口当前不可用，可以稍后再试。'
                : '该用户公开的作品或收藏暂时还没有显示在这里。'"
            />
          </div>
        </AppSurfaceCard>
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
  </section>
</template>
