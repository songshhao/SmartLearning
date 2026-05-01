<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import DOMPurify from 'dompurify'
import { marked } from 'marked'
import {
  batchDeleteAdminArticle,
  batchReviewAdminArticle,
  deleteAdminArticle,
  getAdminArticleDetail,
  getAdminArticleList,
  reviewAdminArticle
} from '../../../api/admin'
import { useToast } from '../../../composables/useToast'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'
import AppUserAvatar from '../../../shared/components/AppUserAvatar.vue'
import { normalizeMediaAssetUrl } from '../../../utils/mediaAssets'
import { normalizeArticleRichTextHtmlImages } from '../../../utils/articleRichText'

const { success, warning, info } = useToast()

const createEmptyStats = () => ({
  pendingTotal: 0,
  approvedTotal: 0,
  rejectedTotal: 0,
  todaySubmittedTotal: 0,
  todayReviewedTotal: 0
})

const loading = ref(true)
const detailLoading = ref(false)
const actionLoading = ref(false)
const keyword = ref('')
const filterStatus = ref('all')
const page = ref(1)
const size = ref(10)
const total = ref(0)
const articles = ref([])
const selectedIds = ref([])
const articleDetail = ref(null)
const activeArticleId = ref(null)
const stats = ref(createEmptyStats())
const isPreviewDialogOpen = ref(false)
const pendingRealtimeRefresh = ref(false)
let realtimeRefreshTimer = null

const normalizeArticle = (item = {}) => ({
  id: item.id,
  title: item.title || '未命名内容',
  author: item.author || '未知作者',
  type: item.type || '未分类',
  mediaType: item.mediaType || 'text',
  cover: item.cover || '',
  videoUrl: item.videoUrl || '',
  status: item.status || 'pending',
  date: item.date || '',
  tags: Array.isArray(item.tags) ? item.tags : []
})

const reviewPriorityRank = (status) => {
  const normalizedStatus = String(status || '').trim().toLowerCase()
  if (normalizedStatus === 'pending') {
    return 0
  }
  if (normalizedStatus === 'approved') {
    return 1
  }
  if (normalizedStatus === 'rejected') {
    return 2
  }
  return 3
}

const reviewDateRank = (value) => Date.parse(String(value || '').trim().replace(' ', 'T')) || 0

const sortReviewArticles = (items = []) => {
  return [...items].sort((left, right) => {
    const rankDiff = reviewPriorityRank(left?.status) - reviewPriorityRank(right?.status)
    if (rankDiff !== 0) {
      return rankDiff
    }

    const leftTime = reviewDateRank(left?.date)
    const rightTime = reviewDateRank(right?.date)
    if (leftTime !== rightTime) {
      return rightTime - leftTime
    }

    return Number(right?.id || 0) - Number(left?.id || 0)
  })
}

const normalizeArticleDetail = (item = {}) => {
  const base = normalizeArticle(item)
  return {
    ...base,
    userId: item.userId ?? item.authorId ?? null,
    content: item.content || '',
    summary: item.summary || '',
    summaryAi: item.summaryAi || '',
    authorAvatar: item.authorAvatar || '',
    authorOccupation: item.authorOccupation || item.authorTitle || item.authorRole || '内容创作者',
    authorLocation: item.authorLocation || item.location || item.region || item.province || '',
    imagesJson: item.imagesJson || '',
    coverUrl: normalizeMediaAssetUrl(item.coverUrl || item.cover || ''),
    mediaUrl: normalizeMediaAssetUrl(item.mediaUrl || item.videoUrl || ''),
    updateTime: item.updateTime || item.createTime || base.date || '',
    createTime: item.createTime || item.updateTime || base.date || '',
    viewCount: Number(item.viewCount || 0),
    likeCount: Number(item.likeCount || 0),
    collectCount: Number(item.collectCount || 0),
    shareCount: Number(item.shareCount || 0)
  }
}

const getAvatarFallback = (name) => {
  const value = String(name || '').trim()
  return value ? value.slice(0, 1).toUpperCase() : '作'
}

