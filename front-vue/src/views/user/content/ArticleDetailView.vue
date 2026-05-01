<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { onBeforeRouteLeave, RouterLink, useRoute, useRouter } from 'vue-router'
import DOMPurify from 'dompurify'
import { marked } from 'marked'
import { followUser, getFollowStatus, unfollowUser } from '../../../api/user'
import { useAuth } from '../../../composables/useAuth'
import { useToast } from '../../../composables/useToast'
import {
  createContentComment,
  getContentComments,
  likeContentComment,
  unlikeContentComment
} from '../../../shared/api/comment'
import {
  checkBatchContentStatus,
  deleteContent,
  getContentDetail,
  recordContentView,
  recordContentViewKeepalive,
  shareContent,
  toggleContentCollect,
  toggleContentLike
} from '../../../shared/api/content'
import { getMessageOverview, sendGroupMessage, sendPrivateMessage } from '../../../shared/api/messaging'
import AppUserAvatar from '../../../shared/components/AppUserAvatar.vue'
import AppStateBlock from '../../../shared/components/AppStateBlock.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'
import { sanitizeArticleAiSummary, shouldShowArticleAiSummary } from '../../../utils/articleDetail'
import { normalizeMediaAssetUrl } from '../../../utils/mediaAssets'
import { normalizeArticleRichTextHtmlImages } from '../../../utils/articleRichText'
import { getAvatarFallback, hasToken, readStoredUser } from '../shared/session'

const route = useRoute()
const router = useRouter()
const { success, info, warning } = useToast()
const { requireAuthForAction, handleAuthError } = useAuth()

const loading = ref(true)
const loadingComments = ref(false)
const notFound = ref(false)
const currentArticle = ref(null)
const comments = ref([])
const commentDraft = ref('')
const commentsSectionRef = ref(null)
const commentComposerRef = ref(null)
const replyTarget = ref(null)
const isAuthorFollowed = ref(false)
const followLoading = ref(false)
const deletingArticle = ref(false)
const deleteConfirmOpen = ref(false)
const forwardDialogOpen = ref(false)
const forwardTargetsLoading = ref(false)
const forwardSendingKey = ref('')
const forwardGroups = ref([])
const forwardFriends = ref([])
const forwardConfirmTarget = ref(null)
const articleVideoElementRef = ref(null)
const videoPlaybackError = ref('')
const articleViewSession = ref({
  articleId: null,
  startedAt: 0,
  flushed: false
})

const resolveForwardThreadTime = (value, fallback = '最近活跃') => {
  if (!value) {
    return fallback
  }

  const nextDate = new Date(value)
  if (Number.isNaN(nextDate.getTime())) {
    return fallback
  }

  return nextDate.toLocaleString('zh-CN', {
    month: 'numeric',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit'
  })
}

const normalizeForwardGroup = (item = {}) => {
  const threadId = Number(item.groupId || item.id || 0)
  return {
    id: threadId,
    kind: 'group',
    title: item.name || '学习小组',
    subtitle: item.lastMessage || item.memberCountLabel || '转发到这个群聊',
    meta: item.memberCountLabel || `${Number(item.memberCount || 0)} 位成员`,
    timeLabel: resolveForwardThreadTime(item.lastMessageTime),
    unreadCount: Number(item.unreadCount || 0)
  }
}

const normalizeForwardFriend = (item = {}) => {
  const threadId = Number(item.userId || item.peerId || item.id || 0)
  return {
    id: threadId,
    kind: 'private',
    title: item.nickname || `学习伙伴 ${threadId || ''}`.trim(),
    subtitle: item.lastMessage || item.signature || '转发给这位好友',
    meta: item.signature || '私信会话',
    avatar: item.avatar || '',
    timeLabel: resolveForwardThreadTime(item.lastMessageTime, '最近联系'),
    unreadCount: Number(item.unreadCount || 0)
  }
}

const normalizeCount = (value) => {
  const nextValue = Number(value ?? 0)
  return Number.isFinite(nextValue) ? nextValue : 0
}

const resolveRouteId = () => String(route.params.id || '').trim()

