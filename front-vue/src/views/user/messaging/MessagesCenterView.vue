<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { blockUser, getBlockStatus, unblockUser } from '../../../api/user'
import { useMessage } from '../../../composables/useMessage'
import { useToast } from '../../../composables/useToast'
import {
  getMessageHistory,
  getMessageOverview,
  markGroupThreadRead,
  markPrivateThreadRead,
  sendGroupMessage,
  sendPrivateMessage
} from '../../../shared/api/messaging'
import { getStudyGroupDetail } from '../../../shared/api/studyGroup'
import { uploadImageAsset } from '../../../shared/api/upload'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppStateBlock from '../../../shared/components/AppStateBlock.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'
import AppUserAvatar from '../../../shared/components/AppUserAvatar.vue'
import { normalizeMediaAssetUrl } from '../../../utils/mediaAssets'
import { getAvatarFallback, readStoredUser } from '../shared/session'

const route = useRoute()
const router = useRouter()
const { connect, subscribe, unsubscribe, disconnect, isConnected } = useMessage()
const { success, error: toastError } = useToast()
const currentUserProfile = computed(() => readStoredUser())
const weekdayLabels = ['周日', '周一', '周二', '周三', '周四', '周五', '周六']
const emojiOptions = ['😀', '😁', '😂', '🥳', '😍', '👍', '👏', '🔥', '💡', '💪', '🎉', '📚']
const COMPOSER_HEIGHT_STORAGE_KEY = 'messages-composer-height'
const DEFAULT_COMPOSER_HEIGHT = 42
const MIN_COMPOSER_HEIGHT = 42
const MAX_COMPOSER_HEIGHT = 220

const groups = ref([])
const conversations = ref([])
const loading = ref(true)
const threadLoading = ref(false)
const sending = ref(false)
const activeTab = ref('all')
const selectedThread = ref(null)
const threadDetail = ref(null)
const threadLoadError = ref('')
const messages = ref([])
const draft = ref('')
const draftTextareaRef = ref(null)
const messageScrollRef = ref(null)
const messageBottomRef = ref(null)
const messageViewportReady = ref(true)
const shouldScrollToLatest = ref(false)
const emojiPickerVisible = ref(false)
const imageUploading = ref(false)
const imageUploadInput = ref(null)
const pendingImageDraft = ref(null)
const pendingImageObjectUrl = ref('')
const previewImageIndex = ref(-1)
const errorDestination = '/user/queue/errors'
const privateBlockState = ref({ blockedByMe: false, blockedByPeer: false })
const composerHeight = ref(DEFAULT_COMPOSER_HEIGHT)
const isComposerResizing = ref(false)
let composerResizeStartY = 0
let composerResizeStartHeight = DEFAULT_COMPOSER_HEIGHT

const clampComposerHeight = (value) => {
  const nextValue = Number(value)
  if (!Number.isFinite(nextValue)) {
    return DEFAULT_COMPOSER_HEIGHT
  }

  return Math.min(MAX_COMPOSER_HEIGHT, Math.max(MIN_COMPOSER_HEIGHT, Math.round(nextValue)))
}

const readStoredComposerHeight = () => {
  if (typeof window === 'undefined') {
    return DEFAULT_COMPOSER_HEIGHT
  }

  return clampComposerHeight(window.localStorage.getItem(COMPOSER_HEIGHT_STORAGE_KEY))
}

const persistComposerHeight = (value) => {
  const nextValue = clampComposerHeight(value)
  composerHeight.value = nextValue
  if (typeof window !== 'undefined') {
    window.localStorage.setItem(COMPOSER_HEIGHT_STORAGE_KEY, String(nextValue))
  }
}

const stopComposerResize = () => {
  if (typeof window !== 'undefined') {
    window.removeEventListener('pointermove', handleComposerResizeMove)
    window.removeEventListener('pointerup', stopComposerResize)
    window.removeEventListener('pointercancel', stopComposerResize)
    document.body.style.userSelect = ''
    document.body.style.cursor = ''
  }

  isComposerResizing.value = false
}

const handleComposerResizeMove = (event) => {
  if (!isComposerResizing.value) {
    return
  }

  const delta = composerResizeStartY - event.clientY
  persistComposerHeight(composerResizeStartHeight + delta)
}

const startComposerResize = (event) => {
  if (event.button !== undefined && event.button !== 0) {
    return
  }

  event.preventDefault()
  composerResizeStartY = event.clientY
  composerResizeStartHeight = composerHeight.value
  isComposerResizing.value = true

  if (typeof window !== 'undefined') {
    window.addEventListener('pointermove', handleComposerResizeMove)
    window.addEventListener('pointerup', stopComposerResize)
    window.addEventListener('pointercancel', stopComposerResize)
    document.body.style.userSelect = 'none'
    document.body.style.cursor = 'ns-resize'
  }
}

const resolveCurrentUserId = () => {
  try {
    const raw = JSON.parse(localStorage.getItem('user') || '{}')
    return Number(raw.id || raw.userId || 0)
  } catch {
    return 0
  }
}

const currentUserId = ref(resolveCurrentUserId())
const messageTabs = ['all', 'group', 'private']
const inboxDestination = '/user/queue/inbox'
const notificationDestination = '/user/queue/notifications'
const emojiOnlyPattern = /^[\p{Emoji_Presentation}\p{Extended_Pictographic}\u200D\uFE0F\s]+$/u
const canSendCurrentMessage = computed(() => (
  Boolean(draft.value.trim()) || Boolean(pendingImageDraft.value)
))
const isPrivateThreadBlocked = computed(() => (
  selectedThread.value?.kind === 'private' && (
    privateBlockState.value.blockedByMe || privateBlockState.value.blockedByPeer
  )
))
const privateBlockPlaceholder = computed(() => {
  if (privateBlockState.value.blockedByMe && privateBlockState.value.blockedByPeer) {
    return '你与对方互相拉黑中，解除后才可恢复私聊'
  }

  if (privateBlockState.value.blockedByMe) {
    return '你已拉黑对方，解除后才可继续私聊'
  }

  if (privateBlockState.value.blockedByPeer) {
    return '对方已将你拉黑，暂时无法继续私聊'
  }

  return '输入消息，或发送简单表情和图片...'
})

const resolveAccentClass = (accent, joined = false) => {
  const raw = String(accent || '').trim().toLowerCase()
  if (raw.includes('from-')) {
    return accent
  }

  const classMap = {
    blue: 'from-blue-600 via-blue-500 to-cyan-500',
    cyan: 'from-cyan-500 via-sky-500 to-blue-500',
    orange: 'from-orange-500 via-amber-500 to-pink-500',
    slate: 'from-slate-700 via-slate-800 to-slate-900',
    purple: 'from-violet-600 via-purple-500 to-fuchsia-500'
  }

  return classMap[raw] || (joined ? classMap.blue : classMap.slate)
}

const resolveTimeValue = (value) => {
  if (!value) {
    return 0
  }

  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? 0 : date.getTime()
}