const stripRichText = (source = '') => {
  return String(source || '')
    .replace(/<[^>]+>/g, ' ')
    .replace(/[#>*`~_-]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
}

const renderRichText = (source) => {
  const nextSource = String(source || '').trim()
  if (!nextSource) {
    return '<p>暂无内容</p>'
  }

  const looksLikeHtml = /<\/?[a-z][\s\S]*>/i.test(nextSource)
  const rendered = looksLikeHtml
    ? nextSource
    : marked.parse(nextSource, { breaks: true, gfm: true })
  const safeHtml = DOMPurify.sanitize(typeof rendered === 'string' ? rendered : String(rendered || ''))
  return normalizeArticleRichTextHtmlImages(safeHtml, { origin: window.location.origin })
}

const formatTimeLabel = (value, fallback = '刚刚') => {
  if (!value) {
    return fallback
  }

  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return fallback
  }

  return date.toLocaleString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit'
  })
}

const statusLabel = (status) => (
  status === 'approved' ? '已通过' : status === 'rejected' ? '已驳回' : '待审核'
)

const statusClass = (status) => (
  status === 'approved'
    ? 'bg-emerald-50 text-emerald-600'
    : status === 'rejected'
      ? 'bg-rose-50 text-rose-600'
      : 'bg-amber-50 text-amber-600'
)

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / size.value)))
const allChecked = computed(() => articles.value.length > 0 && articles.value.every((item) => selectedIds.value.includes(item.id)))

const loadArticles = async () => {
  loading.value = true
  try {
    const payload = await getAdminArticleList({
      page: page.value,
      size: size.value,
      status: filterStatus.value,
      keyword: keyword.value.trim() || undefined
    })

    articles.value = sortReviewArticles(
      Array.isArray(payload?.records)
        ? payload.records.map(normalizeArticle)
        : []
    )
    total.value = Number(payload?.total || articles.value.length)
    page.value = Number(payload?.current || page.value)
    size.value = Number(payload?.size || size.value)
    stats.value = {
      pendingTotal: Number(payload?.pendingTotal || 0),
      approvedTotal: Number(payload?.approvedTotal || 0),
      rejectedTotal: Number(payload?.rejectedTotal || 0),
      todaySubmittedTotal: Number(payload?.todaySubmittedTotal || 0),
      todayReviewedTotal: Number(payload?.todayReviewedTotal || 0)
    }
  } catch (error) {
    articles.value = []
    total.value = 0
    stats.value = createEmptyStats()
    info(error.message || '加载内容列表失败')
  } finally {
    loading.value = false
  }

  const nextActive = articles.value.find((item) => item.id === activeArticleId.value) || articles.value[0] || null
  selectedIds.value = selectedIds.value.filter((id) => articles.value.some((item) => item.id === id))
  if (nextActive) {
    await openArticle(nextActive.id)
  } else {
    articleDetail.value = null
    activeArticleId.value = null
  }
}

const openArticle = async (articleId) => {
  activeArticleId.value = articleId
  detailLoading.value = true
  try {
    const payload = await getAdminArticleDetail(articleId)
    articleDetail.value = payload?.id ? normalizeArticleDetail(payload) : null
  } catch (error) {
    articleDetail.value = null
    info(error.message || '加载内容详情失败')
  } finally {
    detailLoading.value = false
  }
}

const toggleAll = (checked) => {
  selectedIds.value = checked ? articles.value.map((item) => item.id) : []
}

const toggleOne = (id, checked) => {
  if (checked) {
    if (!selectedIds.value.includes(id)) {
      selectedIds.value = [...selectedIds.value, id]
    }
    return
  }
  selectedIds.value = selectedIds.value.filter((item) => item !== id)
}

const updateLocalStatus = (ids, status) => {
  articles.value = articles.value.map((item) => (ids.includes(item.id) ? { ...item, status } : item))
  if (articleDetail.value && ids.includes(articleDetail.value.id)) {
    articleDetail.value = { ...articleDetail.value, status }
  }
}