const stripRichText = (source = '') => {
  return String(source || '')
    .replace(/<[^>]+>/g, ' ')
    .replace(/[#>*`~_-]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
}

const isNumericArticleId = (value) => value !== '' && !Number.isNaN(Number(value))

const normalizeTags = (value) => {
  if (Array.isArray(value)) {
    return value.map((item) => String(item || '').trim()).filter(Boolean)
  }

  if (typeof value === 'string') {
    const raw = value.trim()
    if (!raw) {
      return []
    }

    if ((raw.startsWith('[') && raw.endsWith(']')) || (raw.startsWith('{') && raw.endsWith('}'))) {
      try {
        return normalizeTags(JSON.parse(raw))
      } catch {
        // ignore invalid JSON tag payload
      }
    }

    return raw
      .split(/[，,、|/]/)
      .map((item) => item.trim())
      .filter(Boolean)
  }

  return []
}

const formatTimeLabel = (value, fallback = '刚刚') => {
  if (!value) {
    return fallback
  }

  const nextDate = new Date(value)
  if (Number.isNaN(nextDate.getTime())) {
    return fallback
  }

  const diffHours = Math.round((Date.now() - nextDate.getTime()) / (1000 * 60 * 60))
  if (diffHours <= 0) {
    return '刚刚'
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
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit'
  })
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

const normalizeRelatedContents = (items = [], currentId = '') => {
  if (!Array.isArray(items)) {
    return []
  }

  return items
    .map((item) => {
      const nextId = item.id ?? item.articleId
      if (nextId === null || nextId === undefined || nextId === '') {
        return null
      }

      return {
        id: String(nextId),
        tag: item.tag || item.badge || '继续阅读',
        title: item.title || '未命名内容',
        summary: item.summary || stripRichText(item.content).slice(0, 90) || '这篇内容暂时没有摘要。',
        authorName: item.authorName || item.author || '智学作者'
      }
    })
    .filter((item) => item && item.id !== String(currentId))
}

const normalizeArticle = (item = {}, fallbackId = '1') => {
  const nextId = String(item.id ?? fallbackId)
  const normalizedContentType = String(item.contentType || '').trim() || (String(item.mediaType || '').trim() === 'video' ? 'video' : 'article')

  return {
    ...item,
    id: nextId,
    userId: item.userId ?? item.authorId ?? null,
    title: item.title || '未命名内容',
    summary: item.summary || '',
    content: item.content || '',
    summaryAi: item.summaryAi || '',
    authorName: item.authorName || item.author || '智学作者',
    authorAvatar: item.authorAvatar || '',
    authorOccupation: item.authorOccupation || item.authorTitle || item.authorRole || '内容创作者',
    authorLocation: item.authorLocation || item.location || item.region || item.province || '',
    contentType: item.contentType || (String(item.mediaType || '').trim() === 'video' ? 'video' : 'article'),
    mediaType: item.mediaType || (normalizedContentType === 'video' ? 'video' : 'text'),
    mediaUrl: normalizeMediaAssetUrl(item.mediaUrl || item.videoUrl || ''),
    coverUrl: normalizeMediaAssetUrl(item.coverUrl || item.cover || ''),
    tags: normalizeTags(item.tags),
    timeLabel: item.timeLabel || item.createTimeLabel || formatTimeLabel(item.createTime),
    likeCount: normalizeCount(item.likeCount),
    commentCount: normalizeCount(item.commentCount),
    collectCount: normalizeCount(item.collectCount),
    shareCount: normalizeCount(item.shareCount),
    viewCount: normalizeCount(item.viewCount),
    isLiked: item.isLiked === true,
    isCollected: item.isCollected === true,
    badge: item.badge || (normalizedContentType === 'video' ? '视频' : '文章'),
    relatedContents: normalizeRelatedContents(item.relatedContents, nextId)
  }
}

const normalizeComment = (item = {}, articleId = null) => {
  const replies = Array.isArray(item.replies)
    ? item.replies.map((reply) => normalizeComment(reply, articleId))
    : []

  return {
    id: item.id ?? Date.now(),
    articleId: item.articleId ?? articleId,
    userId: item.userId ?? null,
    parentId: item.parentId ?? null,
    replyToUserId: item.replyToUserId ?? null,
    replyToUserName: item.replyToUserName || '',
    authorName: item.authorName || '智学用户',
    authorAvatar: item.authorAvatar || '',
    content: item.content || '',
    likeCount: normalizeCount(item.likeCount),
    isLiked: item.isLiked === true,
    isPinned: item.isPinned === true,
    timeLabel: item.timeLabel || formatTimeLabel(item.createTime, '刚刚'),
    replies
  }
}

const applyBatchStatus = async (article) => {
  if (!hasToken() || !isNumericArticleId(article?.id)) {
    return article
  }

  try {
    const payload = await checkBatchContentStatus([Number(article.id)])
    const likedMap = payload?.liked || {}
    const collectedMap = payload?.collected || {}

    return {
      ...article,
      isLiked: Boolean(likedMap[String(article.id)] ?? likedMap[article.id] ?? article.isLiked),
      isCollected: Boolean(
        collectedMap[String(article.id)] ?? collectedMap[article.id] ?? article.isCollected
      )
    }
  } catch {
    return article
  }
}

const shouldScrollToComments = computed(() => route.hash === '#comments')

const waitForCommentsLayout = (delay = 48) =>
  new Promise((resolve) => {
    setTimeout(resolve, delay)
  })

const waitForAnimationFrame = () =>
  new Promise((resolve) => {
    if (typeof window !== 'undefined' && typeof window.requestAnimationFrame === 'function') {
      window.requestAnimationFrame(() => resolve())
      return
    }
    setTimeout(resolve, 16)
  })

const commentScrollRequestId = ref(0)

const focusCommentComposer = () => {
  if (commentComposerRef.value && typeof commentComposerRef.value.focus === 'function') {
    commentComposerRef.value.focus()
  }
}

const scrollToCommentsSection = async ({ force = false, behavior = 'smooth', attempts = 6 } = {}) => {
  if (!force && !shouldScrollToComments.value) {
    return
  }

  const requestId = ++commentScrollRequestId.value
  for (let attempt = 0; attempt < attempts; attempt += 1) {
    if (requestId !== commentScrollRequestId.value) {
      return
    }

    if (loading.value || !currentArticle.value) {
      await waitForCommentsLayout(40)
      continue
    }

    await nextTick()
    await waitForAnimationFrame()

    if (commentsSectionRef.value && typeof commentsSectionRef.value.scrollIntoView === 'function') {
      commentsSectionRef.value.scrollIntoView({
        behavior: attempt === 0 ? behavior : 'auto',
        block: 'start'
      })
    }

    if (commentsSectionRef.value && !loadingComments.value) {
      break
    }

    await waitForCommentsLayout(60)
  }

  if (requestId === commentScrollRequestId.value) {
    focusCommentComposer()
  }
}

const jumpToComments = async () => {
  if (loading.value || !currentArticle.value) {
    return
  }

  if (route.hash !== '#comments') {
    await router.replace({
      path: route.path,
      query: route.query,
      hash: '#comments'
    })
  }

  await scrollToCommentsSection({ force: true })
}

const loadComments = async () => {
  if (!currentArticle.value?.id) {
    comments.value = []
    return
  }

  loadingComments.value = true
  try {
    const payload = await getContentComments(currentArticle.value.id, 1, 20)
    const records = Array.isArray(payload?.records) ? payload.records : Array.isArray(payload) ? payload : []
    comments.value = records.map((item) => normalizeComment(item, currentArticle.value.id))
  } catch (error) {
    comments.value = []
    info(error.message || '评论加载失败，请稍后重试。')
  } finally {
    loadingComments.value = false
    if (shouldScrollToComments.value) {
      await scrollToCommentsSection({ force: true, behavior: 'auto', attempts: 4 })
    }
  }
}

const loadAuthorFollowStatus = async (article) => {
  if (!article?.userId || !hasToken() || isOwnArticle.value) {
    isAuthorFollowed.value = false
    return
  }

  try {
    const payload = await getFollowStatus(article.userId)
    isAuthorFollowed.value = Boolean(
      payload?.isFollowing ?? payload?.followed ?? payload?.isFollowed ?? payload === true
    )
  } catch {
    isAuthorFollowed.value = false
  }
}

const loadArticle = async () => {
  loading.value = true
  notFound.value = false
  replyTarget.value = null
  commentDraft.value = ''
  videoPlaybackError.value = ''
  currentArticle.value = null
  comments.value = []
  isAuthorFollowed.value = false

  const articleId = resolveRouteId()
  if (!articleId) {
    notFound.value = true
    loading.value = false
    return
  }

  if (!isNumericArticleId(articleId)) {
    notFound.value = true
    loading.value = false
    return
  }

  try {
    const payload = await getContentDetail(articleId)
    if (!payload) {
      currentArticle.value = null
      comments.value = []
      notFound.value = true
      return
    }

    currentArticle.value = await applyBatchStatus(normalizeArticle(payload, articleId))
    await loadAuthorFollowStatus(currentArticle.value)
    articleViewSession.value = {
      articleId,
      startedAt: Date.now(),
      flushed: false
    }

    await loadComments()
    loading.value = false
    await scrollToCommentsSection()
  } catch (error) {
    currentArticle.value = null
    comments.value = []
    notFound.value = true
    info(error.message || '文章详情加载失败，请稍后重试。')
  } finally {
    loading.value = false
  }
}

const flushArticleViewSession = async ({ keepalive = false } = {}) => {
  const session = articleViewSession.value
  if (!session.articleId || session.flushed || !session.startedAt) {
    return
  }

  const durationMs = Math.max(0, Date.now() - session.startedAt)
  session.flushed = true

  if (keepalive) {
    recordContentViewKeepalive(session.articleId, durationMs)
    return
  }

  try {
    await recordContentView(session.articleId, durationMs)
  } catch {
    // ignore flush failures on route transitions
  }
}

const handlePageHide = () => {
  void flushArticleViewSession({ keepalive: true })
}

const goBack = () => {
  if (window.history.length > 1) {
    router.back()
    return
  }

  router.push('/follow')
}

const emitFollowStatusChanged = (userId, followed) => {
  if (typeof window === 'undefined' || userId === null || userId === undefined) {
    return
  }

  window.dispatchEvent(new CustomEvent('user-follow-status-changed', {
    detail: {
      userId,
      followed
    }
  }))
}

const toggleFollowAuthor = async () => {
  if (!currentArticle.value?.userId || isOwnArticle.value) {
    return
  }

  if (!hasToken()) {
    requireAuthForAction('关注作者')
    router.push('/login')
    return
  }

  followLoading.value = true
  try {
    if (isAuthorFollowed.value) {
      await unfollowUser(currentArticle.value.userId)
      isAuthorFollowed.value = false
      emitFollowStatusChanged(currentArticle.value.userId, false)
      success('已取消关注作者')
    } else {
      await followUser(currentArticle.value.userId)
      isAuthorFollowed.value = true
      emitFollowStatusChanged(currentArticle.value.userId, true)
      success('已关注作者')
    }
  } catch (error) {
    warning(error.message || '关注状态更新失败，请稍后重试。')
  } finally {
    followLoading.value = false
  }
}

const updateLikeState = async () => {
  if (!currentArticle.value) {
    return
  }

  if (!hasToken()) {
    requireAuthForAction('点赞')
    return
  }

  try {
    const payload = await toggleContentLike(currentArticle.value.id)
    const nextLiked = payload?.isLiked ?? !currentArticle.value.isLiked
    currentArticle.value.likeCount = normalizeCount(
      payload?.likeCount ?? currentArticle.value.likeCount + (nextLiked ? 1 : -1)
    )
    currentArticle.value.isLiked = nextLiked
    success(nextLiked ? '已点赞这篇文章' : '已取消点赞')
  } catch (error) {
    if (handleAuthError(error, '点赞')) {
      return
    }
    warning(error.message || '点赞失败，请稍后重试。')
  }
}

const updateCollectState = async () => {
  if (!currentArticle.value) {
    return
  }

  if (!hasToken()) {
    requireAuthForAction('收藏')
    return
  }

  try {
    const payload = await toggleContentCollect(currentArticle.value.id)
    const nextCollected = payload?.isCollected ?? !currentArticle.value.isCollected
    currentArticle.value.collectCount = normalizeCount(
      payload?.collectCount ?? currentArticle.value.collectCount + (nextCollected ? 1 : -1)
    )
    currentArticle.value.isCollected = nextCollected
    success(nextCollected ? '已收藏到你的内容库' : '已取消收藏')
  } catch (error) {
    if (handleAuthError(error, '收藏')) {
      return
    }
    warning(error.message || '收藏失败，请稍后重试。')
  }
}

const handleShare = async () => {
  if (!currentArticle.value) {
    return
  }

  if (!hasToken()) {
    requireAuthForAction('分享')
    router.push('/login')
    return
  }

  forwardDialogOpen.value = true
  if (forwardGroups.value.length || forwardFriends.value.length) {
    return
  }

  forwardTargetsLoading.value = true
  try {
    const payload = await getMessageOverview()
    forwardGroups.value = Array.isArray(payload?.groups)
      ? payload.groups.map(normalizeForwardGroup).filter((item) => item.id > 0)
      : []
    forwardFriends.value = Array.isArray(payload?.conversations)
      ? payload.conversations.map(normalizeForwardFriend).filter((item) => item.id > 0)
      : []
  } catch (error) {
    if (handleAuthError(error, '分享')) {
      return
    }
    warning(error.message || '转发对象加载失败，请稍后重试。')
  } finally {
    forwardTargetsLoading.value = false
  }
}

const closeForwardDialog = () => {
  if (forwardSendingKey.value || forwardConfirmTarget.value) {
    return
  }
  forwardDialogOpen.value = false
}

const openDeleteConfirm = () => {
  if (!canEditCurrentArticle.value || deletingArticle.value) {
    return
  }
  deleteConfirmOpen.value = true
}

const closeDeleteConfirm = () => {
  if (deletingArticle.value) {
    return
  }
  deleteConfirmOpen.value = false
}

const removeCurrentArticle = async () => {
  if (!currentArticle.value?.id || deletingArticle.value) {
    return
  }

  deletingArticle.value = true
  try {
    await deleteContent(currentArticle.value.id)
    success('文章已删除')
    deleteConfirmOpen.value = false
    router.push('/me')
  } catch (error) {
    warning(error.message || '删除失败，请稍后重试。')
  } finally {
    deletingArticle.value = false
  }
}

const openForwardConfirm = (thread) => {
  if (!thread?.id || forwardSendingKey.value) {
    return
  }
  forwardConfirmTarget.value = thread
}

const closeForwardConfirm = () => {
  if (forwardSendingKey.value) {
    return
  }
  forwardConfirmTarget.value = null
}

const buildForwardArticlePayload = () => {
  const article = currentArticle.value
  if (!article?.id) {
    return null
  }

  const summary = stripRichText(article.summary || article.content || '').slice(0, 96)
  return {
    content: `分享了一篇文章：${article.title}`,
    messageType: 'article',
    attachmentUrl: article.coverUrl || '',
    attachmentData: JSON.stringify({
      articleId: article.id,
      routePath: `/article/${article.id}`,
      title: article.title,
      summary,
      authorName: article.authorName,
      coverUrl: article.coverUrl || '',
      contentType: article.contentType || 'article'
    })
  }
}

const forwardArticleToThread = async (thread) => {
  if (!thread?.id || !currentArticle.value?.id) {
    return
  }

  const payload = buildForwardArticlePayload()
  if (!payload) {
    warning('当前文章暂时无法转发。')
    return
  }

  const sendingKey = `${thread.kind}-${thread.id}`
  forwardSendingKey.value = sendingKey
  try {
    if (thread.kind === 'group') {
      await sendGroupMessage(thread.id, payload)
    } else {
      await sendPrivateMessage({
        peerId: thread.id,
        ...payload
      })
    }

    const sharePayload = await shareContent(currentArticle.value.id, 'message')
    currentArticle.value.shareCount = normalizeCount(
      sharePayload?.shareCount ?? currentArticle.value.shareCount + 1
    )
    success(`已转发给${thread.kind === 'group' ? '群聊' : '好友'}「${thread.title}」`)
    forwardConfirmTarget.value = null
    forwardDialogOpen.value = false
  } catch (error) {
    warning(error.message || '转发失败，请稍后重试。')
  } finally {
    forwardSendingKey.value = ''
  }
}

const beginReply = (target) => {
  if (!hasToken()) {
    requireAuthForAction('评论')
    return
  }

  replyTarget.value = {
    ...target,
    parentId: target.parentId || target.id
  }
}

const cancelReply = () => {
  replyTarget.value = null
}

const submitComment = async () => {
  const nextContent = commentDraft.value.trim()
  if (!nextContent) {
    warning('请输入评论内容后再提交。')
    return
  }

  if (!hasToken()) {
    requireAuthForAction('评论')
    router.push('/login')
    return
  }

  const payload = {
    articleId: Number(currentArticle.value?.id) || currentArticle.value?.id,
    content: nextContent
  }
  const activeReply = replyTarget.value ? { ...replyTarget.value } : null

  if (activeReply) {
    payload.parentId = activeReply.parentId || activeReply.id
    payload.replyToUserId = activeReply.userId
    payload.replyToUserName = activeReply.authorName
  }

  try {
    await createContentComment(payload)
    currentArticle.value.commentCount = normalizeCount(currentArticle.value.commentCount) + 1
    success(replyTarget.value ? '回复已发送' : '评论已发布')
    commentDraft.value = ''
    replyTarget.value = null
    await loadComments()
  } catch (error) {
    if (handleAuthError(error, '评论')) {
      return
    }
    warning(error.message || '评论发送失败，请稍后重试。')
  }
}

const toggleCommentLikeState = async (comment) => {
  if (!hasToken()) {
    requireAuthForAction('点赞评论')
    return
  }

  try {
    const payload = comment.isLiked
      ? await unlikeContentComment(comment.id)
      : await likeContentComment(comment.id)
    const nextLiked = payload?.isLiked ?? !comment.isLiked
    comment.likeCount = normalizeCount(
      payload?.likeCount ?? comment.likeCount + (nextLiked ? 1 : -1)
    )
    comment.isLiked = nextLiked
  } catch (error) {
    if (handleAuthError(error, '点赞评论')) {
      return
    }
    warning(error.message || '评论互动失败，请稍后重试。')
  }
}

const renderedContent = computed(() => renderRichText(currentArticle.value?.content))
const sanitizedSummaryAi = computed(() => sanitizeArticleAiSummary(currentArticle.value?.summaryAi))
const renderedSummary = computed(() => renderRichText(sanitizedSummaryAi.value))
const readMinutes = computed(() =>
  Math.max(1, Math.round(stripRichText(currentArticle.value?.content || '').length / 420))
)
const currentViewerId = computed(() => readStoredUser().id ?? null)
const isOwnArticle = computed(() => String(currentArticle.value?.userId ?? '') === String(currentViewerId.value ?? ''))
const canEditCurrentArticle = computed(() => Boolean(isOwnArticle.value && currentArticle.value?.id))
const currentArticleEditTarget = computed(() => {
  if (!currentArticle.value?.id) {
    return { path: '/creator/article' }
  }

  if (currentArticle.value.contentType === 'video') {
    return {
      path: '/creator/video',
      query: { articleId: currentArticle.value.id }
    }
  }

  return {
    path: '/creator/article',
    query: { articleId: currentArticle.value.id }
  }
})
const orderedComments = computed(() =>
  [...comments.value].sort((left, right) => Number(right.isPinned) - Number(left.isPinned))
)
const composerPlaceholder = computed(() =>
  replyTarget.value
    ? `回复 ${replyTarget.value.authorName}：补充你的想法或继续讨论...`
    : '写下你的观点、问题或延伸思路，让这篇内容继续长出来。'
)
const authorFallback = computed(() => getAvatarFallback({ nickname: currentArticle.value?.authorName }))
const articleMetaLine = computed(() => {
  const article = currentArticle.value
  if (!article) {
    return ''
  }

  return [
    article.timeLabel,
    article.authorLocation || article.authorOccupation,
    `${readMinutes.value} 分钟阅读`
  ]
    .filter(Boolean)
    .join(' · ')
})
const showArticleSummary = computed(() => {
  const summary = String(currentArticle.value?.summary || '').trim()
  const contentText = stripRichText(currentArticle.value?.content || '')

  if (!summary) {
    return false
  }

  if (!contentText) {
    return true
  }

  return !contentText.startsWith(summary)
})
const showCoverImage = computed(() => {
  const coverUrl = String(currentArticle.value?.coverUrl || '').trim()
  const content = String(currentArticle.value?.content || '')

  return Boolean(
    coverUrl &&
    currentArticle.value?.contentType !== 'video' &&
    !content.includes(coverUrl)
  )
})
const showVideoPlayer = computed(() => {
  return currentArticle.value?.contentType === 'video' && Boolean(String(currentArticle.value?.mediaUrl || '').trim())
})
const showAiSummary = computed(() => shouldShowArticleAiSummary({
  title: currentArticle.value?.title,
  summaryAi: sanitizedSummaryAi.value,
  content: currentArticle.value?.content
}))

const openVideoFullscreen = async () => {
  const target = articleVideoElementRef.value
  if (!target) {
    return
  }

  try {
    if (typeof target.requestFullscreen === 'function') {
      await target.requestFullscreen()
      return
    }
    if (typeof target.webkitRequestFullscreen === 'function') {
      target.webkitRequestFullscreen()
      return
    }
    if (typeof target.msRequestFullscreen === 'function') {
      target.msRequestFullscreen()
      return
    }
    if (typeof target.webkitEnterFullscreen === 'function') {
      target.webkitEnterFullscreen()
      return
    }
  } catch {
    warning('当前浏览器暂时无法直接进入全屏播放。')
  }
}

const handleArticleVideoLoadedData = () => {
  videoPlaybackError.value = ''
}

const handleArticleVideoError = () => {
  videoPlaybackError.value = '当前视频资源已加载到音轨，但浏览器没有成功解出可显示画面。通常是编码不兼容，建议重新上传 H.264/AAC 的 MP4。'
}

onMounted(() => {
  loadArticle()
  if (typeof window !== 'undefined') {
    window.addEventListener('pagehide', handlePageHide)
  }
})
onBeforeUnmount(() => {
  if (typeof window !== 'undefined') {
    window.removeEventListener('pagehide', handlePageHide)
  }
  void flushArticleViewSession({ keepalive: true })
})
onBeforeRouteLeave(async () => {
  await flushArticleViewSession()
})
watch(() => route.params.id, async (nextId, previousId) => {
  if (previousId && String(previousId) !== String(nextId)) {
    await flushArticleViewSession()
  }
  await loadArticle()
})
watch(() => route.hash, (hash) => {
  if (hash === '#comments') {
    void scrollToCommentsSection({ force: true })
  }
})
watch(loadingComments, (nextLoading) => {
  if (!nextLoading && shouldScrollToComments.value) {
    void scrollToCommentsSection({ force: true, behavior: 'auto', attempts: 4 })
  }
})
</script>

<template>
  <section class="mx-auto max-w-[920px] space-y-5">
    <div class="flex flex-wrap items-center justify-between gap-3">
      <button
        type="button"
        class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-3.5 py-2 text-[13px] font-semibold text-slate-600 hover:-translate-y-0.5"
        @click="goBack"
      >
        <AppIcon name="arrow_back" class="text-[18px]" />
        <span>返回上一页</span>
      </button>
    </div>

    <div v-if="loading" class="space-y-4">
      <div class="h-[540px] animate-pulse rounded-[28px] bg-slate-100"></div>
      <div class="h-[280px] animate-pulse rounded-[28px] bg-slate-100"></div>
    </div>

    <AppStateBlock
      v-else-if="notFound"
      icon="article"
      title="这篇内容暂时不可访问"
      message="可能文章已经被删除、还在审核中，或者链接本身已失效。你可以先回关注动态或社区首页继续浏览其他内容。"
      action-label="回关注动态"
      @action="router.push('/follow')"
    />

    <template v-else-if="currentArticle">
      <div class="space-y-5">
        <AppSurfaceCard variant="strong" padding="lg" class="overflow-hidden">
          <article class="space-y-6">
            <header class="space-y-5 border-b border-slate-100 pb-5">
              <div class="flex flex-wrap items-start justify-between gap-4">
                <RouterLink
                  v-if="currentArticle.userId"
                  :to="`/users/${currentArticle.userId}`"
                  class="flex min-w-0 items-start gap-3.5"
                >
                  <AppUserAvatar
                    :src="currentArticle.authorAvatar"
                    :alt="currentArticle.authorName"
                    :fallback="authorFallback"
                    class="h-14 w-14 rounded-full text-base"
                  />
                  <div class="min-w-0 space-y-1.5">
                    <p class="truncate text-base font-black text-slate-900 md:text-lg">
                      {{ currentArticle.authorName }}
                    </p>
                    <p class="text-sm text-slate-400">{{ articleMetaLine }}</p>
                  </div>
                </RouterLink>
                <div v-else class="flex min-w-0 items-start gap-3.5">
                  <AppUserAvatar
                    :src="currentArticle.authorAvatar"
                    :alt="currentArticle.authorName"
                    :fallback="authorFallback"
                    class="h-14 w-14 rounded-full text-base"
                  />
                  <div class="min-w-0 space-y-1.5">
                    <p class="truncate text-base font-black text-slate-900 md:text-lg">
                      {{ currentArticle.authorName }}
                    </p>
                    <p class="text-sm text-slate-400">{{ articleMetaLine }}</p>
                  </div>
                </div>

                <div class="flex flex-wrap items-center gap-2">
                  <button
                    v-if="currentArticle.userId && !isOwnArticle"
                    type="button"
                    class="inline-flex min-w-[88px] items-center justify-center rounded-full px-4 py-2 text-sm font-black transition"
                    :class="isAuthorFollowed
                      ? 'bg-slate-100 text-slate-500'
                      : 'bg-blue-50 text-blue-600'"
                    :disabled="followLoading"
                    @click.stop="toggleFollowAuthor"
                  >
                    <span>{{ isAuthorFollowed ? '已关注' : '关注' }}</span>
                  </button>
                  <RouterLink
                    v-else-if="canEditCurrentArticle"
                    :to="currentArticleEditTarget"
                    class="inline-flex min-w-[96px] items-center justify-center rounded-full bg-slate-900 px-4 py-2 text-sm font-black text-white transition hover:-translate-y-0.5"
                  >
                    <AppIcon name="edit_note" class="mr-1 text-[18px]" />
                    <span>继续编辑</span>
                  </RouterLink>
                  <button
                    v-if="canEditCurrentArticle"
                    type="button"
                    class="inline-flex min-w-[96px] items-center justify-center rounded-full bg-rose-50 px-4 py-2 text-sm font-black text-rose-600 transition hover:-translate-y-0.5"
                    :disabled="deletingArticle"
                    @click="openDeleteConfirm"
                  >
                    <AppIcon name="delete" class="mr-1 text-[18px]" />
                    <span>{{ deletingArticle ? '删除中' : '删除文章' }}</span>
                  </button>
                </div>
              </div>

              <div class="space-y-4">
                <div v-if="currentArticle.badge" class="inline-flex rounded-md bg-blue-50 px-2.5 py-1 text-xs font-black text-blue-600">
                  {{ currentArticle.badge }}
                </div>
                <h1 class="text-[1.95rem] font-black leading-tight tracking-tight text-slate-900 md:text-[2.4rem]">
                  {{ currentArticle.title }}
                </h1>
                <p v-if="showArticleSummary" class="text-[15px] leading-7 text-slate-600">
                  {{ currentArticle.summary }}
                </p>
                <div v-if="currentArticle.tags.length" class="flex flex-wrap gap-2">
                  <span
                    v-for="tag in currentArticle.tags"
                    :key="tag"
                    class="rounded-full bg-slate-100 px-3 py-1 text-xs font-semibold text-slate-500"
                  >
                    {{ tag }}
                  </span>
                </div>
              </div>
            </header>

            <!-- eslint-disable vue/no-v-html -->
            <div
              class="prose prose-slate max-w-none prose-headings:font-black prose-p:leading-8 prose-li:leading-7"
              v-html="renderedContent"
            ></div>
            <!-- eslint-enable vue/no-v-html -->

            <div
              v-if="showVideoPlayer"
              class="relative overflow-hidden rounded-[24px] border border-slate-200 bg-white"
            >
              <button
                type="button"
                class="absolute right-4 top-4 z-10 inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white/95 px-3.5 py-2 text-xs font-black text-slate-700 shadow-sm transition hover:-translate-y-0.5"
                @click="openVideoFullscreen"
              >
                <AppIcon name="fullscreen" class="text-[16px]" />
                <span>全屏播放</span>
              </button>
              <video
                ref="articleVideoElementRef"
                :src="currentArticle.mediaUrl"
                :poster="currentArticle.coverUrl || undefined"
                class="block max-h-[78vh] w-full bg-white object-contain"
                controls
                preload="metadata"
                playsinline
                @loadeddata="handleArticleVideoLoadedData"
                @error="handleArticleVideoError"
              ></video>
            </div>

            <div
              v-if="videoPlaybackError"
              class="rounded-[22px] border border-amber-200 bg-amber-50 px-4 py-3 text-sm leading-7 text-amber-700"
            >
              {{ videoPlaybackError }}
            </div>

            <div
              v-if="showCoverImage"
              class="overflow-hidden rounded-[24px] border border-slate-200 bg-slate-50"
            >
              <img
                :src="currentArticle.coverUrl"
                :alt="currentArticle.title"
                class="max-h-[620px] w-full object-cover"
              >
            </div>

            <div
              v-if="showAiSummary"
              class="space-y-3 rounded-[22px] border border-blue-100 bg-blue-50/70 p-5"
            >
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">AI Summary</p>
              <p class="text-sm leading-6 text-slate-500">
                把正文重点先提炼一遍，方便你快速抓住可执行的信息。
              </p>
              <!-- eslint-disable vue/no-v-html -->
              <div
                class="prose prose-slate max-w-none rounded-[18px] bg-white p-4 prose-p:leading-7 prose-li:leading-7"
                v-html="renderedSummary"
              ></div>
              <!-- eslint-enable vue/no-v-html -->
            </div>

            <div class="grid grid-cols-2 gap-2 border-t border-slate-100 pt-4 sm:grid-cols-4">
              <button
                type="button"
                class="inline-flex items-center justify-center gap-2 rounded-full bg-slate-50 px-4 py-3 text-sm font-semibold text-slate-600 transition hover:-translate-y-0.5"
                @click.stop="handleShare"
              >
                <AppIcon name="share" class="text-[18px]" />
                <span>转发</span>
                <span>{{ currentArticle.shareCount }}</span>
              </button>

              <button
                type="button"
                class="inline-flex items-center justify-center gap-2 rounded-full bg-slate-50 px-4 py-3 text-sm font-semibold text-slate-600 transition hover:-translate-y-0.5"
                @click.stop="jumpToComments"
              >
                <AppIcon name="chat_bubble" class="text-[18px]" />
                <span>评论</span>
                <span>{{ currentArticle.commentCount }}</span>
              </button>

              <button
                type="button"
                class="inline-flex items-center justify-center gap-2 rounded-full px-4 py-3 text-sm font-semibold transition hover:-translate-y-0.5"
                :class="currentArticle.isLiked
                  ? 'bg-rose-50 text-rose-600'
                  : 'bg-slate-50 text-slate-600'"
                @click.stop="updateLikeState"
              >
                <AppIcon name="favorite" class="text-[18px]" />
                <span>点赞</span>
                <span>{{ currentArticle.likeCount }}</span>
              </button>

              <button
                type="button"
                class="inline-flex items-center justify-center gap-2 rounded-full px-4 py-3 text-sm font-semibold transition hover:-translate-y-0.5"
                :class="currentArticle.isCollected
                  ? 'bg-blue-50 text-blue-600'
                  : 'bg-slate-50 text-slate-600'"
                @click.stop="updateCollectState"
              >
                <AppIcon name="bookmark" class="text-[18px]" />
                <span>收藏</span>
                <span>{{ currentArticle.collectCount }}</span>
              </button>
            </div>
            <section id="comments" ref="commentsSectionRef" class="scroll-mt-24 border-t border-slate-100 pt-4">
              <div class="space-y-4">
                <div class="flex flex-wrap items-center justify-between gap-4">
                  <div>
                    <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Discussion</p>
                    <h3 class="mt-1 text-lg font-black text-slate-900">评论区</h3>
                  </div>
                  <span class="rounded-full border border-slate-200 bg-white px-3 py-1 text-xs font-semibold text-slate-500">
                    {{ currentArticle.commentCount }} 条互动
                  </span>
                </div>

                <div class="rounded-[20px] border border-slate-100 bg-slate-50/70 p-3.5">
                  <div
                    v-if="replyTarget"
                    class="mb-3 flex items-center justify-between gap-3 rounded-[16px] bg-white px-3 py-2 text-[12px] text-slate-500"
                  >
                    <span>正在回复 <strong class="font-black text-slate-900">{{ replyTarget.authorName }}</strong></span>
                    <button
                      type="button"
                      class="rounded-full bg-slate-100 px-2.5 py-1 text-[11px] font-semibold text-slate-500"
                      @click="cancelReply"
                    >
                      取消回复
                    </button>
                  </div>

                  <textarea
                    ref="commentComposerRef"
                    v-model="commentDraft"
                    rows="3"
                    class="w-full rounded-[18px] border border-transparent bg-white px-3.5 py-2.5 text-sm leading-6 text-slate-700 outline-none ring-1 ring-slate-100 transition focus:border-blue-200 focus:ring-blue-100"
                    :placeholder="composerPlaceholder"
                  ></textarea>

                  <div class="mt-3 flex flex-wrap items-center justify-between gap-2.5">
                    <p class="text-xs text-slate-400">
                      你可以直接在这里继续讨论内容、补充经验，或者延伸成新的创作观点。
                    </p>
                    <button
                      type="button"
                      class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-4 py-2.5 text-[13px] font-black text-white hover:-translate-y-0.5"
                      @click.stop="submitComment"
                    >
                      <AppIcon name="send" class="text-[18px]" />
                      <span>{{ replyTarget ? '发送回复' : '发表评论' }}</span>
                    </button>
                  </div>
                </div>

                <div v-if="loadingComments" class="space-y-3">
                  <div class="h-20 animate-pulse rounded-[20px] bg-slate-100"></div>
                  <div class="h-20 animate-pulse rounded-[20px] bg-slate-100"></div>
                </div>

                <div v-else-if="orderedComments.length" class="space-y-4">
                  <AppSurfaceCard
                    v-for="comment in orderedComments"
                    :key="comment.id"
                    variant="muted"
                    padding="md"
                  >
                    <div class="space-y-3">
                      <div class="flex flex-wrap items-start justify-between gap-4">
                        <div class="flex min-w-0 items-center gap-3">
                          <AppUserAvatar
                            :src="comment.authorAvatar"
                            :alt="comment.authorName"
                            :fallback="getAvatarFallback({ nickname: comment.authorName })"
                            class="h-10 w-10 rounded-[16px] text-sm"
                          />
                          <div class="min-w-0">
                            <div class="flex flex-wrap items-center gap-2">
                              <p class="truncate text-[13px] font-black text-slate-900">{{ comment.authorName }}</p>
                              <span
                                v-if="comment.isPinned"
                                class="rounded-full bg-blue-50 px-2 py-0.5 text-[11px] font-black text-blue-600"
                              >
                                置顶
                              </span>
                            </div>
                            <p class="mt-1 text-xs text-slate-400">{{ comment.timeLabel }}</p>
                          </div>
                        </div>

                        <div class="flex flex-wrap gap-2">
                          <button
                            type="button"
                            class="inline-flex items-center gap-2 rounded-full px-2.5 py-1.5 text-[11px] font-semibold ring-1"
                            :class="comment.isLiked
                              ? 'bg-rose-50 text-rose-600 ring-rose-100'
                              : 'bg-white text-slate-500 ring-slate-200'"
                            @click.stop="toggleCommentLikeState(comment)"
                          >
                            <AppIcon name="favorite" class="text-[16px]" />
                            <span>{{ comment.likeCount }}</span>
                          </button>
                          <button
                            type="button"
                            class="inline-flex items-center gap-2 rounded-full bg-white px-2.5 py-1.5 text-[11px] font-semibold text-slate-500 ring-1 ring-slate-200"
                            @click.stop="beginReply(comment)"
                          >
                            <AppIcon name="reply" class="text-[16px]" />
                            <span>回复</span>
                          </button>
                        </div>
                      </div>

                      <p class="text-sm leading-6 text-slate-600">{{ comment.content }}</p>

                      <div
                        v-if="comment.replies.length"
                        class="space-y-3 rounded-[20px] border border-slate-100 bg-white px-3.5 py-3"
                      >
                        <div
                          v-for="reply in comment.replies"
                          :key="reply.id"
                          class="space-y-3 rounded-[16px] bg-slate-50/70 p-3"
                        >
                          <div class="flex flex-wrap items-start justify-between gap-3">
                            <div>
                              <p class="text-[13px] font-black text-slate-900">
                                {{ reply.authorName }}
                                <span v-if="reply.replyToUserName" class="font-medium text-slate-400">
                                  回复 {{ reply.replyToUserName }}
                                </span>
                              </p>
                              <p class="mt-1 text-xs text-slate-400">{{ reply.timeLabel }}</p>
                            </div>
                            <button
                              type="button"
                              class="rounded-full bg-white px-3 py-1 text-xs font-semibold text-slate-500 ring-1 ring-slate-200"
                              @click.stop="beginReply(reply)"
                            >
                              回复
                            </button>
                          </div>
                          <p class="text-sm leading-6 text-slate-600">{{ reply.content }}</p>
                        </div>
                      </div>
                    </div>
                  </AppSurfaceCard>
                </div>

                <AppStateBlock
                  v-else
                  icon="chat"
                  title="还没有人开始讨论"
                  message="如果你已经从这篇内容里拿到了新思路，可以先写下第一个问题或观点，把讨论带起来。"
                  action-label="立即留言"
                  @action="submitComment"
                />
              </div>
            </section>
          </article>
        </AppSurfaceCard>

        <AppSurfaceCard variant="strong" padding="md" class="space-y-5">
          <div>
            <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Next Step</p>
            <h3 class="mt-2 text-xl font-black text-slate-900">继续阅读与创作</h3>
          </div>

          <div v-if="currentArticle.relatedContents.length" class="space-y-3">
            <RouterLink
              v-for="item in currentArticle.relatedContents"
              :key="item.id"
              :to="`/article/${item.id}`"
              class="block rounded-[20px] border border-slate-100 bg-slate-50/80 p-3.5 transition hover:-translate-y-0.5 hover:bg-white"
            >
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">{{ item.tag }}</p>
              <h4 class="mt-2 text-base font-black leading-6 text-slate-900">{{ item.title }}</h4>
              <p class="mt-2 text-sm leading-6 text-slate-500">{{ item.summary }}</p>
              <p class="mt-3 text-xs font-semibold text-slate-400">{{ item.authorName }}</p>
            </RouterLink>
          </div>
          <p
            v-else
            class="rounded-[20px] bg-slate-50/80 p-3.5 text-sm leading-6 text-slate-500"
          >
            当前文章暂时没有更多关联阅读推荐。
          </p>

          <div class="flex flex-wrap gap-3 border-t border-slate-100 pt-4">
            <RouterLink
              v-if="canEditCurrentArticle"
              :to="currentArticleEditTarget"
              class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-4 py-2 text-sm font-black text-white hover:-translate-y-0.5"
            >
              <AppIcon name="edit_note" class="text-[18px]" />
              <span>继续编辑</span>
            </RouterLink>
            <RouterLink
              v-if="canEditCurrentArticle"
              to="/creator/drafts"
              class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-black text-slate-700 hover:-translate-y-0.5"
            >
              <AppIcon name="save" class="text-[18px]" />
              <span>打开草稿箱</span>
            </RouterLink>
            <button
              v-else
              type="button"
              class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-4 py-2 text-sm font-black text-white hover:-translate-y-0.5"
              @click="router.push('/creator/article')"
            >
              <AppIcon name="edit_note" class="text-[18px]" />
              <span>前往 AI 写作</span>
            </button>
            <button
              v-if="!canEditCurrentArticle"
              type="button"
              class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-black text-slate-700 hover:-translate-y-0.5"
              @click="router.push('/creator/video')"
            >
              <AppIcon name="movie" class="text-[18px]" />
              <span>发布视频</span>
            </button>
          </div>
        </AppSurfaceCard>
      </div>
    </template>

    <div
      v-if="deleteConfirmOpen"
      class="fixed inset-0 z-[70] flex items-center justify-center bg-slate-950/42 px-4 py-6"
      @click="closeDeleteConfirm"
    >
      <div
        class="w-full max-w-[440px] rounded-[28px] border border-slate-200 bg-white p-5 shadow-2xl shadow-slate-900/15"
        @click.stop
      >
        <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Delete</p>
        <h4 class="mt-2 text-xl font-black text-slate-900">确定删除这篇文章吗？</h4>
        <p class="mt-3 text-sm leading-7 text-slate-500">
          删除后这篇已发布文章将无法继续访问，相关详情页入口也会失效。
        </p>
        <div class="mt-5 rounded-[20px] bg-slate-50/80 px-4 py-3 text-sm font-semibold text-slate-700">
          {{ currentArticle?.title }}
        </div>
        <div class="mt-5 flex justify-end gap-3">
          <button
            type="button"
            class="rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600"
            :disabled="deletingArticle"
            @click="closeDeleteConfirm"
          >
            取消
          </button>
          <button
            type="button"
            class="rounded-full bg-rose-500 px-4 py-2 text-sm font-black text-white disabled:opacity-60"
            :disabled="deletingArticle"
            @click="removeCurrentArticle"
          >
            {{ deletingArticle ? '删除中...' : '确认删除' }}
          </button>
        </div>
      </div>
    </div>

    <div
      v-if="forwardDialogOpen"
      class="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/36 px-4 py-6"
      @click="closeForwardDialog"
    >
      <div
        class="w-full max-w-[960px] rounded-[32px] border border-slate-200 bg-white p-5 shadow-2xl shadow-slate-900/15 md:p-6"
        @click.stop
      >
        <div class="flex items-start justify-between gap-4">
          <div>
            <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Forward</p>
            <h3 class="mt-2 text-2xl font-black text-slate-900">转发文章</h3>
            <p class="mt-2 text-sm leading-7 text-slate-500">
              选择要转发的好友或群聊，对方点击消息卡片后可直接进入文章详情页。
            </p>
          </div>
          <button
            type="button"
            class="inline-flex h-10 w-10 items-center justify-center rounded-full border border-slate-200 bg-white text-slate-500 transition hover:bg-slate-50 hover:text-slate-900"
            :disabled="Boolean(forwardSendingKey)"
            @click="closeForwardDialog"
          >
            <AppIcon name="close" class="text-[18px]" />
          </button>
        </div>

        <div class="mt-5 rounded-[24px] border border-slate-100 bg-slate-50/70 p-4">
          <p class="text-[11px] font-black uppercase tracking-[0.22em] text-slate-400">Article</p>
          <div class="mt-3 flex items-start gap-3">
            <div
              class="flex h-16 w-16 shrink-0 items-center justify-center overflow-hidden rounded-[18px] bg-slate-100"
            >
              <img
                v-if="currentArticle.coverUrl"
                :src="currentArticle.coverUrl"
                :alt="currentArticle.title"
                class="h-full w-full object-cover"
              >
              <AppIcon v-else name="article" class="text-[24px] text-slate-400" />
            </div>
            <div class="min-w-0">
              <h4 class="line-clamp-2 text-base font-black leading-6 text-slate-900">{{ currentArticle.title }}</h4>
              <p class="mt-2 line-clamp-2 text-sm leading-6 text-slate-500">
                {{ stripRichText(currentArticle.summary || currentArticle.content || '').slice(0, 90) || '这篇文章还没有摘要内容。' }}
              </p>
            </div>
          </div>
        </div>

        <div v-if="forwardTargetsLoading" class="mt-5 grid gap-4 md:grid-cols-2">
          <div class="h-64 animate-pulse rounded-[28px] bg-slate-100"></div>
          <div class="h-64 animate-pulse rounded-[28px] bg-slate-100"></div>
        </div>

        <div v-else class="mt-5 grid gap-4 md:grid-cols-2">
          <div class="space-y-3 rounded-[28px] border border-slate-100 bg-white p-4">
            <div class="flex items-center justify-between gap-2">
              <div>
                <p class="text-[11px] font-black uppercase tracking-[0.22em] text-slate-400">Friends</p>
                <h4 class="mt-1 text-lg font-black text-slate-900">转发给好友</h4>
              </div>
              <span class="rounded-full bg-slate-100 px-3 py-1 text-xs font-semibold text-slate-500">
                {{ forwardFriends.length }} 个会话
              </span>
            </div>

            <div v-if="forwardFriends.length" class="max-h-[360px] space-y-2 overflow-y-auto pr-1">
              <button
                v-for="friend in forwardFriends"
                :key="`private-${friend.id}`"
                type="button"
                class="flex w-full items-center gap-3 rounded-[20px] border border-slate-100 bg-slate-50/70 px-3.5 py-3 text-left transition hover:-translate-y-0.5 hover:bg-white"
                :disabled="forwardSendingKey === `private-${friend.id}`"
                @click="openForwardConfirm(friend)"
              >
                <AppUserAvatar
                  :src="friend.avatar"
                  :alt="friend.title"
                  :fallback="getAvatarFallback({ nickname: friend.title })"
                  class="h-11 w-11 shrink-0 rounded-[16px] text-sm font-black"
                />
                <div class="min-w-0 flex-1">
                  <div class="flex items-center justify-between gap-2">
                    <p class="truncate text-sm font-black text-slate-900">{{ friend.title }}</p>
                    <span class="shrink-0 text-[11px] text-slate-400">{{ friend.timeLabel }}</span>
                  </div>
                  <p class="mt-1 truncate text-xs text-slate-500">{{ friend.subtitle }}</p>
                </div>
              </button>
            </div>
            <p v-else class="rounded-[20px] bg-slate-50 px-4 py-6 text-sm leading-7 text-slate-500">
              你暂时还没有可用的好友会话，先去用户主页发起私聊后，这里就会出现。
            </p>
          </div>

          <div class="space-y-3 rounded-[28px] border border-slate-100 bg-white p-4">
            <div class="flex items-center justify-between gap-2">
              <div>
                <p class="text-[11px] font-black uppercase tracking-[0.22em] text-slate-400">Groups</p>
                <h4 class="mt-1 text-lg font-black text-slate-900">转发到群聊</h4>
              </div>
              <span class="rounded-full bg-slate-100 px-3 py-1 text-xs font-semibold text-slate-500">
                {{ forwardGroups.length }} 个群聊
              </span>
            </div>

            <div v-if="forwardGroups.length" class="max-h-[360px] space-y-2 overflow-y-auto pr-1">
              <button
                v-for="group in forwardGroups"
                :key="`group-${group.id}`"
                type="button"
                class="flex w-full items-center gap-3 rounded-[20px] border border-slate-100 bg-slate-50/70 px-3.5 py-3 text-left transition hover:-translate-y-0.5 hover:bg-white"
                :disabled="forwardSendingKey === `group-${group.id}`"
                @click="openForwardConfirm(group)"
              >
                <div class="flex h-11 w-11 shrink-0 items-center justify-center rounded-[16px] bg-gradient-to-br from-blue-600 via-blue-500 to-cyan-500 text-white">
                  <AppIcon name="groups" class="text-[18px]" />
                </div>
                <div class="min-w-0 flex-1">
                  <div class="flex items-center justify-between gap-2">
                    <p class="truncate text-sm font-black text-slate-900">{{ group.title }}</p>
                    <span class="shrink-0 text-[11px] text-slate-400">{{ group.timeLabel }}</span>
                  </div>
                  <p class="mt-1 truncate text-xs text-slate-500">{{ group.subtitle }}</p>
                  <p class="mt-1 text-[11px] text-slate-400">{{ group.meta }}</p>
                </div>
              </button>
            </div>
            <p v-else class="rounded-[20px] bg-slate-50 px-4 py-6 text-sm leading-7 text-slate-500">
              你当前还没有加入可转发的学习群聊，加入小组后就能把文章分享过去。
            </p>
          </div>
        </div>

        <div
          v-if="forwardConfirmTarget"
          class="fixed inset-0 z-[60] flex items-center justify-center bg-slate-950/42 px-4 py-6"
          @click="closeForwardConfirm"
        >
          <div
            class="w-full max-w-[440px] rounded-[28px] border border-slate-200 bg-white p-5 shadow-2xl shadow-slate-900/15"
            @click.stop
          >
            <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Confirm</p>
            <h4 class="mt-2 text-xl font-black text-slate-900">确定转发这篇文章吗？</h4>
            <p class="mt-3 text-sm leading-7 text-slate-500">
              将转发给
              <span class="font-black text-slate-900">{{ forwardConfirmTarget.title }}</span>
              ，对方点击后可直接进入文章详情页。
            </p>

            <div class="mt-5 rounded-[20px] bg-slate-50/80 px-4 py-3 text-sm text-slate-600">
              {{ currentArticle?.title }}
            </div>

            <div class="mt-5 flex justify-end gap-3">
              <button
                type="button"
                class="rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600"
                :disabled="Boolean(forwardSendingKey)"
                @click="closeForwardConfirm"
              >
                取消
              </button>
              <button
                type="button"
                class="rounded-full bg-slate-900 px-4 py-2 text-sm font-black text-white disabled:opacity-60"
                :disabled="Boolean(forwardSendingKey)"
                @click="forwardArticleToThread(forwardConfirmTarget)"
              >
                {{ forwardSendingKey ? '转发中...' : '确定转发' }}
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>