const formatClock = (value, fallback = '刚刚') => {
  if (!value) {
    return fallback
  }

  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return fallback
  }

  return `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
}

const resolveDayKey = (value) => {
  if (!value) {
    return ''
  }

  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return ''
  }

  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

const formatDayDivider = (value) => {
  if (!value) {
    return '更早消息'
  }

  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return '更早消息'
  }

  const now = new Date()
  const yearPrefix = date.getFullYear() === now.getFullYear() ? '' : `${date.getFullYear()}年`
  return `${yearPrefix}${date.getMonth() + 1}月${date.getDate()}日 ${weekdayLabels[date.getDay()]}`
}

const sortThreads = (items = []) => [...items].sort((left, right) => right.sortTimestamp - left.sortTimestamp)

const extractRecords = (payload) => (
  Array.isArray(payload?.records) ? payload.records : Array.isArray(payload) ? payload : []
)

const normalizeGroupThread = (item = {}) => {
  const threadId = item.groupId || item.id || null
  const memberCount = Number(item.memberCount ?? 0)

  return {
    ...item,
    kind: 'group',
    threadId,
    threadKey: `group-${threadId}`,
    groupId: threadId,
    id: threadId,
    memberCount,
    memberCountLabel: item.memberCountLabel || `${memberCount} 位成员`,
    unreadCount: Number(item.unreadCount ?? 0),
    displayTitle: item.name || item.displayTitle || '学习小组',
    displaySubtitle: item.lastMessage || item.displaySubtitle || '还没有新的群聊消息',
    timeLabel:
      item.lastMessageTimeLabel ||
      formatClock(item.lastMessageTime, item.lastMessage ? '刚刚' : '暂无更新'),
    accent: resolveAccentClass(item.accent, item.joined === true),
    sortTimestamp: resolveTimeValue(item.lastMessageTime)
  }
}

const normalizeConversationThread = (item = {}) => {
  const threadId = item.userId || item.peerId || item.id || null

  return {
    ...item,
    kind: 'private',
    threadId,
    threadKey: `private-${threadId}`,
    userId: threadId,
    avatar: item.avatar || item.senderAvatar || '',
    unreadCount: Number(item.unreadCount ?? 0),
    status: item.status || 'online',
    signature: item.signature || item.intro || item.bio || '',
    displayTitle: item.nickname || item.displayTitle || (threadId ? `学习伙伴 ${threadId}` : '学习伙伴'),
    displaySubtitle: item.lastMessage || item.displaySubtitle || '可以直接开始私信交流',
    timeLabel:
      item.lastMessageTimeLabel ||
      formatClock(item.lastMessageTime, item.lastMessage ? '刚刚' : '现在'),
    sortTimestamp: resolveTimeValue(item.lastMessageTime)
  }
}

const normalizeMessages = (items = [], reverse = false) => {
  const source = reverse ? [...items].reverse() : [...items]

  return source.map((item, index) => ({
    ...item,
    id: item.id || `${item.senderId || item.userId || 'message'}-${index}`,
    senderNickname: item.senderNickname || item.nickname || item.senderName || '学习伙伴',
    senderAvatar: item.senderAvatar || item.avatar || null,
    content: String(item.content || ''),
    createdAtLabel: item.createdAtLabel || formatClock(item.createTime, '刚刚')
  }))
}

const normalizeGroupDetail = (payload = {}, groupId) => {
  const memberCount = Number(payload.memberCount ?? 0)
  const onlineCount = Number(payload.onlineCount ?? Math.min(memberCount, 12))

  return {
    ...payload,
    groupId,
    memberCount,
    onlineCount,
    name: payload.name || '学习小组',
    summary: payload.summary || '暂无小组简介',
    notice: payload.notice || '暂无群公告',
    category: payload.category || '学习社群',
    coverUrl: payload.coverUrl || '',
    memberCountLabel: payload.memberCountLabel || `${memberCount} 位成员`,
    onlineCountLabel: payload.onlineCountLabel || `${onlineCount} 位成员在线`,
    tags: Array.isArray(payload.tags) ? payload.tags : [],
    memberHighlights: Array.isArray(payload.memberHighlights) ? payload.memberHighlights : [],
    accent: resolveAccentClass(payload.accent, payload.joined === true)
  }
}

const loadOverview = async () => {
  loading.value = true
  try {
    const payload = await getMessageOverview()
    groups.value = sortThreads(
      (Array.isArray(payload?.groups) ? payload.groups : [])
        .map((item) => normalizeGroupThread(item))
        .filter((item) => item.memberCount > 0)
    )
    conversations.value = sortThreads(
      (Array.isArray(payload?.conversations) ? payload.conversations : []).map((item) =>
        normalizeConversationThread(item)
      )
    )
  } catch (error) {
    groups.value = []
    conversations.value = []
    toastError(error.message || '消息概览加载失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

const allThreads = computed(() => sortThreads([...groups.value, ...conversations.value]))

const visibleThreads = computed(() => {
  if (activeTab.value === 'group') {
    return groups.value
  }

  if (activeTab.value === 'private') {
    return conversations.value
  }

  return allThreads.value
})

const resolveRouteTab = () => {
  const nextTab = String(route.query.tab || 'all')
  return messageTabs.includes(nextTab) ? nextTab : 'all'
}

const createRoutePrivateThread = () => {
  const routeKind = String(route.query.kind || '')
  const routeId = String(route.query.id || '').trim()
  if (routeKind !== 'private' || !routeId) {
    return null
  }

  const displayTitle = String(route.query.name || '').trim() || `学习伙伴 ${routeId}`
  const signature = String(route.query.intro || '').trim() || '你可以从这里直接开始私信交流。'

  return {
    kind: 'private',
    threadId: routeId,
    threadKey: `private-${routeId}`,
    userId: routeId,
    unreadCount: 0,
    status: 'online',
    signature,
    displayTitle,
    displaySubtitle: '可以直接开始私信交流',
    timeLabel: '现在',
    sortTimestamp: 0
  }
}

const buildPrivateThreadDetail = (thread) => {
  const isBotThread = String(thread?.displayTitle || '').includes('AI')

  return {
    title: thread?.displayTitle || '学习伙伴',
    subtitle: isBotThread ? '智能助手' : '私信会话',
    avatar: thread?.avatar || '',
    summary: thread?.signature || thread?.displaySubtitle || '从这里继续私信交流，新的消息会实时同步。',
    badges: isBotThread
      ? ['AI 助手', '即时问答', '创作协作']
      : ['私信沟通', '学习协作', '直接发起']
  }
}

const isMineMessage = (message) => {
  if (!currentUserId.value) {
    return String(message.senderNickname || '') === '我'
  }

  return String(message.senderId || '') === String(currentUserId.value)
}

const notifyMessageOverviewRefresh = () => {
  if (typeof window === 'undefined') {
    return
  }

  window.dispatchEvent(new Event('message-overview-refresh'))
}

const resolveThreadDestination = (thread) => {
  if (!thread?.threadId) {
    return ''
  }

  return thread.kind === 'group' ? `/topic/chat/${thread.threadId}` : `/user/queue/chat/${thread.threadId}`
}

const currentThreadDestination = computed(() => resolveThreadDestination(selectedThread.value))
const currentThreadAvatarFallback = computed(() => {
  if (selectedThread.value?.kind === 'private') {
    return getAvatarFallback({ nickname: selectedThread.value.displayTitle })
  }

  const label = String(selectedThread.value?.displayTitle || threadDetail.value?.name || '组').trim()
  return label ? label.slice(0, 1).toUpperCase() : '组'
})

const currentThreadAvatarSrc = computed(() => {
  if (selectedThread.value?.kind === 'private') {
    return selectedThread.value?.avatar || threadDetail.value?.avatar || ''
  }

  return threadDetail.value?.coverUrl || ''
})

const resolveUserProfileLink = (userId) => {
  const nextUserId = Number(userId)
  if (!Number.isFinite(nextUserId) || nextUserId <= 0) {
    return ''
  }

  return String(nextUserId) === String(currentUserId.value) ? '/me' : `/users/${nextUserId}`
}

const currentThreadProfileLink = computed(() => (
  selectedThread.value?.kind === 'private'
    ? resolveUserProfileLink(selectedThread.value.threadId)
    : ''
))

const resolveMessageAvatarSrc = (message) => (
  isMineMessage(message)
    ? currentUserProfile.value.avatar
    : message.senderAvatar || (selectedThread.value?.kind === 'private' ? selectedThread.value?.avatar : '')
)

const resolveMessageAvatarFallback = (message) => {
  if (isMineMessage(message)) {
    return getAvatarFallback(currentUserProfile.value)
  }

  return getAvatarFallback({
    nickname: message.senderNickname || selectedThread.value?.displayTitle || '学习伙伴'
  })
}

const resolveMessageDisplayName = (message) => {
  if (isMineMessage(message)) {
    return '我'
  }

  return message.senderNickname || selectedThread.value?.displayTitle || '学习伙伴'
}

const resolveMessageProfileLink = (message) => {
  if (isMineMessage(message)) {
    return '/me'
  }

  return resolveUserProfileLink(
    message.senderId || (selectedThread.value?.kind === 'private' ? selectedThread.value?.threadId : null)
  )
}

const parseMessageAttachmentData = (message) => {
  const raw = message?.attachmentData
  if (!raw) {
    return null
  }

  if (typeof raw === 'object') {
    return raw
  }

  try {
    const parsed = JSON.parse(raw)
    return parsed && typeof parsed === 'object' ? parsed : null
  } catch {
    return null
  }
}

const resolveArticleMessagePayload = (message) => {
  const attachmentMeta = parseMessageAttachmentData(message)
  if (!attachmentMeta || message?.messageType !== 'article') {
    return null
  }

  const articleId = Number(attachmentMeta.articleId || 0)
  const routePath = String(attachmentMeta.routePath || '').trim()

  return {
    articleId,
    routePath: routePath || (articleId > 0 ? `/article/${articleId}` : ''),
    title: String(attachmentMeta.title || message?.content || '分享文章').trim(),
    summary: String(attachmentMeta.summary || '').trim(),
    authorName: String(attachmentMeta.authorName || '').trim(),
    coverUrl: normalizeMediaAssetUrl(
      attachmentMeta.coverUrl || message?.attachmentUrl || ''
    )
  }
}

const openArticleMessage = (message) => {
  const articlePayload = resolveArticleMessagePayload(message)
  if (!articlePayload?.routePath) {
    return
  }

  router.push(articlePayload.routePath)
}

const resolveMessageImageUrl = (message) => {
  const attachmentMeta = parseMessageAttachmentData(message)
  return normalizeMediaAssetUrl(
    message?.attachmentUrl || attachmentMeta?.url || ''
  )
}

const resolveMessageImageMeta = (message) => {
  const attachmentMeta = parseMessageAttachmentData(message)
  const width = Number(attachmentMeta?.width ?? 0)
  const height = Number(attachmentMeta?.height ?? 0)

  if (!Number.isFinite(width) || !Number.isFinite(height) || width <= 0 || height <= 0) {
    return null
  }

  return {
    width,
    height
  }
}

const resolveMessageImageStyle = (message) => {
  const imageMeta = resolveMessageImageMeta(message)
  if (!imageMeta) {
    return null
  }

  const maxWidth = 220
  const maxHeight = 240
  const ratio = imageMeta.width / imageMeta.height
  let displayWidth = imageMeta.width
  let displayHeight = imageMeta.height

  if (displayWidth > maxWidth) {
    displayWidth = maxWidth
    displayHeight = displayWidth / ratio
  }

  if (displayHeight > maxHeight) {
    displayHeight = maxHeight
    displayWidth = displayHeight * ratio
  }

  return {
    width: `${Math.round(displayWidth)}px`,
    height: `${Math.round(displayHeight)}px`
  }
}

const formatPendingImageSize = (size) => {
  const raw = Number(size || 0)
  if (!Number.isFinite(raw) || raw <= 0) {
    return '未知大小'
  }

  if (raw < 1024) {
    return `${raw} B`
  }

  if (raw < 1024 * 1024) {
    return `${(raw / 1024).toFixed(1)} KB`
  }

  return `${(raw / (1024 * 1024)).toFixed(1)} MB`
}

const loadImageDimensions = (src) => new Promise((resolve, reject) => {
  if (typeof window === 'undefined') {
    reject(new Error('当前环境不支持图片预览'))
    return
  }

  const image = new Image()
  image.onload = () => {
    resolve({
      width: image.naturalWidth || image.width,
      height: image.naturalHeight || image.height
    })
  }
  image.onerror = () => {
    reject(new Error('图片预览加载失败'))
  }
  image.src = src
})

const revokePendingImageObjectUrl = () => {
  if (pendingImageObjectUrl.value && typeof URL !== 'undefined' && typeof URL.revokeObjectURL === 'function') {
    URL.revokeObjectURL(pendingImageObjectUrl.value)
  }

  pendingImageObjectUrl.value = ''
}

const clearPendingImageDraft = () => {
  revokePendingImageObjectUrl()
  pendingImageDraft.value = null
  if (imageUploadInput.value) {
    imageUploadInput.value.value = ''
  }
}

const resetPrivateBlockState = () => {
  privateBlockState.value = {
    blockedByMe: false,
    blockedByPeer: false
  }
}

const refreshPrivateBlockState = async (thread = selectedThread.value) => {
  if (thread?.kind !== 'private' || !thread.threadId) {
    resetPrivateBlockState()
    return
  }

  try {
    const payload = await getBlockStatus(thread.threadId)
    privateBlockState.value = {
      blockedByMe: Boolean(payload?.blockedByMe),
      blockedByPeer: Boolean(payload?.blockedByPeer)
    }
  } catch {
    resetPrivateBlockState()
  }
}

const togglePrivateBlockState = async () => {
  if (!selectedThread.value || selectedThread.value.kind !== 'private') {
    return
  }

  try {
    if (privateBlockState.value.blockedByMe) {
      await unblockUser(selectedThread.value.threadId)
    } else {
      await blockUser(selectedThread.value.threadId)
      clearPendingImageDraft()
      emojiPickerVisible.value = false
    }
    await refreshPrivateBlockState(selectedThread.value)
  } catch (error) {
    toastError(error.message || '拉黑状态更新失败，请稍后重试')
  }
}

const createPendingImageDraft = async (file) => {
  if (!file) {
    clearPendingImageDraft()
    return
  }

  if (typeof URL === 'undefined' || typeof URL.createObjectURL !== 'function') {
    throw new Error('当前环境不支持本地图片预览')
  }

  revokePendingImageObjectUrl()
  const previewUrl = URL.createObjectURL(file)
  pendingImageObjectUrl.value = previewUrl

  try {
    const dimensions = await loadImageDimensions(previewUrl)
    pendingImageDraft.value = {
      file,
      name: file.name || '未命名图片',
      previewUrl,
      sizeLabel: formatPendingImageSize(file.size),
      meta: {
        url: '',
        width: dimensions.width,
        height: dimensions.height,
        size: Number(file.size || 0),
        type: file.type || ''
      }
    }
  } catch (error) {
    revokePendingImageObjectUrl()
    pendingImageDraft.value = null
    throw error
  }
}

const resolveDraftMessageType = (content) => (
  emojiOnlyPattern.test(String(content || '').trim()) ? 'emoji' : 'text'
)

const resolveMessageBubbleClass = (message) => {
  if (message?.messageType === 'emoji') {
    return isMineMessage(message)
      ? 'rounded-br-md bg-transparent px-1 py-1 text-slate-900 shadow-none'
      : 'rounded-bl-md border-none bg-transparent px-1 py-1 text-slate-900 shadow-none'
  }

  if (message?.messageType === 'image') {
    return isMineMessage(message)
      ? 'rounded-br-md bg-blue-600/8 px-2.5 py-2 text-slate-700 shadow-none'
      : 'rounded-bl-md border border-slate-200 bg-white px-2.5 py-2 text-slate-700'
  }

  if (message?.messageType === 'article') {
    return isMineMessage(message)
      ? 'rounded-br-md bg-transparent px-0 py-0 shadow-none'
      : 'rounded-bl-md bg-transparent px-0 py-0 shadow-none'
  }

  return isMineMessage(message)
    ? 'rounded-br-md bg-blue-600 text-white shadow-blue-200/70'
    : 'rounded-bl-md border border-slate-200 bg-white text-slate-700'
}

const resolveMessageTextClass = (message) => (
  message?.messageType === 'emoji'
    ? 'text-[1.8rem] leading-none'
    : 'text-sm leading-6 whitespace-pre-wrap break-words [overflow-wrap:anywhere]'
)

const resolveImageMessageCaption = (message) => {
  const content = String(message?.content || '').trim()
  return content && content !== '[图片]' ? content : ''
}

const threadImageMessages = computed(() => (
  messages.value.filter((message) => message?.messageType === 'image' && resolveMessageImageUrl(message))
))

const previewImage = computed(() => threadImageMessages.value[previewImageIndex.value] || null)
const previewImageCounter = computed(() => (
  previewImage.value ? `${previewImageIndex.value + 1} / ${threadImageMessages.value.length}` : ''
))

const threadTimeline = computed(() => {
  let lastDayKey = ''

  return messages.value.flatMap((message, index) => {
    const nextDayKey = resolveDayKey(message.createTime)
    const items = []

    if (nextDayKey && nextDayKey !== lastDayKey) {
      items.push({
        type: 'divider',
        key: `divider-${nextDayKey}-${index}`,
        label: formatDayDivider(message.createTime)
      })
      lastDayKey = nextDayKey
    }

    items.push({
      type: 'message',
      key: `message-${message.id || index}`,
      message
    })

    return items
  })
})

const scrollMessagesToBottom = async () => {
  await nextTick()
  scrollMessagesToBottomImmediately()
}

const scrollMessagesToBottomImmediately = () => {
  const container = messageScrollRef.value
  const bottom = messageBottomRef.value
  if (!container && !bottom) {
    return
  }

  if (bottom && typeof bottom.scrollIntoView === 'function') {
    bottom.scrollIntoView({
      behavior: 'auto',
      block: 'end',
      inline: 'nearest'
    })
  }

  if (container) {
    container.scrollTop = container.scrollHeight
  }
}

const keepScrollPinnedForPendingImages = () => {
  const container = messageScrollRef.value
  if (!container) {
    return
  }

  const images = Array.from(container.querySelectorAll('img'))
    .filter((item) => !item.complete)
  if (!images.length) {
    return
  }

  const handleSettled = () => {
    scrollMessagesToBottomImmediately()
  }

  images.forEach((item) => {
    item.addEventListener('load', handleSettled, { once: true })
    item.addEventListener('error', handleSettled, { once: true })
  })
}

const openImagePreview = (message) => {
  const index = threadImageMessages.value.findIndex((item) => String(item.id) === String(message?.id))
  if (index < 0) {
    return
  }

  previewImageIndex.value = index
}

const closeImagePreview = () => {
  previewImageIndex.value = -1
}

const showPreviousPreviewImage = () => {
  const total = threadImageMessages.value.length
  if (!total) {
    return
  }

  previewImageIndex.value = (previewImageIndex.value - 1 + total) % total
}

const showNextPreviewImage = () => {
  const total = threadImageMessages.value.length
  if (!total) {
    return
  }

  previewImageIndex.value = (previewImageIndex.value + 1) % total
}

const toggleEmojiPicker = () => {
  emojiPickerVisible.value = !emojiPickerVisible.value
}

const appendEmojiToDraft = async (emoji) => {
  draft.value = `${draft.value}${emoji}`
  emojiPickerVisible.value = false
  await nextTick()
  draftTextareaRef.value?.focus?.()
}

const triggerImageUpload = () => {
  imageUploadInput.value?.click()
}

const sendThreadMessage = async (payload) => {
  if (!selectedThread.value) {
    return
  }

  if (selectedThread.value.kind === 'private' && isPrivateThreadBlocked.value) {
    throw new Error('当前私聊已被拉黑，暂时无法发送消息')
  }

  if (selectedThread.value.kind === 'group') {
    await sendGroupMessage(selectedThread.value.threadId, payload)
    return
  }

  await sendPrivateMessage({
    peerId: selectedThread.value.threadId,
    ...payload
  })
}

const refreshCurrentThreadAfterSend = async () => {
  await loadOverview()
  await ensureSelectedThread()
  if (selectedThread.value) {
    await loadThread(selectedThread.value, false)
  }
}

const handleImageUpload = async (event) => {
  const file = event?.target?.files?.[0]
  if (!file || !selectedThread.value) {
    if (event?.target) {
      event.target.value = ''
    }
    return
  }

  emojiPickerVisible.value = false
  try {
    await createPendingImageDraft(file)
  } catch (error) {
    toastError(error.message || '图片预览加载失败，请重新选择')
  } finally {
    if (event?.target) {
      event.target.value = ''
    }
  }
}

const isIncomingRealtimeMessage = (payload) => (
  String(payload?.senderId || '') !== String(currentUserId.value)
)

const resolveRealtimePrivatePeerId = (payload) => {
  const senderId = Number(payload?.senderId || 0)
  const receiverId = Number(payload?.receiverId || 0)
  const me = Number(currentUserId.value || 0)

  if (senderId && senderId !== me) {
    return senderId
  }

  if (receiverId && receiverId !== me) {
    return receiverId
  }

  return 0
}

const resolveRealtimeThreadSnippet = (payload) => {
  const content = String(payload?.content || '').trim()
  if (payload?.messageType === 'article') {
    const articlePayload = resolveArticleMessagePayload(payload)
    const articleTitle = String(articlePayload?.title || content || '').trim()
    return articleTitle ? `[文章] ${articleTitle}` : '[文章] 分享了一篇文章'
  }
  if (payload?.messageType === 'image') {
    return content && content !== '[图片]' ? content : '[图片]'
  }

  return content || '刚收到一条新消息'
}

const updateThreadCollection = (collection, threadKey, creator) => {
  let matched = false
  const nextItems = collection.map((item) => {
    if (item.threadKey !== threadKey) {
      return item
    }

    matched = true
    return creator(item)
  })

  if (!matched) {
    nextItems.unshift(creator(null))
  }

  return sortThreads(nextItems)
}

const upsertRealtimeThreadSummary = (payload) => {
  if (!payload) {
    return
  }

  if (payload.groupId) {
    const groupId = Number(payload.groupId || 0)
    if (!groupId) {
      return
    }

    const threadKey = `group-${groupId}`
    groups.value = updateThreadCollection(groups.value, threadKey, (existing) => ({
      ...(existing || {}),
      kind: 'group',
      threadId: groupId,
      threadKey,
      groupId,
      id: groupId,
      memberCount: Number(existing?.memberCount ?? 1),
      memberCountLabel: existing?.memberCountLabel || `${Number(existing?.memberCount ?? 1)} 位成员`,
      unreadCount: selectedThread.value?.threadKey === threadKey || !isIncomingRealtimeMessage(payload)
        ? 0
        : Number(existing?.unreadCount ?? 0) + 1,
      displayTitle: existing?.displayTitle || threadDetail.value?.name || '学习小组',
      displaySubtitle: resolveRealtimeThreadSnippet(payload),
      timeLabel: formatClock(payload.createTime, '刚刚'),
      accent: existing?.accent || threadDetail.value?.accent || 'from-blue-600 via-blue-500 to-cyan-500',
      sortTimestamp: resolveTimeValue(payload.createTime)
    }))
    return
  }

  const peerId = resolveRealtimePrivatePeerId(payload)
  if (!peerId) {
    return
  }

  const threadKey = `private-${peerId}`
  conversations.value = updateThreadCollection(conversations.value, threadKey, (existing) => ({
    ...(existing || {}),
    kind: 'private',
    threadId: peerId,
    threadKey,
    userId: peerId,
    avatar: existing?.avatar || (
      isIncomingRealtimeMessage(payload)
        ? payload?.senderAvatar || ''
        : selectedThread.value?.threadKey === threadKey
          ? selectedThread.value?.avatar || ''
          : ''
    ),
    unreadCount: selectedThread.value?.threadKey === threadKey || !isIncomingRealtimeMessage(payload)
      ? 0
      : Number(existing?.unreadCount ?? 0) + 1,
    status: existing?.status || 'online',
    signature: existing?.signature || (selectedThread.value?.threadKey === threadKey ? selectedThread.value?.signature || '' : ''),
    displayTitle: existing?.displayTitle || (
      isIncomingRealtimeMessage(payload)
        ? payload?.senderNickname || `学习伙伴 ${peerId}`
        : selectedThread.value?.threadKey === threadKey
          ? selectedThread.value?.displayTitle || `学习伙伴 ${peerId}`
          : `学习伙伴 ${peerId}`
    ),
    displaySubtitle: resolveRealtimeThreadSnippet(payload),
    timeLabel: formatClock(payload.createTime, '刚刚'),
    sortTimestamp: resolveTimeValue(payload.createTime)
  }))
}

const isCurrentThreadMessagePayload = (payload) => {
  if (!payload || !selectedThread.value) {
    return false
  }

  if (selectedThread.value.kind === 'group') {
    return String(payload.groupId || '') === String(selectedThread.value.threadId)
  }

  const peerId = resolveRealtimePrivatePeerId(payload)
  return String(peerId || '') === String(selectedThread.value.threadId)
}

const markThreadReadSilently = async (thread) => {
  if (!thread) {
    return
  }

  try {
    if (thread.kind === 'group') {
      await markGroupThreadRead(thread.threadId)
    } else {
      await markPrivateThreadRead(thread.threadId)
    }
    notifyMessageOverviewRefresh()
  } catch {
    // 实时已读失败时不打断会话展示。
  }
}

const appendRealtimeMessageToThread = async (payload) => {
  const nextMessage = normalizeMessages([payload])[0]
  if (!nextMessage) {
    return
  }

  const nextMessageId = String(nextMessage.id || '')
  if (messages.value.some((item) => String(item.id || '') === nextMessageId)) {
    upsertRealtimeThreadSummary(payload)
    return
  }

  messages.value = [...messages.value, nextMessage].sort((left, right) => {
    const leftTime = resolveTimeValue(left.createTime)
    const rightTime = resolveTimeValue(right.createTime)
    if (leftTime !== rightTime) {
      return leftTime - rightTime
    }

    return Number(left.id || 0) - Number(right.id || 0)
  })

  upsertRealtimeThreadSummary(payload)
  if (selectedThread.value) {
    selectedThread.value = {
      ...selectedThread.value,
      displaySubtitle: resolveRealtimeThreadSnippet(payload),
      timeLabel: formatClock(payload.createTime, '刚刚'),
      sortTimestamp: resolveTimeValue(payload.createTime),
      unreadCount: 0
    }
  }

  await nextTick()
  scrollMessagesToBottomImmediately()
  keepScrollPinnedForPendingImages()

  if (isIncomingRealtimeMessage(payload)) {
    await markThreadReadSilently(selectedThread.value)
  }
}

const syncRouteQuery = (thread, tab = activeTab.value) => {
  router.replace({
    query: {
      ...(tab && tab !== 'all' ? { tab } : {}),
      kind: thread.kind,
      id: String(thread.threadId),
      ...(thread.kind === 'private'
        ? {
            name: thread.displayTitle,
            intro: thread.signature || ''
          }
        : {})
    }
  }).catch(() => {})
}

const syncThreadReadState = async (thread) => {
  if (!thread?.unreadCount) {
    return
  }

  try {
    if (thread.kind === 'group') {
      await markGroupThreadRead(thread.threadId)
    } else {
      await markPrivateThreadRead(thread.threadId)
    }

    await loadOverview()
    const refreshedThread = allThreads.value.find((item) => item.threadKey === thread.threadKey)
    if (refreshedThread) {
      selectedThread.value = refreshedThread
    }
    notifyMessageOverviewRefresh()
  } catch {
    // 已读同步失败时保留当前会话内容，不打断用户继续阅读。
  }
}

const refreshRealtimeState = async () => {
  await loadOverview()
  notifyMessageOverviewRefresh()

  if (!selectedThread.value) {
    return
  }

  const refreshedThread = allThreads.value.find((item) => item.threadKey === selectedThread.value?.threadKey)
  if (!refreshedThread) {
    return
  }

  selectedThread.value = refreshedThread
  await loadThread(refreshedThread, false)
}

const loadCurrentThreadMessages = async ({ keepViewport = true, preserveDraft = true } = {}) => {
  if (!selectedThread.value) {
    return
  }

  const draftSnapshot = preserveDraft ? draft.value : ''
  const pendingImageSnapshot = preserveDraft && pendingImageDraft.value
    ? { ...pendingImageDraft.value }
    : null
  const pendingImageObjectUrlSnapshot = preserveDraft ? pendingImageObjectUrl.value : ''
  const previousScrollTop = keepViewport ? Number(messageScrollRef.value?.scrollTop ?? 0) : 0
  const previousScrollHeight = keepViewport ? Number(messageScrollRef.value?.scrollHeight ?? 0) : 0

  await loadThread(selectedThread.value, false)

  if (preserveDraft) {
    draft.value = draftSnapshot
    pendingImageDraft.value = pendingImageSnapshot
    pendingImageObjectUrl.value = pendingImageObjectUrlSnapshot
  }

  if (!keepViewport || !messageScrollRef.value) {
    return
  }

  await nextTick()
  const nextScrollHeight = Number(messageScrollRef.value.scrollHeight ?? 0)
  const heightDelta = Math.max(0, nextScrollHeight - previousScrollHeight)
  messageScrollRef.value.scrollTop = previousScrollTop + heightDelta
}

const handlePrivateBlockChanged = async (payload) => {
  const peerId = Number(payload?.peerId || 0)
  const isCurrentPrivateThread = (
    selectedThread.value?.kind === 'private' &&
    String(selectedThread.value.threadId) === String(peerId)
  )

  if (isCurrentPrivateThread) {
    privateBlockState.value = {
      blockedByMe: Boolean(payload?.blockedByMe),
      blockedByPeer: Boolean(payload?.blockedByPeer)
    }
    clearPendingImageDraft()
    emojiPickerVisible.value = false
  }

  if (String(payload?.operatorId || '') === String(currentUserId.value)) {
    if (payload?.action === 'blocked') {
      success('已拉黑对方，你将不再收到对方的私聊消息')
    } else {
      success('已解除拉黑，私聊已恢复')
    }
    return
  }

  if (payload?.action === 'blocked') {
    toastError('对方已将你拉黑，当前私聊已暂停')
    return
  }

  success('对方已解除拉黑，当前私聊已恢复')
}

const handleMessageErrorEvent = async (payload) => {
  if (!payload?.code) {
    return
  }

  if (payload.code === 'PRIVATE_CHAT_BLOCK_CHANGED') {
    await handlePrivateBlockChanged(payload)
    return
  }

  if (payload.code === 'PRIVATE_CHAT_BLOCKED') {
    if (
      selectedThread.value?.kind === 'private' &&
      String(selectedThread.value.threadId) === String(payload?.peerId || '')
    ) {
      await refreshPrivateBlockState(selectedThread.value)
      clearPendingImageDraft()
      emojiPickerVisible.value = false
    }
    toastError(payload.message || '当前私聊已被拉黑，暂时无法发送消息')
    return
  }

  toastError(payload.message || '消息状态更新失败，请稍后重试')
}

const handleInboxRefresh = async () => {
  await loadOverview()
  notifyMessageOverviewRefresh()
}

const handleNotificationRefresh = async () => {
  await loadOverview()
  if (!selectedThread.value) {
    return
  }

  const refreshedThread = allThreads.value.find((item) => item.threadKey === selectedThread.value?.threadKey)
  if (!refreshedThread) {
    await ensureSelectedThread()
    return
  }

  selectedThread.value = refreshedThread
  await loadCurrentThreadMessages({ keepViewport: true, preserveDraft: true })
}

const handleThreadMessage = async (payload) => {
  if (isCurrentThreadMessagePayload(payload)) {
    await appendRealtimeMessageToThread(payload)
    return
  }

  upsertRealtimeThreadSummary(payload)
  notifyMessageOverviewRefresh()
}

const loadThread = async (thread, shouldSyncRoute = true) => {
  if (!thread) {
    return
  }

  const isSwitchingThread = selectedThread.value?.threadKey !== thread.threadKey
  selectedThread.value = thread
  if (isSwitchingThread) {
    messageViewportReady.value = false
    clearPendingImageDraft()
  }
  shouldScrollToLatest.value = false
  emojiPickerVisible.value = false
  closeImagePreview()
  if (shouldSyncRoute) {
    syncRouteQuery(thread)
  }

  if (thread.kind !== 'private') {
    resetPrivateBlockState()
  }

  threadLoading.value = true
  threadLoadError.value = ''
  messages.value = []

  try {
    if (thread.kind === 'group') {
      const [historyResult, detailResult] = await Promise.allSettled([
        getMessageHistory({ groupId: thread.threadId, limit: 20 }),
        getStudyGroupDetail(thread.threadId)
      ])

      if (historyResult.status === 'fulfilled') {
        messages.value = normalizeMessages(extractRecords(historyResult.value), true)
        shouldScrollToLatest.value = true
      } else {
        threadLoadError.value = historyResult.reason?.message || '群聊消息加载失败'
      }

      const groupSeed = {
        groupId: thread.threadId,
        id: thread.threadId,
        name: thread.displayTitle,
        summary: thread.displaySubtitle,
        memberCount: thread.memberCount,
        memberCountLabel: thread.memberCountLabel,
        accent: thread.accent
      }
      threadDetail.value = normalizeGroupDetail(
        detailResult.status === 'fulfilled'
          ? { ...groupSeed, ...detailResult.value }
          : groupSeed,
        thread.threadId
      )

      if (historyResult.status === 'rejected' || detailResult.status === 'rejected') {
        toastError(threadLoadError.value || detailResult.reason?.message || '会话加载失败，请稍后重试')
      }
      await syncThreadReadState(thread)
      return
    }

    await refreshPrivateBlockState(thread)
    const historyPayload = await getMessageHistory({ peerId: thread.threadId, limit: 20 })
    messages.value = normalizeMessages(extractRecords(historyPayload), true)
    shouldScrollToLatest.value = true
    threadDetail.value = buildPrivateThreadDetail(thread)
    await syncThreadReadState(thread)
  } catch (error) {
    shouldScrollToLatest.value = false
    messages.value = []
    threadDetail.value = thread.kind === 'group'
      ? normalizeGroupDetail(
          {
            groupId: thread.threadId,
            id: thread.threadId,
            name: thread.displayTitle,
            summary: thread.displaySubtitle,
            memberCount: thread.memberCount,
            memberCountLabel: thread.memberCountLabel,
            accent: thread.accent
          },
          thread.threadId
        )
      : buildPrivateThreadDetail(thread)
    threadLoadError.value = error.message || '会话消息加载失败'
    toastError(threadLoadError.value)
  } finally {
    threadLoading.value = false
    if (shouldScrollToLatest.value && messages.value.length) {
      await scrollMessagesToBottom()
      keepScrollPinnedForPendingImages()
      shouldScrollToLatest.value = false
    }
    if (isSwitchingThread) {
      await nextTick()
      messageViewportReady.value = true
    }
  }
}

const ensureSelectedThread = async () => {
  const routeKind = String(route.query.kind || '')
  const routeId = String(route.query.id || '')
  const matchFromRoute = allThreads.value.find(
    (item) => item.kind === routeKind && String(item.threadId) === routeId
  )
  const currentMatch = selectedThread.value
    ? allThreads.value.find((item) => item.threadKey === selectedThread.value.threadKey)
    : null
  const routePrivateThread = matchFromRoute ? null : createRoutePrivateThread()
  const nextThread = matchFromRoute || routePrivateThread || currentMatch || visibleThreads.value[0]

  if (!nextThread) {
    selectedThread.value = null
    threadDetail.value = null
    threadLoadError.value = ''
    messages.value = []
    return
  }

  if (selectedThread.value?.threadKey === nextThread.threadKey) {
    selectedThread.value = nextThread
    return
  }

  await loadThread(nextThread, !matchFromRoute)
}

const sendCurrentMessage = async () => {
  const content = draft.value.trim()
  if ((!content && !pendingImageDraft.value) || !selectedThread.value) {
    return
  }

  sending.value = true
  emojiPickerVisible.value = false
  try {
    if (pendingImageDraft.value) {
      imageUploading.value = true
      const uploadPayload = await uploadImageAsset(pendingImageDraft.value.file, 'chat')
      const imageUploadUrl = normalizeMediaAssetUrl(uploadPayload?.url)
      if (!imageUploadUrl) {
        throw new Error('图片上传成功，但未返回有效地址')
      }

      await sendThreadMessage({
        content: content || '[图片]',
        messageType: 'image',
        attachmentUrl: imageUploadUrl,
        attachmentData: JSON.stringify({
          ...pendingImageDraft.value.meta,
          url: imageUploadUrl
        })
      })
    } else {
      await sendThreadMessage({
        content,
        messageType: resolveDraftMessageType(content)
      })
    }
    draft.value = ''
    clearPendingImageDraft()
    await refreshCurrentThreadAfterSend()
    success('消息已发送')
  } catch (error) {
    toastError(error.message || '消息发送失败，请稍后重试')
  } finally {
    imageUploading.value = false
    sending.value = false
  }
}

watch(activeTab, async (tab) => {
  if (String(route.query.tab || 'all') !== tab) {
    if (selectedThread.value) {
      syncRouteQuery(selectedThread.value, tab)
    } else {
      router.replace({
        query: {
          ...(tab !== 'all' ? { tab } : {})
        }
      }).catch(() => {})
    }
  }

  if (tab === 'all') {
    return
  }

  const pool = tab === 'group' ? groups.value : conversations.value
  if (!pool.find((item) => item.threadKey === selectedThread.value?.threadKey) && pool[0]) {
    await loadThread(pool[0])
  }
})

watch(
  () => route.query,
  async () => {
    const nextTab = resolveRouteTab()
    if (activeTab.value !== nextTab) {
      activeTab.value = nextTab
      return
    }

    if (!loading.value) {
      await ensureSelectedThread()
    }
  }
)

onMounted(async () => {
  composerHeight.value = readStoredComposerHeight()
  activeTab.value = resolveRouteTab()
  await loadOverview()
  await ensureSelectedThread()
  connect()
})

watch(isConnected, (connected) => {
  if (!connected) {
    return
  }

  subscribe(inboxDestination, handleInboxRefresh)
  subscribe(notificationDestination, handleNotificationRefresh)
  subscribe(errorDestination, handleMessageErrorEvent)

  if (currentThreadDestination.value) {
    subscribe(currentThreadDestination.value, handleThreadMessage)
  }
})

watch(currentThreadDestination, (nextDestination, previousDestination) => {
  if (previousDestination) {
    unsubscribe(previousDestination)
  }

  if (!isConnected.value || !nextDestination) {
    return
  }

  const destination = nextDestination
  subscribe(destination, handleThreadMessage)
})

watch(threadImageMessages, (items) => {
  if (!items.length) {
    closeImagePreview()
    return
  }

  if (previewImageIndex.value >= items.length) {
    previewImageIndex.value = items.length - 1
  }
})

onBeforeUnmount(() => {
  stopComposerResize()
  clearPendingImageDraft()
  unsubscribe(inboxDestination)
  unsubscribe(notificationDestination)
  unsubscribe(errorDestination)
  if (currentThreadDestination.value) {
    unsubscribe(currentThreadDestination.value)
  }
  disconnect()
})
</script>

<template>
  <section class="mx-auto max-w-[1360px] space-y-2 xl:flex xl:h-[calc(100dvh-7.5rem)] xl:flex-col xl:overflow-hidden">
    <AppSectionHeading
      eyebrow="Messages"
      title="消息中心"
    >
      <template #actions>
        <RouterLink
          to="/groups"
          class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600 hover:-translate-y-0.5"
        >
          <AppIcon name="groups" class="text-[18px]" />
          <span>学习小组</span>
        </RouterLink>
      </template>
    </AppSectionHeading>

    <AppSurfaceCard variant="strong" padding="md" class="overflow-hidden xl:min-h-0 xl:flex-1">
      <div class="grid gap-0 xl:h-full xl:grid-cols-[244px_minmax(0,1fr)_224px]">
        <aside class="flex min-h-[420px] flex-col gap-3.5 pb-4 xl:min-h-0 xl:pb-0 xl:pr-3.5">
          <div class="flex items-center justify-between">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Inbox</p>
              <h3 class="mt-1.5 text-lg font-black text-slate-900">会话列表</h3>
            </div>
            <span class="rounded-full bg-slate-100 px-2.5 py-1 text-[11px] font-black text-slate-500">
              {{ visibleThreads.length }}
            </span>
          </div>

          <div class="flex rounded-[16px] bg-slate-100 p-1">
            <button
              type="button"
              class="flex-1 rounded-[12px] px-2 py-1.5 text-[12px] font-black transition"
              :class="activeTab === 'all' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-500'"
              @click="activeTab = 'all'"
            >
              全部
            </button>
            <button
              type="button"
              class="flex-1 rounded-[12px] px-2 py-1.5 text-[12px] font-black transition"
              :class="activeTab === 'group' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-500'"
              @click="activeTab = 'group'"
            >
              小组
            </button>
            <button
              type="button"
              class="flex-1 rounded-[12px] px-2 py-1.5 text-[12px] font-black transition"
              :class="activeTab === 'private' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-500'"
              @click="activeTab = 'private'"
            >
              私信
            </button>
          </div>

          <div v-if="loading" class="flex-1 space-y-2 overflow-y-auto pr-1">
            <div v-for="index in 5" :key="index" class="h-12 animate-pulse rounded-[16px] bg-slate-100"></div>
          </div>

          <div v-else-if="visibleThreads.length" class="min-h-0 flex-1 space-y-2 overflow-y-auto pr-1">
            <button
              v-for="thread in visibleThreads"
              :key="thread.threadKey"
              type="button"
              class="flex w-full items-start gap-2 rounded-[16px] border px-2.5 py-2 text-left transition"
              :class="selectedThread?.threadKey === thread.threadKey
                ? 'border-blue-100 bg-blue-50/70'
                : 'border-slate-100 bg-white hover:border-slate-200 hover:bg-slate-50/80'"
              @click="loadThread(thread)"
            >
              <div
                v-if="thread.kind === 'group'"
                class="flex h-9 w-9 shrink-0 items-center justify-center rounded-[14px] text-white shadow-sm"
                :class="`bg-gradient-to-br ${thread.accent}`"
              >
                <AppIcon :name="thread.kind === 'group' ? 'groups' : 'person'" class="text-[17px]" />
              </div>
              <AppUserAvatar
                v-else
                :src="thread.avatar"
                :alt="thread.displayTitle"
                :fallback="getAvatarFallback({ nickname: thread.displayTitle })"
                class="h-9 w-9 shrink-0 rounded-[14px] text-[13px] font-black shadow-sm ring-1 ring-slate-200/80"
              />

              <div class="min-w-0 flex-1">
                <div class="flex items-center justify-between gap-2">
                  <p class="truncate text-[12px] font-black text-slate-900">{{ thread.displayTitle }}</p>
                  <span class="shrink-0 text-[11px] font-semibold text-slate-400">{{ thread.timeLabel }}</span>
                </div>
                <p class="mt-0.5 truncate text-[11px] leading-[1.15rem] text-slate-500">{{ thread.displaySubtitle }}</p>
                <div class="mt-1.5 flex items-center justify-between gap-2">
                  <span class="truncate text-[10px] font-semibold text-slate-400">
                    {{ thread.kind === 'group' ? thread.memberCountLabel : (thread.signature || '保持沟通') }}
                  </span>
                  <span
                    v-if="thread.unreadCount"
                    class="inline-flex min-w-5 items-center justify-center rounded-full bg-red-500 px-1.5 py-[3px] text-[10px] font-black text-white"
                  >
                    {{ thread.unreadCount }}
                  </span>
                </div>
              </div>
            </button>
          </div>

          <AppStateBlock
            v-else
            icon="forum"
            title="暂时没有会话"
            message="加入学习小组或开始新的私信后，这里会出现真实消息会话。"
          />
        </aside>

        <div class="flex min-h-[600px] flex-col border-t border-slate-100 pt-1 xl:min-h-0 xl:border-t-0 xl:border-l xl:border-slate-100 xl:px-3.5 xl:pt-0">
          <template v-if="selectedThread">
            <div class="flex items-center justify-between gap-2 border-b border-slate-100 pb-1">
              <div class="flex min-w-0 items-center gap-2">
                <div
                  v-if="selectedThread.kind === 'group' && !currentThreadAvatarSrc"
                  class="flex h-9 w-9 shrink-0 items-center justify-center rounded-[15px] text-white shadow-sm"
                  :class="`bg-gradient-to-br ${threadDetail?.accent || selectedThread.accent}`"
                >
                  <AppIcon name="groups" class="text-[17px]" />
                </div>
                <component
                  v-else
                  :is="currentThreadProfileLink ? RouterLink : 'div'"
                  :to="currentThreadProfileLink || undefined"
                  class="shrink-0"
                >
                  <AppUserAvatar
                    :src="currentThreadAvatarSrc"
                    :alt="selectedThread.displayTitle"
                    :fallback="currentThreadAvatarFallback"
                    class="h-9 w-9 rounded-[15px] text-sm font-black shadow-sm ring-1 ring-slate-200/80"
                    :class="currentThreadProfileLink ? 'cursor-pointer transition-transform hover:scale-[1.02]' : ''"
                  />
                </component>

                <div class="min-w-0">
                  <p class="text-[9px] font-black uppercase tracking-[0.22em] text-slate-400">
                    {{ selectedThread.kind === 'group' ? 'Group Chat' : 'Private Chat' }}
                  </p>
                  <h3 class="truncate text-[14px] font-black text-slate-900">{{ selectedThread.displayTitle }}</h3>
                  <p class="truncate text-[10px] text-slate-500">
                    {{ selectedThread.kind === 'group' ? selectedThread.memberCountLabel : (selectedThread.signature || '学习协作进行中') }}
                  </p>
                </div>
              </div>
              <RouterLink
                v-if="selectedThread.kind === 'group'"
                :to="`/groups/${selectedThread.threadId}`"
                class="inline-flex items-center gap-1.5 rounded-full border border-slate-200 bg-white px-2.5 py-1 text-[10px] font-semibold text-slate-600 hover:-translate-y-0.5"
              >
                <AppIcon name="info" class="text-[14px]" />
                <span>查看小组</span>
              </RouterLink>
            </div>

            <div v-if="threadLoading" class="min-h-0 flex-1 space-y-3 overflow-y-auto bg-white py-3">
              <div
                v-for="index in 6"
                :key="index"
                class="h-14 animate-pulse rounded-[18px] bg-white shadow-none"
              ></div>
            </div>

                <div
                  v-else-if="messages.length"
                  ref="messageScrollRef"
                  class="min-h-0 flex-1 space-y-2.5 overflow-y-auto overflow-x-hidden bg-[linear-gradient(180deg,rgba(248,250,252,0.92),rgba(255,255,255,0.96))] px-3 py-2.5 transition-opacity duration-100 [overflow-anchor:none] [scroll-behavior:auto] md:px-3.5"
                  :class="messageViewportReady ? 'opacity-100' : 'pointer-events-none opacity-0'"
                >
                  <div
                    v-for="item in threadTimeline"
                    :key="item.key"
                  >
                <div
                  v-if="item.type === 'divider'"
                  class="py-1 text-center"
                >
                  <span class="inline-flex rounded-full bg-white/92 px-3 py-1 text-[11px] font-semibold text-slate-400">
                    {{ item.label }}
                  </span>
                </div>

                <div
                  v-else
                  class="flex items-end gap-2"
                  :class="isMineMessage(item.message) ? 'ml-auto flex-row-reverse' : 'mr-auto'"
                >
                  <component
                    :is="resolveMessageProfileLink(item.message) ? RouterLink : 'div'"
                    :to="resolveMessageProfileLink(item.message) || undefined"
                    class="shrink-0"
                  >
                    <AppUserAvatar
                      :src="resolveMessageAvatarSrc(item.message)"
                      :alt="resolveMessageDisplayName(item.message)"
                      :fallback="resolveMessageAvatarFallback(item.message)"
                      class="h-9 w-9 rounded-2xl text-xs font-black shadow-sm ring-1 ring-slate-200/80"
                      :class="resolveMessageProfileLink(item.message) ? 'cursor-pointer transition-transform hover:scale-[1.02]' : ''"
                    />
                  </component>

                  <div class="max-w-[min(78%,34rem)] min-w-0">
                    <div
                      class="mb-1 flex items-center gap-2 px-1 text-[11px] font-semibold"
                      :class="isMineMessage(item.message) ? 'justify-end text-slate-400' : 'justify-start text-slate-400'"
                    >
                      <span>{{ resolveMessageDisplayName(item.message) }}</span>
                      <span>{{ item.message.createdAtLabel }}</span>
                    </div>
                    <div
                      class="inline-block max-w-full rounded-[22px] px-4 py-3 shadow-sm"
                      :class="resolveMessageBubbleClass(item.message)"
                    >
                      <template v-if="item.message.messageType === 'article'">
                        <button
                          type="button"
                          class="block w-[min(300px,66vw)] rounded-[20px] border border-slate-200 bg-white p-2.5 text-left transition hover:-translate-y-0.5 hover:border-slate-300 hover:bg-slate-50/40"
                          @click="openArticleMessage(item.message)"
                        >
                          <div class="flex items-start gap-2.5">
                            <div class="flex h-[58px] w-[58px] shrink-0 items-center justify-center overflow-hidden rounded-[14px] bg-slate-100">
                              <img
                                v-if="resolveArticleMessagePayload(item.message)?.coverUrl"
                                :src="resolveArticleMessagePayload(item.message)?.coverUrl"
                                alt="文章封面"
                                class="h-full w-full object-cover"
                              >
                              <AppIcon v-else name="article" class="text-[24px] text-slate-400" />
                            </div>
                            <div class="min-w-0 flex-1">
                              <p class="text-[10px] font-black uppercase tracking-[0.16em] text-slate-400">文章分享</p>
                              <h4 class="mt-0.5 line-clamp-2 text-[13px] font-black leading-5 text-slate-900">
                                {{ resolveArticleMessagePayload(item.message)?.title || '分享文章' }}
                              </h4>
                              <p
                                v-if="resolveArticleMessagePayload(item.message)?.summary"
                                class="mt-1 line-clamp-2 text-[11px] leading-4.5 text-slate-500"
                              >
                                {{ resolveArticleMessagePayload(item.message)?.summary }}
                              </p>
                              <div class="mt-1.5 flex items-center justify-between gap-2">
                                <p
                                  v-if="resolveArticleMessagePayload(item.message)?.authorName"
                                  class="truncate text-[10px] font-semibold text-slate-400"
                                >
                                  {{ resolveArticleMessagePayload(item.message)?.authorName }}
                                </p>
                                <p class="shrink-0 text-[10px] font-semibold text-blue-600">
                                  查看详情
                                </p>
                              </div>
                            </div>
                          </div>
                        </button>
                      </template>
                      <template v-else-if="item.message.messageType === 'image'">
                        <img
                          v-if="resolveMessageImageUrl(item.message)"
                          :src="resolveMessageImageUrl(item.message)"
                          alt="聊天图片"
                          class="block h-auto max-h-[240px] w-auto max-w-[min(220px,56vw)] cursor-zoom-in rounded-[18px]"
                          :style="resolveMessageImageStyle(item.message)"
                          @click="openImagePreview(item.message)"
                        >
                        <p v-if="resolveImageMessageCaption(item.message)" class="mt-2 text-sm leading-6 text-slate-600">
                          {{ resolveImageMessageCaption(item.message) }}
                        </p>
                      </template>
                      <p v-else :class="resolveMessageTextClass(item.message)">
                        {{ item.message.content }}
                      </p>
                      </div>
                    </div>
                  </div>
                  <div ref="messageBottomRef" class="h-px w-full [overflow-anchor:auto]" aria-hidden="true"></div>
                </div>
            </div>

            <div v-else class="flex min-h-0 flex-1 flex-col items-center justify-center px-6 py-10 text-center">
              <AppIcon
                :name="selectedThread.kind === 'group' ? 'forum' : 'chat_bubble'"
                class="text-[42px] text-slate-300"
              />
              <p class="mt-4 text-lg font-black text-slate-900">
                {{ threadLoadError || (selectedThread.kind === 'group' ? '这个小组还没有历史消息' : '你们的私信还没有历史消息') }}
              </p>
              <p class="mt-2 max-w-md text-sm leading-7 text-slate-500">
                {{
                  threadLoadError
                    ? '你可以稍后重试，或者直接发送一条新消息。'
                    : '发出第一条消息后，这里就会显示真实会话记录。'
                }}
              </p>
            </div>

            <div class="border-t border-slate-100 pt-1">
              <input
                ref="imageUploadInput"
                type="file"
                accept="image/png,image/jpeg,image/webp"
                class="hidden"
                @change="handleImageUpload"
              >
              <div
                v-if="emojiPickerVisible"
                class="mb-3 rounded-[22px] border border-slate-200 bg-white p-3 shadow-sm"
              >
                <div class="flex flex-wrap gap-2">
                  <button
                    v-for="emoji in emojiOptions"
                    :key="emoji"
                    type="button"
                    class="inline-flex h-10 w-10 items-center justify-center rounded-2xl bg-slate-50 text-[1.35rem] transition hover:-translate-y-0.5 hover:bg-blue-50"
                    @click="appendEmojiToDraft(emoji)"
                  >
                    {{ emoji }}
                  </button>
                </div>
              </div>
              <div class="flex items-end gap-2">
                <div class="relative min-w-0 flex-1 rounded-[22px] border border-slate-200 bg-white px-4 py-2.5 shadow-[0_8px_24px_rgba(15,23,42,0.06)]">
                  <div
                    class="absolute inset-x-0 top-0 z-10 h-3 cursor-row-resize touch-none"
                    title="拖动顶部调整输入框高度"
                    role="separator"
                    aria-orientation="horizontal"
                    @pointerdown="startComposerResize"
                  >
                    <div
                      class="mx-auto mt-1 h-1 w-12 rounded-full transition"
                      :class="isComposerResizing ? 'bg-blue-400' : 'bg-slate-200'"
                    ></div>
                  </div>
                  <textarea
                    ref="draftTextareaRef"
                    v-model="draft"
                    rows="2"
                    :disabled="sending || imageUploading || isPrivateThreadBlocked"
                    :style="{ height: `${composerHeight}px` }"
                    class="min-h-[42px] max-h-[220px] w-full overflow-y-auto border-none bg-transparent px-0 py-0 text-[15px] leading-6 text-slate-700 outline-none ring-0"
                    :placeholder="privateBlockPlaceholder"
                    @keydown.enter.exact.prevent="sendCurrentMessage"
                  ></textarea>
                  <div
                    v-if="pendingImageDraft"
                    class="mt-2 flex items-center gap-2 rounded-[16px] bg-slate-50 px-2.5 py-2"
                  >
                    <img
                      :src="pendingImageDraft.previewUrl"
                      alt="待发送图片预览"
                      class="block h-auto max-h-14 w-auto max-w-[72px] shrink-0 rounded-[12px]"
                    >
                    <div class="min-w-0 flex-1">
                      <p class="truncate text-[11px] font-semibold text-slate-600">
                        {{ pendingImageDraft.name }}
                      </p>
                    </div>
                    <button
                      type="button"
                      class="inline-flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-white text-slate-500 transition hover:bg-slate-100 hover:text-slate-900"
                      title="移除图片"
                      @click="clearPendingImageDraft"
                    >
                      <AppIcon name="close" class="text-[14px]" />
                    </button>
                  </div>
                  <div class="mt-1.5 flex items-center justify-between">
                    <div class="flex items-center gap-1">
                      <button
                        type="button"
                        class="inline-flex h-8 w-8 items-center justify-center rounded-full text-slate-500 transition hover:bg-blue-50 hover:text-blue-600 disabled:opacity-60"
                        :disabled="sending || imageUploading || !selectedThread || isPrivateThreadBlocked"
                        title="表情"
                        @click="toggleEmojiPicker"
                      >
                        <AppIcon name="mood" class="text-[17px]" />
                      </button>
                      <button
                        type="button"
                        class="inline-flex h-8 w-8 items-center justify-center rounded-full text-slate-500 transition hover:bg-blue-50 hover:text-blue-600 disabled:opacity-60"
                        :disabled="sending || imageUploading || !selectedThread || isPrivateThreadBlocked"
                        :title="imageUploading ? '上传中' : '选择图片'"
                        @click="triggerImageUpload"
                      >
                        <AppIcon name="image" class="text-[17px]" />
                      </button>
                    </div>
                    <span v-if="imageUploading" class="text-[11px] font-semibold text-slate-400">图片上传中...</span>
                  </div>
                </div>
                <button
                  type="button"
                  class="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-slate-900 text-white transition hover:-translate-y-0.5 disabled:translate-y-0 disabled:opacity-60"
                  :disabled="sending || imageUploading || !canSendCurrentMessage || isPrivateThreadBlocked"
                  @click="sendCurrentMessage"
                >
                  <AppIcon name="send" class="text-[17px]" />
                </button>
              </div>
            </div>
          </template>

          <div v-else class="flex flex-1 flex-col items-center justify-center text-center">
            <AppIcon name="chat_bubble" class="text-[40px] text-slate-300" />
            <p class="mt-4 text-lg font-black text-slate-900">先选择一个会话</p>
            <p class="mt-2 max-w-md text-sm leading-7 text-slate-500">
              左侧会展示你已加入的小组和最近私信，点开后就能继续查看历史消息与发送内容。
            </p>
          </div>
        </div>

        <aside class="flex min-h-[280px] flex-col gap-3 border-t border-slate-100 pt-4 xl:min-h-0 xl:border-t-0 xl:border-l xl:border-slate-100 xl:pl-3.5 xl:pt-0">
          <div>
            <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Detail</p>
            <h3 class="mt-1 text-base font-black text-slate-900">当前会话信息</h3>
          </div>

          <template v-if="threadDetail && selectedThread?.kind === 'group'">
            <div class="rounded-[18px] bg-gradient-to-br p-3.5 text-white" :class="threadDetail.accent">
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-white/70">{{ threadDetail.category }}</p>
              <h4 class="mt-2 text-base font-black tracking-tight">{{ threadDetail.name }}</h4>
              <p class="mt-1.5 text-[13px] leading-5 text-white/82">{{ threadDetail.summary }}</p>
            </div>

            <div class="rounded-[16px] bg-orange-50/80 p-2.5 text-[13px] leading-5 text-slate-600">
              {{ threadDetail.notice }}
            </div>

            <div class="space-y-2 rounded-[16px] bg-slate-50/80 p-2.5">
              <div class="flex items-center justify-between text-[13px]">
                <span class="text-slate-500">成员规模</span>
                <span class="font-black text-slate-900">{{ threadDetail.memberCountLabel }}</span>
              </div>
              <div class="flex items-center justify-between text-[13px]">
                <span class="text-slate-500">在线状态</span>
                <span class="font-black text-slate-900">{{ threadDetail.onlineCountLabel }}</span>
              </div>
            </div>

            <div v-if="threadDetail.memberHighlights.length" class="space-y-2">
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Members</p>
              <div
                v-for="member in threadDetail.memberHighlights"
                :key="member.userId"
                class="flex items-center gap-2.5 rounded-[14px] border border-slate-100 bg-white p-2.5"
              >
                <AppUserAvatar
                  :src="member.avatar"
                  :alt="member.nickname"
                  :fallback="getAvatarFallback({ nickname: member.nickname })"
                  class="h-9 w-9 rounded-2xl text-xs font-black ring-1 ring-slate-200/80"
                />
                <div class="min-w-0">
                    <p class="truncate text-[13px] font-black text-slate-900">{{ member.nickname }}</p>
                    <p class="text-xs text-slate-500">{{ member.role || '学习伙伴' }}</p>
                  </div>
                </div>
              </div>
          </template>

          <template v-else-if="threadDetail">
            <div class="rounded-[18px] bg-slate-50/80 p-3.5">
              <AppUserAvatar
                :src="threadDetail.avatar"
                :alt="threadDetail.title"
                :fallback="getAvatarFallback({ nickname: threadDetail.title })"
                class="h-11 w-11 rounded-[16px] text-sm font-black ring-1 ring-slate-200/80"
              />
              <h4 class="mt-2.5 text-[15px] font-black text-slate-900">{{ threadDetail.title }}</h4>
                  </div>

            <div
              v-if="isPrivateThreadBlocked"
              class="rounded-[16px] border border-rose-200 bg-rose-50/80 p-3 text-[13px] leading-5 text-rose-600"
            >
              当前私聊已被拉黑，解除后才可恢复发送与接收。
            </div>

            <div class="flex flex-wrap gap-1.5">
              <button
                type="button"
                class="inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[11px] font-semibold transition hover:-translate-y-0.5"
                :class="privateBlockState.blockedByMe ? 'border-emerald-200 bg-emerald-50 text-emerald-600' : 'border-rose-200 bg-rose-50 text-rose-600'"
                @click="togglePrivateBlockState"
              >
                <AppIcon name="shield" class="text-[13px]" />
                <span>{{ privateBlockState.blockedByMe ? '解除拉黑' : '拉黑对方' }}</span>
              </button>
              <span
                v-for="badge in threadDetail.badges"
                :key="badge"
                class="rounded-full bg-slate-100 px-2.5 py-1 text-[11px] font-semibold text-slate-500"
              >
                {{ badge }}
              </span>
            </div>
          </template>

          <AppStateBlock
            v-else
            icon="groups"
            title="还没有可展示的会话信息"
            message="先在左侧选择一个真实会话，或者从学习小组 / 用户主页发起新的聊天。"
          />

          
        </aside>
      </div>
    </AppSurfaceCard>

    <div
      v-if="previewImage"
      class="fixed inset-0 z-50 flex items-center justify-center bg-[rgba(248,250,252,0.78)] px-4 py-6 backdrop-blur-md"
      @click="closeImagePreview"
    >
      <div class="relative mx-auto flex w-full max-w-[1040px] flex-col gap-4" @click.stop>
        <div class="flex items-center justify-between gap-3">
          <div class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white/92 px-3 py-1.5 text-[12px] font-black text-slate-700 shadow-sm">
            <AppIcon name="image" class="text-[15px]" />
            <span>图片预览 {{ previewImageCounter }}</span>
          </div>
          <button
            type="button"
            class="inline-flex h-10 w-10 items-center justify-center rounded-full border border-slate-200 bg-white/92 text-slate-600 shadow-sm transition hover:bg-white hover:text-slate-900"
            @click="closeImagePreview"
          >
            <AppIcon name="close" class="text-[18px]" />
          </button>
        </div>

        <div class="relative overflow-hidden rounded-[28px] border border-slate-200 bg-white/92 p-3 shadow-2xl shadow-slate-900/10">
          <button
            v-if="threadImageMessages.length > 1"
            type="button"
            class="absolute left-4 top-1/2 z-10 inline-flex h-11 w-11 -translate-y-1/2 items-center justify-center rounded-full border border-slate-200 bg-white/92 text-slate-600 shadow-sm transition hover:bg-white hover:text-slate-900"
            @click="showPreviousPreviewImage"
          >
            <AppIcon name="chevron_left" class="text-[20px]" />
          </button>
          <button
            v-if="threadImageMessages.length > 1"
            type="button"
            class="absolute right-4 top-1/2 z-10 inline-flex h-11 w-11 -translate-y-1/2 items-center justify-center rounded-full border border-slate-200 bg-white/92 text-slate-600 shadow-sm transition hover:bg-white hover:text-slate-900"
            @click="showNextPreviewImage"
          >
            <AppIcon name="chevron_right" class="text-[20px]" />
          </button>

          <div class="rounded-[22px] border border-slate-200/80 bg-[linear-gradient(45deg,#f8fafc_25%,transparent_25%,transparent_75%,#f8fafc_75%,#f8fafc),linear-gradient(45deg,#f8fafc_25%,transparent_25%,transparent_75%,#f8fafc_75%,#f8fafc)] bg-[length:28px_28px] bg-[position:0_0,14px_14px] bg-white p-4">
            <img
              :src="resolveMessageImageUrl(previewImage)"
              alt="聊天图片大图预览"
              class="mx-auto max-h-[78vh] w-auto max-w-full rounded-[22px] object-contain"
            >
          </div>
        </div>

        <div
          v-if="resolveImageMessageCaption(previewImage)"
          class="rounded-[18px] border border-slate-200 bg-white/92 px-4 py-3 text-sm leading-6 text-slate-600 shadow-sm"
        >
          {{ resolveImageMessageCaption(previewImage) }}
        </div>
      </div>
    </div>
  </section>
</template>