const removeLocalArticles = (ids) => {
  articles.value = articles.value.filter((item) => !ids.includes(item.id))
  selectedIds.value = selectedIds.value.filter((item) => !ids.includes(item))
  if (articleDetail.value && ids.includes(articleDetail.value.id)) {
    articleDetail.value = null
    activeArticleId.value = null
  }
}

const reviewCurrent = async (approve) => {
  if (!articleDetail.value) {
    warning('请先选择一篇内容')
    return
  }

  actionLoading.value = true
  try {
    await reviewAdminArticle(articleDetail.value.id, approve, '')
    success(approve ? '已通过当前内容' : '已驳回当前内容')
    closePreviewDialog()
    await loadArticles()
  } catch (error) {
    updateLocalStatus([articleDetail.value.id], approve ? 'approved' : 'rejected')
    closePreviewDialog()
    info(error.message || '审核接口调用失败，已先在当前列表回显状态变化')
  } finally {
    actionLoading.value = false
  }
}

const reviewSelected = async (approve) => {
  if (!selectedIds.value.length) {
    warning('请先勾选需要处理的内容')
    return
  }

  actionLoading.value = true
  try {
    await batchReviewAdminArticle(selectedIds.value, approve, '')
    success(approve ? '批量通过成功' : '批量驳回成功')
    await loadArticles()
  } catch (error) {
    updateLocalStatus(selectedIds.value, approve ? 'approved' : 'rejected')
    info(error.message || '批量审核失败，已先在当前列表回显状态变化')
  } finally {
    actionLoading.value = false
  }
}

const removeCurrent = async () => {
  if (!articleDetail.value) {
    warning('请先选择一篇内容')
    return
  }

  actionLoading.value = true
  try {
    await deleteAdminArticle(articleDetail.value.id)
    success('内容已删除')
    closePreviewDialog()
    await loadArticles()
  } catch (error) {
    removeLocalArticles([articleDetail.value.id])
    closePreviewDialog()
    info(error.message || '删除接口调用失败，已先在当前列表移除该内容')
  } finally {
    actionLoading.value = false
  }
}

const removeSelected = async () => {
  if (!selectedIds.value.length) {
    warning('请先勾选需要删除的内容')
    return
  }

  actionLoading.value = true
  try {
    await batchDeleteAdminArticle(selectedIds.value)
    success('批量删除成功')
    await loadArticles()
  } catch (error) {
    removeLocalArticles(selectedIds.value)
    info(error.message || '批量删除失败，已先在当前列表移除选中内容')
  } finally {
    actionLoading.value = false
  }
}

const openPreviewDialog = () => {
  if (!articleDetail.value) {
    warning('请先选择一篇内容')
    return
  }

  isPreviewDialogOpen.value = true
}

const closePreviewDialog = () => {
  isPreviewDialogOpen.value = false
}

const statsCards = computed(() => ([
  { label: '待审核', value: stats.value.pendingTotal, tone: 'amber' },
  { label: '已通过', value: stats.value.approvedTotal, tone: 'emerald' },
  { label: '已驳回', value: stats.value.rejectedTotal, tone: 'rose' },
  { label: '今日提交 / 审核', value: `${stats.value.todaySubmittedTotal} / ${stats.value.todayReviewedTotal}`, tone: 'blue' }
]))

const toneClass = (tone) => ({
  amber: 'bg-amber-50 text-amber-600',
  emerald: 'bg-emerald-50 text-emerald-600',
  rose: 'bg-rose-50 text-rose-600',
  blue: 'bg-blue-50 text-blue-600'
}[tone] || 'bg-slate-100 text-slate-500')

const articleMetaLine = computed(() => {
  if (!articleDetail.value) {
    return ''
  }

  return [
    formatTimeLabel(articleDetail.value.createTime || articleDetail.value.updateTime, articleDetail.value.date || ''),
    articleDetail.value.authorLocation || articleDetail.value.authorOccupation
  ].filter(Boolean).join(' · ')
})

const renderedArticleContent = computed(() => renderRichText(articleDetail.value?.content))
const renderedSummaryAi = computed(() => renderRichText(articleDetail.value?.summaryAi))
const showSummary = computed(() => {
  const summary = String(articleDetail.value?.summary || '').trim()
  const contentText = stripRichText(articleDetail.value?.content || '')
  return Boolean(summary) && (!contentText || !contentText.startsWith(summary))
})
const showAiSummary = computed(() => Boolean(String(articleDetail.value?.summaryAi || '').trim()))
const showCoverImage = computed(() => {
  const coverUrl = String(articleDetail.value?.coverUrl || '').trim()
  const content = String(articleDetail.value?.content || '')
  return Boolean(coverUrl && !content.includes(coverUrl))
})
const showVideoPlayer = computed(() => (
  String(articleDetail.value?.mediaType || '').trim() === 'video' &&
  Boolean(String(articleDetail.value?.mediaUrl || '').trim())
))

const flushRealtimeRefresh = async () => {
  if (!pendingRealtimeRefresh.value || actionLoading.value) {
    return
  }

  pendingRealtimeRefresh.value = false
  await loadArticles()
}

const scheduleRealtimeRefresh = () => {
  pendingRealtimeRefresh.value = true
  if (realtimeRefreshTimer) {
    window.clearTimeout(realtimeRefreshTimer)
  }
  realtimeRefreshTimer = window.setTimeout(() => {
    flushRealtimeRefresh()
  }, 180)
}

const handleAdminReviewQueueUpdated = () => {
  scheduleRealtimeRefresh()
}

watch(actionLoading, (value) => {
  if (!value && pendingRealtimeRefresh.value) {
    scheduleRealtimeRefresh()
  }
})

onMounted(() => {
  loadArticles()
  if (typeof window !== 'undefined') {
    window.addEventListener('admin-review-queue-updated', handleAdminReviewQueueUpdated)
  }
})

onBeforeUnmount(() => {
  if (typeof window !== 'undefined') {
    window.removeEventListener('admin-review-queue-updated', handleAdminReviewQueueUpdated)
  }
  if (realtimeRefreshTimer) {
    window.clearTimeout(realtimeRefreshTimer)
    realtimeRefreshTimer = null
  }
})
</script>

<template>
  <section class="space-y-6">
    <AppSectionHeading
      eyebrow="Content Review"
      title="内容审核"
      description="把 new-front 的审核工作台重构成可筛选、可批量操作、可查看详情的管理端页面。"
    >
      <template #actions>
        <button type="button" class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600" @click="loadArticles">
          <AppIcon name="refresh" class="text-[18px]" />
          <span>刷新列表</span>
        </button>
      </template>
    </AppSectionHeading>

    <div class="grid gap-4 md:grid-cols-2 xl:grid-cols-4">
      <AppSurfaceCard v-for="item in statsCards" :key="item.label" variant="strong" padding="lg" class="space-y-3">
        <span class="inline-flex h-11 w-11 items-center justify-center rounded-2xl" :class="toneClass(item.tone)">
          <AppIcon name="insights" class="text-[20px]" />
        </span>
        <div>
          <p class="text-sm font-semibold text-slate-500">{{ item.label }}</p>
          <p class="mt-2 text-3xl font-black text-slate-900">{{ item.value }}</p>
        </div>
      </AppSurfaceCard>
    </div>

    <div class="grid gap-6 xl:grid-cols-[minmax(0,1fr)_360px]">
      <AppSurfaceCard variant="strong" padding="lg" class="space-y-5">
        <div class="flex flex-wrap items-center gap-3">
          <div class="min-w-[240px] flex-1">
            <input v-model="keyword" type="text" class="w-full rounded-2xl border-none bg-slate-100 px-4 py-3 text-sm text-slate-700 outline-none ring-0" placeholder="搜索标题或作者">
          </div>
          <select v-model="filterStatus" class="rounded-2xl border-none bg-slate-100 px-4 py-3 text-sm text-slate-700 outline-none ring-0">
            <option value="all">全部状态</option>
            <option value="pending">待审核</option>
            <option value="approved">已通过</option>
            <option value="rejected">已驳回</option>
          </select>
          <button type="button" class="rounded-2xl bg-slate-900 px-5 py-3 text-sm font-black text-white" @click="page = 1; loadArticles()">应用筛选</button>
        </div>

        <div class="flex flex-wrap items-center justify-between gap-3 rounded-[24px] bg-slate-50/80 p-4 text-sm">
          <span class="font-semibold text-slate-500">已选 {{ selectedIds.length }} 条</span>
          <div class="flex flex-wrap gap-2">
            <button type="button" class="rounded-full bg-emerald-50 px-4 py-2 font-black text-emerald-600" :disabled="actionLoading" @click="reviewSelected(true)">批量通过</button>
            <button type="button" class="rounded-full bg-amber-50 px-4 py-2 font-black text-amber-600" :disabled="actionLoading" @click="reviewSelected(false)">批量驳回</button>
            <button type="button" class="rounded-full bg-rose-50 px-4 py-2 font-black text-rose-600" :disabled="actionLoading" @click="removeSelected">批量删除</button>
          </div>
        </div>

        <div class="overflow-hidden rounded-[28px] border border-slate-100">
          <table class="min-w-full divide-y divide-slate-100 text-left text-sm">
            <thead class="bg-slate-50/90 text-slate-500">
              <tr>
                <th class="px-4 py-4">
                  <input type="checkbox" class="h-4 w-4 rounded border-slate-300 text-blue-600 focus:ring-blue-500/30" :checked="allChecked" @change="toggleAll($event.target.checked)">
                </th>
                <th class="px-4 py-4 font-black">标题</th>
                <th class="px-4 py-4 font-black">作者</th>
                <th class="px-4 py-4 font-black">类型</th>
                <th class="px-4 py-4 font-black">状态</th>
                <th class="px-4 py-4 font-black">时间</th>
              </tr>
            </thead>
            <tbody class="divide-y divide-slate-100 bg-white">
              <tr v-if="loading">
                <td colspan="6" class="px-4 py-8 text-center text-slate-500">加载中...</td>
              </tr>
              <tr v-for="article in articles" :key="article.id" class="cursor-pointer transition hover:bg-slate-50/80" :class="activeArticleId === article.id ? 'bg-blue-50/40' : ''" @click="openArticle(article.id)">
                <td class="px-4 py-4" @click.stop>
                  <input type="checkbox" class="h-4 w-4 rounded border-slate-300 text-blue-600 focus:ring-blue-500/30" :checked="selectedIds.includes(article.id)" @change="toggleOne(article.id, $event.target.checked)">
                </td>
                <td class="px-4 py-4">
                  <p class="max-w-[280px] truncate font-black text-slate-900">{{ article.title }}</p>
                  <p class="mt-1 text-xs text-slate-500">{{ article.tags.join(' / ') || '暂无标签' }}</p>
                </td>
                <td class="px-4 py-4 text-slate-600">{{ article.author }}</td>
                <td class="px-4 py-4 text-slate-600">{{ article.type }}</td>
                <td class="px-4 py-4">
                  <span class="inline-flex rounded-full px-3 py-1 text-xs font-black" :class="statusClass(article.status)">{{ statusLabel(article.status) }}</span>
                </td>
                <td class="px-4 py-4 text-slate-500">{{ article.date }}</td>
              </tr>
              <tr v-if="!loading && articles.length === 0">
                <td colspan="6" class="px-4 py-8 text-center text-slate-500">暂无符合条件的内容</td>
              </tr>
            </tbody>
          </table>
        </div>

        <div class="flex items-center justify-between gap-4 text-sm text-slate-500">
          <span>第 {{ page }} / {{ totalPages }} 页，共 {{ total }} 条</span>
          <div class="flex gap-2">
            <button type="button" class="rounded-full border border-slate-200 bg-white px-4 py-2 font-semibold disabled:opacity-50" :disabled="page <= 1" @click="page -= 1; loadArticles()">上一页</button>
            <button type="button" class="rounded-full border border-slate-200 bg-white px-4 py-2 font-semibold disabled:opacity-50" :disabled="page >= totalPages" @click="page += 1; loadArticles()">下一页</button>
          </div>
        </div>
      </AppSurfaceCard>

      <AppSurfaceCard variant="strong" padding="lg" class="space-y-5">
        <div>
          <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Detail</p>
          <h3 class="mt-2 text-xl font-black text-slate-900">审核详情</h3>
        </div>

        <div v-if="detailLoading" class="h-64 animate-pulse rounded-[24px] bg-slate-100"></div>
        <template v-else-if="articleDetail">
          <div class="space-y-4">
            <div class="rounded-[24px] border border-slate-100 bg-slate-50/80 p-4">
              <div class="flex items-start gap-3">
                <AppUserAvatar
                  :src="articleDetail.authorAvatar"
                  :alt="articleDetail.author"
                  :fallback="getAvatarFallback(articleDetail.author)"
                  class="h-12 w-12 rounded-full text-sm"
                />
                <div class="min-w-0 flex-1">
                  <div class="flex flex-wrap items-center justify-between gap-2">
                    <p class="truncate text-base font-black text-slate-900">{{ articleDetail.title }}</p>
                    <span class="inline-flex rounded-full px-3 py-1 text-xs font-black" :class="statusClass(articleDetail.status)">
                      {{ statusLabel(articleDetail.status) }}
                    </span>
                  </div>
                  <p class="mt-1 text-sm font-semibold text-slate-600">{{ articleDetail.author }}</p>
                  <p class="mt-1 text-xs text-slate-400">{{ articleMetaLine }}</p>
                </div>
              </div>
            </div>

            <div class="grid grid-cols-2 gap-3 text-sm">
              <div class="rounded-[20px] bg-slate-50/80 p-4">
                <p class="text-xs font-semibold text-slate-400">阅读</p>
                <p class="mt-2 text-xl font-black text-slate-900">{{ articleDetail.viewCount }}</p>
              </div>
              <div class="rounded-[20px] bg-slate-50/80 p-4">
                <p class="text-xs font-semibold text-slate-400">点赞</p>
                <p class="mt-2 text-xl font-black text-slate-900">{{ articleDetail.likeCount }}</p>
              </div>
              <div class="rounded-[20px] bg-slate-50/80 p-4">
                <p class="text-xs font-semibold text-slate-400">收藏</p>
                <p class="mt-2 text-xl font-black text-slate-900">{{ articleDetail.collectCount }}</p>
              </div>
              <div class="rounded-[20px] bg-slate-50/80 p-4">
                <p class="text-xs font-semibold text-slate-400">分享</p>
                <p class="mt-2 text-xl font-black text-slate-900">{{ articleDetail.shareCount }}</p>
              </div>
            </div>

            <div class="space-y-3 rounded-[24px] border border-slate-100 bg-slate-50/80 p-4">
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Review Action</p>
              <button
                type="button"
                class="inline-flex w-full items-center justify-center gap-2 rounded-2xl border border-slate-200 bg-white px-4 py-3 text-sm font-black text-slate-700 transition hover:-translate-y-0.5"
                @click="openPreviewDialog"
              >
                <AppIcon name="fullscreen" class="text-[18px]" />
                <span>沉浸预览</span>
              </button>
              <div class="grid grid-cols-1 gap-3">
                <button type="button" class="rounded-2xl bg-emerald-500 px-4 py-3 text-sm font-black text-white" :disabled="actionLoading" @click="reviewCurrent(true)">通过内容</button>
                <button type="button" class="rounded-2xl bg-amber-500 px-4 py-3 text-sm font-black text-white" :disabled="actionLoading" @click="reviewCurrent(false)">驳回内容</button>
                <button type="button" class="rounded-2xl bg-rose-500 px-4 py-3 text-sm font-black text-white" :disabled="actionLoading" @click="removeCurrent">删除内容</button>
              </div>
            </div>
          </div>
        </template>
        <div v-else class="rounded-[24px] bg-slate-50/80 p-6 text-sm leading-7 text-slate-500">请选择左侧内容查看详情。</div>
      </AppSurfaceCard>
    </div>

    <div
      v-if="isPreviewDialogOpen && articleDetail"
      class="fixed inset-0 z-50 bg-slate-950/32"
      @click="closePreviewDialog"
    >
      <div
        class="mx-auto flex h-full max-w-[1480px] items-stretch gap-5 px-4 py-4 xl:px-6"
        @click.stop
      >
        <div class="min-w-0 flex-1 overflow-hidden rounded-[32px] border border-slate-200/80 bg-white shadow-lg shadow-slate-900/8">
          <div class="flex items-center justify-between border-b border-slate-100 px-5 py-4">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Preview</p>
              <h3 class="mt-1 text-lg font-black text-slate-900">沉浸式审核预览</h3>
            </div>
            <button
              type="button"
              class="inline-flex h-10 w-10 items-center justify-center rounded-full border border-slate-200 bg-white text-slate-500 transition hover:bg-slate-50 hover:text-slate-900"
              @click="closePreviewDialog"
            >
              <AppIcon name="close" class="text-[18px]" />
            </button>
          </div>

          <div class="h-[calc(100vh-7.5rem)] overflow-y-auto overscroll-contain px-5 py-5 [scrollbar-gutter:stable] [contain:layout_paint] xl:px-7">
            <article class="mx-auto max-w-[920px] space-y-5">
              <div class="flex flex-wrap items-start justify-between gap-3 rounded-[24px] border border-slate-100 bg-slate-50/80 p-4">
                <div class="min-w-0 flex items-start gap-3">
                  <AppUserAvatar
                    :src="articleDetail.authorAvatar"
                    :alt="articleDetail.author"
                    :fallback="getAvatarFallback(articleDetail.author)"
                    class="h-12 w-12 rounded-full text-sm"
                  />
                  <div class="min-w-0">
                    <p class="truncate text-base font-black text-slate-900">{{ articleDetail.author }}</p>
                    <p class="mt-1 text-sm text-slate-500">{{ articleMetaLine }}</p>
                  </div>
                </div>
                <span class="inline-flex rounded-full px-3 py-1 text-xs font-black" :class="statusClass(articleDetail.status)">
                  {{ statusLabel(articleDetail.status) }}
                </span>
              </div>

              <div class="space-y-5 rounded-[28px] border border-slate-100 bg-white p-6">
                <div class="space-y-4 border-b border-slate-100 pb-5">
                  <div class="flex flex-wrap items-center gap-2">
                    <span class="inline-flex rounded-full bg-blue-50 px-2.5 py-1 text-xs font-black text-blue-600">
                      {{ articleDetail.type }}
                    </span>
                    <span
                      v-if="String(articleDetail.mediaType || '').trim() === 'video'"
                      class="inline-flex rounded-full bg-violet-50 px-2.5 py-1 text-xs font-black text-violet-600"
                    >
                      视频内容
                    </span>
                  </div>
                  <h4 class="text-[2rem] font-black leading-tight tracking-tight text-slate-900 xl:text-[2.45rem]">
                    {{ articleDetail.title }}
                  </h4>
                  <p v-if="showSummary" class="text-[15px] leading-8 text-slate-600">
                    {{ articleDetail.summary }}
                  </p>
                  <div v-if="articleDetail.tags.length" class="flex flex-wrap gap-2">
                    <span
                      v-for="tag in articleDetail.tags"
                      :key="tag"
                      class="rounded-full bg-slate-100 px-3 py-1 text-xs font-semibold text-slate-500"
                    >
                      {{ tag }}
                    </span>
                  </div>
                </div>

                <!-- eslint-disable vue/no-v-html -->
                <div
                  class="prose prose-slate max-w-none [content-visibility:auto] [contain-intrinsic-size:1px_1200px] prose-headings:font-black prose-p:leading-8 prose-li:leading-7"
                  v-html="renderedArticleContent"
                ></div>
                <!-- eslint-enable vue/no-v-html -->

                <div
                  v-if="showVideoPlayer"
                  class="overflow-hidden rounded-[24px] border border-slate-200 bg-slate-950"
                >
                  <video
                    :src="articleDetail.mediaUrl"
                    class="aspect-video w-full"
                    controls
                    preload="metadata"
                  ></video>
                </div>

                <div
                  v-if="showCoverImage"
                  class="overflow-hidden rounded-[24px] border border-slate-200 bg-slate-50"
                >
                  <img
                    :src="articleDetail.coverUrl"
                    :alt="articleDetail.title"
                    class="max-h-[640px] w-full object-cover"
                  >
                </div>

                <div
                  v-if="showAiSummary"
                  class="space-y-3 rounded-[22px] border border-blue-100 bg-blue-50/70 p-5"
                >
                  <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">AI 摘要</p>
                  <!-- eslint-disable vue/no-v-html -->
                  <div
                    class="prose prose-slate max-w-none rounded-[18px] bg-white p-4 prose-p:leading-7 prose-li:leading-7"
                    v-html="renderedSummaryAi"
                  ></div>
                  <!-- eslint-enable vue/no-v-html -->
                </div>

                <div class="grid grid-cols-2 gap-3 border-t border-slate-100 pt-4 text-sm md:grid-cols-4">
                  <div class="rounded-[20px] bg-slate-50/80 p-4">
                    <p class="text-xs font-semibold text-slate-400">阅读</p>
                    <p class="mt-2 text-xl font-black text-slate-900">{{ articleDetail.viewCount }}</p>
                  </div>
                  <div class="rounded-[20px] bg-slate-50/80 p-4">
                    <p class="text-xs font-semibold text-slate-400">点赞</p>
                    <p class="mt-2 text-xl font-black text-slate-900">{{ articleDetail.likeCount }}</p>
                  </div>
                  <div class="rounded-[20px] bg-slate-50/80 p-4">
                    <p class="text-xs font-semibold text-slate-400">收藏</p>
                    <p class="mt-2 text-xl font-black text-slate-900">{{ articleDetail.collectCount }}</p>
                  </div>
                  <div class="rounded-[20px] bg-slate-50/80 p-4">
                    <p class="text-xs font-semibold text-slate-400">分享</p>
                    <p class="mt-2 text-xl font-black text-slate-900">{{ articleDetail.shareCount }}</p>
                  </div>
                </div>
              </div>
            </article>
          </div>
        </div>

        <aside class="hidden w-[340px] shrink-0 xl:block">
          <div class="sticky top-0 space-y-4 rounded-[32px] border border-slate-200/80 bg-white p-5 shadow-lg shadow-slate-900/8">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Review Action</p>
              <h3 class="mt-2 text-xl font-black text-slate-900">边看边审</h3>
            </div>

            <div class="rounded-[22px] border border-slate-100 bg-slate-50/80 p-4">
              <p class="text-sm font-semibold text-slate-500">当前状态</p>
              <span class="mt-3 inline-flex rounded-full px-3 py-1 text-xs font-black" :class="statusClass(articleDetail.status)">
                {{ statusLabel(articleDetail.status) }}
              </span>
            </div>

            <div class="grid grid-cols-1 gap-3">
              <button type="button" class="rounded-2xl bg-emerald-500 px-4 py-3 text-sm font-black text-white" :disabled="actionLoading" @click="reviewCurrent(true)">通过内容</button>
              <button type="button" class="rounded-2xl bg-amber-500 px-4 py-3 text-sm font-black text-white" :disabled="actionLoading" @click="reviewCurrent(false)">驳回内容</button>
              <button type="button" class="rounded-2xl bg-rose-500 px-4 py-3 text-sm font-black text-white" :disabled="actionLoading" @click="removeCurrent">删除内容</button>
              <button
                type="button"
                class="rounded-2xl border border-slate-200 bg-white px-4 py-3 text-sm font-black text-slate-700 transition hover:-translate-y-0.5"
                @click="closePreviewDialog"
              >
                关闭预览
              </button>
            </div>
          </div>
        </aside>
      </div>
    </div>
  </section>
</template>
