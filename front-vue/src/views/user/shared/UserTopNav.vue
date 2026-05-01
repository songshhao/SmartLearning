<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import {
  deleteNotification,
  getNotificationList,
  getNotificationUnreadCount,
  markAllNotificationsRead,
  markNotificationRead
} from '../../../api/notification'
import { getPublicSystemSettings } from '../../../api/system'
import { useAuth } from '../../../composables/useAuth'
import { useMessage } from '../../../composables/useMessage'
import { getMessageOverview } from '../../../shared/api/messaging'
import { getAvatarFallback } from './session'
import { isRouteActive, resolveNavigationItems, topNavItems } from './navigation'

const MESSAGE_CENTER_REFRESH_INTERVAL = 15000
const SYSTEM_NOTIFICATION_TYPES = new Set([
  'SYSTEM',
  'STUDY_GROUP_MEMBER_REMOVED',
  'ADMIN_USER_BANNED',
  'ADMIN_USER_UNBANNED',
  'ADMIN_ARTICLE_REJECTED',
  'ADMIN_ARTICLE_APPROVED',
  'ADMIN_ARTICLE_DELETED'
])

let messageCenterRefreshTimer = null
let messageCenterPulseTimer = null

const props = defineProps({
  user: {
    type: Object,
    default: () => ({})
  },
  isAuthenticated: {
    type: Boolean,
    default: false
  }
})

const route = useRoute()
const router = useRouter()
const { checkAuth, logout } = useAuth()
const { connect, subscribe, unsubscribe, disconnect } = useMessage()
const brandSettings = ref({
  siteName: '智学 AI 社区',
  siteSlogan: 'SmartLearning'
})

const avatarFallback = computed(() => getAvatarFallback(props.user))
const navItems = computed(() => resolveNavigationItems(topNavItems, props.isAuthenticated))
const createEntryLabel = computed(() => (props.isAuthenticated ? '开始创作' : '登录后创作'))
const createEntryTarget = computed(() => (props.isAuthenticated ? '/creator/article' : '/login'))
const brandSiteName = computed(() => brandSettings.value.siteName || '智学 AI 社区')
const brandMetaText = computed(() => brandSettings.value.siteSlogan || 'SmartLearning')
const isAccountMenuOpen = ref(false)
const accountMenuRef = ref(null)
const isMessageCenterDialogOpen = ref(false)
const messageCenterDialogRef = ref(null)
const activeMessageCenterTab = ref('message')
const messageUnreadCount = ref(0)
const notificationUnreadCount = ref(0)
const systemNotificationUnreadCount = ref(0)
const interactionNotificationUnreadCount = ref(0)
const notificationItems = ref([])
const notificationLoading = ref(false)
const notificationError = ref('')
const interactionNotificationItems = ref([])
const interactionNotificationLoading = ref(false)
const interactionNotificationError = ref('')
const notificationActionLoadingId = ref(null)
const readAllLoading = ref(false)
const messageReminderItems = ref([])
const messageReminderLoading = ref(false)
const messageReminderError = ref('')
const notificationRealtimeDestination = '/user/queue/notifications'
const inboxRealtimeDestination = '/user/queue/inbox'
const isRealtimeConnected = ref(false)
const showMessageCenterPulse = ref(false)

const isMessageCenterActive = computed(() => (
  isMessageCenterDialogOpen.value || route.path.startsWith('/messages')
))
const messageCenterUnreadCount = computed(() => messageUnreadCount.value + notificationUnreadCount.value)
const messageCenterUnreadLabel = computed(() => {
  if (messageCenterUnreadCount.value > 99) {
    return '99+'
  }

  return String(messageCenterUnreadCount.value)
})
const messageCenterTabs = computed(() => ([
  {
    key: 'message',
    label: '消息提醒',
    count: messageUnreadCount.value
  },
  {
    key: 'interaction',
    label: '互动提醒',
    count: interactionNotificationUnreadCount.value
  },
  {
    key: 'system',
    label: '系统通知',
    count: systemNotificationUnreadCount.value
  }
]))

const normalizeUnreadCount = (value) => {
  const count = Number(value ?? 0)
  return Number.isFinite(count) && count > 0 ? count : 0
}

const sumUnreadCounts = (items = []) => items.reduce(
  (total, item) => total + normalizeUnreadCount(item?.unreadCount),
  0
)

const resolveTimeValue = (value) => {
  if (!value) {
    return 0
  }

  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? 0 : date.getTime()
}

const formatTimeLabel = (value, fallback = '刚刚') => {
  if (!value) {
    return fallback
  }

  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return fallback
  }

  const now = new Date()
  const sameYear = date.getFullYear() === now.getFullYear()
  const sameDate =
    sameYear &&
    date.getMonth() === now.getMonth() &&
    date.getDate() === now.getDate()

  if (sameDate) {
    return `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
  }

  return `${sameYear ? '' : `${date.getFullYear()}/`}${date.getMonth() + 1}/${date.getDate()}`
}

const sortByTimestamp = (items = []) => [...items].sort((left, right) => right.sortTimestamp - left.sortTimestamp)

const dedupeNotifications = (items = []) => Array.from(
  new Map(items.map((item) => [item.id, item])).values()
)

const isSystemNotificationType = (value) => SYSTEM_NOTIFICATION_TYPES.has(String(value || '').trim().toUpperCase())

const isNotificationUnread = (item) => !(
  item?.isRead === true ||
  Number(item?.isRead ?? 0) === 1
)

const resolveNotificationCategoryLabel = (type) => {
  const key = String(type || '').trim().toUpperCase()
  switch (key) {
    case 'ARTICLE_LIKE':
    case 'COMMENT_LIKE':
      return '点赞提醒'
    case 'COMMENT_REPLY':
    case 'ARTICLE_COMMENT':
      return '评论提醒'
    case 'FOLLOW':
      return '关注提醒'
    case 'ARTICLE_COLLECT':
      return '收藏提醒'
    default:
      return '互动提醒'
  }
}

const createNotificationActor = (item = {}) => {
  const actor = item?.actor && typeof item.actor === 'object' ? item.actor : {}
  const nickname = String(actor.nickname || item.title || '系统').trim()

  return {
    id: actor.id || null,
    nickname,
    avatar: actor.avatar || '',
    fallback: nickname ? nickname.slice(0, 1).toUpperCase() : '系'
  }
}

const normalizeSystemNotificationItem = (item = {}) => {
  const actor = createNotificationActor(item)

  return {
    ...item,
    actor,
    unread: isNotificationUnread(item),
    timeLabel: formatTimeLabel(item.createTime, '刚刚'),
    relatedUrl: item.relatedUrl || '',
    content: item.content || '系统已发送新的提示，请查看详情。',
    sortTimestamp: resolveTimeValue(item.createTime)
  }
}

const normalizeInteractionNotificationItem = (item = {}) => {
  const actor = createNotificationActor(item)

  return {
    ...item,
    actor,
    unread: isNotificationUnread(item),
    categoryLabel: resolveNotificationCategoryLabel(item.type),
    timeLabel: formatTimeLabel(item.createTime, '刚刚'),
    relatedUrl: item.relatedUrl || '',
    content: item.content || '社区有新的互动提醒，请查看详情。',
    sortTimestamp: resolveTimeValue(item.createTime)
  }
}

const triggerMessageCenterPulse = () => {
  if (typeof window === 'undefined') {
    return
  }

  showMessageCenterPulse.value = false
  if (messageCenterPulseTimer !== null) {
    window.clearTimeout(messageCenterPulseTimer)
  }

  window.requestAnimationFrame(() => {
    showMessageCenterPulse.value = true
    messageCenterPulseTimer = window.setTimeout(() => {
      showMessageCenterPulse.value = false
      messageCenterPulseTimer = null
    }, 1150)
  })
}

const normalizeReminderItem = (item = {}, kind = 'private') => {
  const threadId = kind === 'group'
    ? item.groupId || item.id || null
    : item.userId || item.peerId || item.id || null
  const title = kind === 'group'
    ? (item.name || item.displayTitle || '学习小组')
    : (item.nickname || item.displayTitle || (threadId ? `学习伙伴 ${threadId}` : '学习伙伴'))
  const subtitle = item.lastMessage || item.displaySubtitle || (kind === 'group' ? '有新的群聊消息' : '有新的私信消息')
  const unreadCount = normalizeUnreadCount(item.unreadCount)

  return {
    kind,
    threadId,
    threadKey: `${kind}-${threadId}`,
    title,
    subtitle,
    unreadCount,
    unreadLabel: unreadCount > 99 ? '99+' : String(unreadCount),
    avatar: kind === 'private' ? (item.avatar || item.senderAvatar || '') : '',
    fallback: kind === 'group'
      ? (title ? title.slice(0, 1).toUpperCase() : '组')
      : getAvatarFallback({ nickname: title }),
    icon: kind === 'group' ? 'groups' : 'chat_bubble',
    timeLabel: item.lastMessageTimeLabel || formatTimeLabel(item.lastMessageTime, item.lastMessage ? '刚刚' : '现在'),
    sortTimestamp: resolveTimeValue(item.lastMessageTime)
  }
}

const extractNotificationList = (payload) => (
  Array.isArray(payload?.list) ? payload.list : []
)

const resetMessageCenterUnreadCount = () => {
  messageUnreadCount.value = 0
  notificationUnreadCount.value = 0
  systemNotificationUnreadCount.value = 0
  interactionNotificationUnreadCount.value = 0
}

const resetMessageCenterPreview = () => {
  notificationItems.value = []
  notificationError.value = ''
  interactionNotificationItems.value = []
  interactionNotificationError.value = ''
  messageReminderItems.value = []
  messageReminderError.value = ''
}

const closeAccountMenu = () => {
  isAccountMenuOpen.value = false
}

const closeMessageCenterDialog = () => {
  isMessageCenterDialogOpen.value = false
}

const toggleAccountMenu = () => {
  closeMessageCenterDialog()
  isAccountMenuOpen.value = !isAccountMenuOpen.value
}

const resolveDefaultMessageCenterTab = () => {
  if (messageUnreadCount.value > 0) {
    return 'message'
  }

  if (interactionNotificationUnreadCount.value > 0) {
    return 'interaction'
  }

  return 'system'
}

const loadMessageUnreadCount = async () => {
  if (!props.isAuthenticated) {
    messageUnreadCount.value = 0
    return
  }

  try {
    const payload = await getMessageOverview({ skipGlobalErrorToast: true })
    const groups = Array.isArray(payload?.groups) ? payload.groups : []
    const conversations = Array.isArray(payload?.conversations) ? payload.conversations : []
    messageUnreadCount.value = sumUnreadCounts(groups) + sumUnreadCounts(conversations)
  } catch {
    messageUnreadCount.value = 0
  }
}

const loadNotificationUnreadCount = async () => {
  if (!props.isAuthenticated) {
    notificationUnreadCount.value = 0
    systemNotificationUnreadCount.value = 0
    interactionNotificationUnreadCount.value = 0
    return
  }

  try {
    const [summaryPayload, systemPayload] = await Promise.all([
      getNotificationUnreadCount({ skipGlobalErrorToast: true }),
      getNotificationList(
        { page: 1, size: 1, rich: true, type: 'system', status: 'unread' },
        { skipGlobalErrorToast: true }
      )
    ])
    const totalUnread = normalizeUnreadCount(summaryPayload?.count ?? summaryPayload?.all)
    const systemUnread = normalizeUnreadCount(systemPayload?.total)
    notificationUnreadCount.value = totalUnread
    systemNotificationUnreadCount.value = Math.min(totalUnread, systemUnread)
    interactionNotificationUnreadCount.value = Math.max(0, totalUnread - systemNotificationUnreadCount.value)
  } catch {
    notificationUnreadCount.value = 0
    systemNotificationUnreadCount.value = 0
    interactionNotificationUnreadCount.value = 0
  }
}

const loadMessageCenterUnreadCount = async () => {
  if (!props.isAuthenticated) {
    resetMessageCenterUnreadCount()
    return
  }

  await Promise.all([loadMessageUnreadCount(), loadNotificationUnreadCount()])
}

const loadNotificationPreview = async () => {
  if (!props.isAuthenticated) {
    notificationItems.value = []
    notificationError.value = ''
    return
  }

  notificationLoading.value = true
  notificationError.value = ''
  try {
    const payload = await getNotificationList(
      { page: 1, size: 12, rich: true, type: 'system', status: 'all' },
      { skipGlobalErrorToast: true }
    )
    const list = extractNotificationList(payload)
    notificationItems.value = sortByTimestamp(
      list.map((item) => normalizeSystemNotificationItem(item))
    )
  } catch {
    notificationItems.value = []
    notificationError.value = '系统通知暂时加载失败'
  } finally {
    notificationLoading.value = false
  }
}

const loadInteractionNotificationPreview = async () => {
  if (!props.isAuthenticated) {
    interactionNotificationItems.value = []
    interactionNotificationError.value = ''
    return
  }

  interactionNotificationLoading.value = true
  interactionNotificationError.value = ''
  try {
    const [likePayload, commentPayload, followPayload, collectPayload] = await Promise.all([
      getNotificationList(
        { page: 1, size: 8, rich: true, type: 'like', status: 'all' },
        { skipGlobalErrorToast: true }
      ),
      getNotificationList(
        { page: 1, size: 12, rich: true, type: 'comment', status: 'all' },
        { skipGlobalErrorToast: true }
      ),
      getNotificationList(
        { page: 1, size: 8, rich: true, type: 'follow', status: 'all' },
        { skipGlobalErrorToast: true }
      ),
      getNotificationList(
        { page: 1, size: 8, rich: true, type: 'collect', status: 'all' },
        { skipGlobalErrorToast: true }
      )
    ])

    const merged = [
      ...extractNotificationList(likePayload),
      ...extractNotificationList(commentPayload).filter((item) => !isSystemNotificationType(item.type)),
      ...extractNotificationList(followPayload),
      ...extractNotificationList(collectPayload)
    ]

    interactionNotificationItems.value = sortByTimestamp(
      dedupeNotifications(merged).map((item) => normalizeInteractionNotificationItem(item))
    )
  } catch {
    interactionNotificationItems.value = []
    interactionNotificationError.value = '互动提醒暂时加载失败'
  } finally {
    interactionNotificationLoading.value = false
  }
}

const loadMessageReminderPreview = async () => {
  if (!props.isAuthenticated) {
    messageReminderItems.value = []
    messageReminderError.value = ''
    return
  }

  messageReminderLoading.value = true
  messageReminderError.value = ''
  try {
    const payload = await getMessageOverview({ skipGlobalErrorToast: true })
    const groups = Array.isArray(payload?.groups) ? payload.groups : []
    const conversations = Array.isArray(payload?.conversations) ? payload.conversations : []
    messageReminderItems.value = sortByTimestamp([
      ...groups.map((item) => normalizeReminderItem(item, 'group')),
      ...conversations.map((item) => normalizeReminderItem(item, 'private'))
    ]).filter((item) => item.threadId && item.unreadCount > 0)
  } catch {
    messageReminderItems.value = []
    messageReminderError.value = '消息提醒暂时加载失败'
  } finally {
    messageReminderLoading.value = false
  }
}

const refreshMessageCenterData = async ({ includePreview = false } = {}) => {
  if (!props.isAuthenticated) {
    resetMessageCenterUnreadCount()
    resetMessageCenterPreview()
    return
  }

  await loadMessageCenterUnreadCount()
  if (!includePreview && !isMessageCenterDialogOpen.value) {
    return
  }

  await Promise.all([
    loadNotificationPreview(),
    loadInteractionNotificationPreview(),
    loadMessageReminderPreview()
  ])
}

const handleRealtimeNotification = async () => {
  if (!isMessageCenterDialogOpen.value) {
    triggerMessageCenterPulse()
  }
  await refreshMessageCenterData({ includePreview: isMessageCenterDialogOpen.value })
}

const handleRealtimeInbox = async () => {
  if (!isMessageCenterDialogOpen.value) {
    triggerMessageCenterPulse()
  }
  await refreshMessageCenterData({ includePreview: isMessageCenterDialogOpen.value })
}

const startMessageCenterRealtime = () => {
  if (!props.isAuthenticated || isRealtimeConnected.value) {
    return
  }

  connect()
  subscribe(notificationRealtimeDestination, handleRealtimeNotification)
  subscribe(inboxRealtimeDestination, handleRealtimeInbox)
  isRealtimeConnected.value = true
}

const stopMessageCenterRealtime = () => {
  if (!isRealtimeConnected.value) {
    return
  }

  unsubscribe(notificationRealtimeDestination)
  unsubscribe(inboxRealtimeDestination)
  disconnect()
  isRealtimeConnected.value = false
}

const startMessageCenterAutoRefresh = () => {
  if (!props.isAuthenticated || typeof window === 'undefined' || messageCenterRefreshTimer !== null) {
    return
  }

  messageCenterRefreshTimer = window.setInterval(async () => {
    await refreshMessageCenterData({ includePreview: isMessageCenterDialogOpen.value })
  }, MESSAGE_CENTER_REFRESH_INTERVAL)
}

const stopMessageCenterAutoRefresh = () => {
  if (typeof window === 'undefined' || messageCenterRefreshTimer === null) {
    return
  }

  window.clearInterval(messageCenterRefreshTimer)
  messageCenterRefreshTimer = null
}

const handleVisibilityRefresh = () => {
  if (typeof document === 'undefined' || document.visibilityState !== 'visible' || !props.isAuthenticated) {
    return
  }

  refreshMessageCenterData({ includePreview: isMessageCenterDialogOpen.value })
}

const handleMessageCenterClick = async () => {
  if (!checkAuth('请先登录')) {
    return
  }

  closeAccountMenu()
  isMessageCenterDialogOpen.value = !isMessageCenterDialogOpen.value
  if (!isMessageCenterDialogOpen.value) {
    return
  }

  activeMessageCenterTab.value = resolveDefaultMessageCenterTab()
  await Promise.all([loadNotificationPreview(), loadInteractionNotificationPreview(), loadMessageReminderPreview()])
}

const applyNotificationReadChange = (item) => {
  if (!item?.unread) {
    return
  }

  item.isRead = 1
  item.unread = false
  notificationUnreadCount.value = Math.max(0, notificationUnreadCount.value - 1)
  if (isSystemNotificationType(item.type)) {
    systemNotificationUnreadCount.value = Math.max(0, systemNotificationUnreadCount.value - 1)
  } else {
    interactionNotificationUnreadCount.value = Math.max(0, interactionNotificationUnreadCount.value - 1)
  }
}

const removeNotificationItem = (items, notificationId) => items.filter(
  (item) => String(item?.id || '') !== String(notificationId || '')
)

const applyNotificationDeleteChange = (item, category) => {
  if (!item?.id) {
    return
  }

  const wasUnread = Boolean(item.unread)
  if (category === 'system') {
    notificationItems.value = removeNotificationItem(notificationItems.value, item.id)
  } else {
    interactionNotificationItems.value = removeNotificationItem(interactionNotificationItems.value, item.id)
  }

  if (!wasUnread) {
    return
  }

  notificationUnreadCount.value = Math.max(0, notificationUnreadCount.value - 1)
  if (category === 'system' || isSystemNotificationType(item.type)) {
    systemNotificationUnreadCount.value = Math.max(0, systemNotificationUnreadCount.value - 1)
    return
  }

  interactionNotificationUnreadCount.value = Math.max(0, interactionNotificationUnreadCount.value - 1)
}

const handleDeleteNotification = async (item, category) => {
  if (!item?.id || notificationActionLoadingId.value === item.id) {
    return
  }

  notificationActionLoadingId.value = item.id
  try {
    await deleteNotification(item.id)
    applyNotificationDeleteChange(item, category)
  } finally {
    notificationActionLoadingId.value = null
  }
}

const handleNotificationClick = async (item) => {
  if (!item?.id || notificationActionLoadingId.value === item.id) {
    return
  }

  notificationActionLoadingId.value = item.id
  try {
    if (item.unread) {
      await markNotificationRead(item.id)
      applyNotificationReadChange(item)
    }

    if (item.relatedUrl) {
      closeMessageCenterDialog()
      router.push(item.relatedUrl)
    }
  } finally {
    notificationActionLoadingId.value = null
  }
}

const handleInteractionNotificationClick = async (item) => {
  if (!item?.id || notificationActionLoadingId.value === item.id) {
    return
  }

  notificationActionLoadingId.value = item.id
  try {
    if (item.unread) {
      await markNotificationRead(item.id)
      applyNotificationReadChange(item)
    }

    if (item.relatedUrl) {
      closeMessageCenterDialog()
      router.push(item.relatedUrl)
    }
  } finally {
    notificationActionLoadingId.value = null
  }
}

const handleReadAllNotifications = async () => {
  if (readAllLoading.value || !notificationUnreadCount.value) {
    return
  }

  readAllLoading.value = true
  try {
    await markAllNotificationsRead()
    notificationItems.value = notificationItems.value.map((item) => ({
      ...item,
      isRead: 1,
      unread: false
    }))
    interactionNotificationItems.value = interactionNotificationItems.value.map((item) => ({
      ...item,
      isRead: 1,
      unread: false
    }))
    notificationUnreadCount.value = 0
    systemNotificationUnreadCount.value = 0
    interactionNotificationUnreadCount.value = 0
  } finally {
    readAllLoading.value = false
  }
}

const openReminderThread = (item) => {
  if (!item?.threadId) {
    return
  }

  closeMessageCenterDialog()
  router.push({
    path: '/messages',
    query: item.kind === 'group'
      ? { tab: 'group', kind: 'group', id: item.threadId }
      : { tab: 'private', kind: 'private', id: item.threadId }
  })
}

const handleLogout = () => {
  closeAccountMenu()
  closeMessageCenterDialog()
  logout()
}

const handleDocumentClick = (event) => {
  if (messageCenterDialogRef.value?.contains(event.target) || accountMenuRef.value?.contains(event.target)) {
    return
  }

  closeAccountMenu()
  closeMessageCenterDialog()
}

const handleMessageOverviewRefresh = () => {
  refreshMessageCenterData({ includePreview: isMessageCenterDialogOpen.value })
}

const loadPublicBrand = async () => {
  try {
    const payload = await getPublicSystemSettings()
    brandSettings.value = {
      siteName: String(payload?.siteName || brandSettings.value.siteName || '智学 AI 社区').trim() || '智学 AI 社区',
      siteSlogan: String(payload?.siteSlogan || brandSettings.value.siteSlogan || 'SmartLearning').trim() || 'SmartLearning'
    }
  } catch {
    // 保持默认品牌文案作为回退。
  }
}

watch(
  () => route.fullPath,
  async () => {
    closeAccountMenu()
    closeMessageCenterDialog()
    if (props.isAuthenticated) {
      await refreshMessageCenterData()
    }
  }
)

watch(
  () => props.isAuthenticated,
  async (isAuthenticated) => {
    if (!isAuthenticated) {
      stopMessageCenterRealtime()
      stopMessageCenterAutoRefresh()
      resetMessageCenterUnreadCount()
      resetMessageCenterPreview()
      closeAccountMenu()
      closeMessageCenterDialog()
      return
    }

    startMessageCenterRealtime()
    startMessageCenterAutoRefresh()
    await refreshMessageCenterData()
  },
  { immediate: true }
)

onMounted(() => {
  document.addEventListener('click', handleDocumentClick)
  document.addEventListener('visibilitychange', handleVisibilityRefresh)
  window.addEventListener('message-overview-refresh', handleMessageOverviewRefresh)
  startMessageCenterRealtime()
  startMessageCenterAutoRefresh()
  loadPublicBrand()
})

onBeforeUnmount(() => {
  stopMessageCenterRealtime()
  stopMessageCenterAutoRefresh()
  if (typeof window !== 'undefined' && messageCenterPulseTimer !== null) {
    window.clearTimeout(messageCenterPulseTimer)
    messageCenterPulseTimer = null
  }
  document.removeEventListener('click', handleDocumentClick)
  document.removeEventListener('visibilitychange', handleVisibilityRefresh)
  window.removeEventListener('message-overview-refresh', handleMessageOverviewRefresh)
})
</script>

<template>
  <header class="fixed inset-x-0 top-0 z-50 border-b border-slate-200/80 bg-white/95 shadow-sm shadow-blue-500/5">
    <div class="mx-auto flex h-[var(--sl-nav-height)] max-w-[1360px] items-center justify-between gap-3 px-4 md:px-5">
      <div class="flex items-center gap-5">
        <RouterLink to="/" class="flex items-center gap-2.5">
          <span class="inline-flex h-10 w-10 items-center justify-center rounded-2xl bg-[linear-gradient(135deg,#1557ff,#12d8ff)] text-white shadow-lg shadow-blue-500/20">
            <AppIcon name="school" class="text-[20px]" />
          </span>
          <div class="hidden sm:block">
            <p class="text-lg font-black tracking-tight sm:text-[1.15rem]">
              <span class="sl-gradient-text">{{ brandSiteName }}</span>
            </p>
            <p class="text-[11px] font-semibold uppercase tracking-[0.28em] text-slate-400">
              {{ brandMetaText }}
            </p>
          </div>
        </RouterLink>

        <nav class="hidden items-center gap-2 md:flex">
          <RouterLink
            v-for="item in navItems"
            :key="item.label"
            :to="item.to"
            class="rounded-full px-3.5 py-1.5 text-[13px] font-semibold"
            :class="isRouteActive(route, item)
              ? 'bg-blue-50 text-blue-600'
              : 'text-slate-500 hover:bg-slate-100 hover:text-slate-900'"
          >
            {{ item.label }}
          </RouterLink>
        </nav>
      </div>

      <div class="flex items-center gap-2 sm:gap-3">
        <label class="hidden items-center gap-2 rounded-full border border-white/70 bg-white/80 px-3.5 py-1.5 text-[13px] text-slate-400 shadow-sm lg:flex">
          <AppIcon name="search" class="text-[18px]" />
          <input
            type="text"
            placeholder="搜索 AI 灵感..."
            class="w-44 bg-transparent text-slate-700 outline-none placeholder:text-slate-400"
          >
        </label>

        <div ref="messageCenterDialogRef" class="relative">
          <button
            type="button"
            class="inline-flex items-center gap-2 rounded-full border px-3 py-2 text-[13px] font-semibold shadow-sm hover:-translate-y-0.5 [&.is-pulsing]:animate-[messageCenterPulse_1.15s_ease]"
            :class="isMessageCenterActive
              ? ['border-blue-100 bg-blue-50 text-blue-600', showMessageCenterPulse ? 'is-pulsing' : '']
              : ['border-white/70 bg-white/75 text-slate-600 hover:text-slate-900', showMessageCenterPulse ? 'is-pulsing' : '']"
            title="消息中心"
            @click="handleMessageCenterClick"
          >
            <span class="relative inline-flex h-5 w-5 items-center justify-center">
              <AppIcon name="chat_bubble" class="text-[18px]" />
              <span
                v-if="messageCenterUnreadCount"
                class="absolute -right-2 -top-2 inline-flex h-5 min-w-5 items-center justify-center rounded-full bg-rose-500 px-1.5 text-[10px] font-black leading-none text-white shadow-sm shadow-rose-500/30"
              >
                {{ messageCenterUnreadLabel }}
              </span>
            </span>
            <span class="hidden sm:inline">消息中心</span>
          </button>
          <span v-if="false" class="[&.is-pulsing]:animate-[messageCenterPulse_1.15s_ease]"></span>

          <div
            v-if="isMessageCenterDialogOpen"
            class="absolute right-0 top-[calc(100%+0.7rem)] z-40 w-[min(92vw,28rem)] overflow-hidden rounded-[28px] border border-slate-200 bg-white shadow-2xl shadow-slate-900/10"
          >
            <div class="border-b border-slate-100 px-5 py-4">
              <div class="flex items-center justify-between gap-3">
                <div>
                  <p class="text-[11px] font-black tracking-[0.18em] text-slate-400">消息中心</p>
                  <h3 class="mt-1 text-lg font-black text-slate-900">消息中心</h3>
                </div>
                <button
                  type="button"
                  class="inline-flex items-center gap-1.5 rounded-full border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-slate-500 transition hover:-translate-y-0.5 disabled:opacity-50"
                  :disabled="readAllLoading || !notificationUnreadCount"
                  @click="handleReadAllNotifications"
                >
                  <AppIcon name="done_all" class="text-[15px]" />
                  <span>{{ readAllLoading ? '处理中...' : '全部已读' }}</span>
                </button>
              </div>
            </div>

            <div class="border-b border-slate-100 px-3 py-3">
              <div class="grid grid-cols-3 gap-2">
                <button
                  v-for="tab in messageCenterTabs"
                  :key="tab.key"
                  type="button"
                  class="inline-flex items-center justify-center gap-1.5 rounded-full px-3 py-2 text-[12px] font-black transition"
                  :class="activeMessageCenterTab === tab.key
                    ? 'bg-slate-900 text-white shadow-sm shadow-slate-900/15'
                    : 'bg-slate-100 text-slate-500 hover:bg-slate-200/80 hover:text-slate-900'"
                  @click="activeMessageCenterTab = tab.key"
                >
                  <span>{{ tab.label }}</span>
                  <span
                    v-if="tab.count"
                    class="inline-flex min-w-5 items-center justify-center rounded-full px-1.5 py-0.5 text-[10px] leading-none"
                    :class="activeMessageCenterTab === tab.key ? 'bg-white/18 text-white' : 'bg-white text-slate-500'"
                  >
                    {{ tab.count > 99 ? '99+' : tab.count }}
                  </span>
                </button>
              </div>
            </div>

            <div class="max-h-[min(68vh,36rem)] overflow-y-auto px-5 py-4">
              <template v-if="activeMessageCenterTab === 'message'">
                <div class="mb-3 flex items-center gap-2">
                  <span class="inline-flex h-8 w-8 items-center justify-center rounded-2xl bg-emerald-50 text-emerald-600">
                    <AppIcon name="forum" class="text-[17px]" />
                  </span>
                  <div>
                    <p class="text-sm font-black text-slate-900">消息提醒</p>
                    <p class="text-[11px] text-slate-400">群聊和私聊的未读会话提示</p>
                  </div>
                </div>

                <div v-if="messageReminderLoading" class="space-y-2">
                  <div
                    v-for="index in 3"
                    :key="`message-reminder-skeleton-${index}`"
                    class="h-16 animate-pulse rounded-[18px] bg-slate-100"
                  ></div>
                </div>
                <div
                  v-else-if="messageReminderError"
                  class="rounded-[20px] border border-rose-100 bg-rose-50 px-4 py-3 text-sm text-rose-500"
                >
                  {{ messageReminderError }}
                </div>
                <div
                  v-else-if="!messageReminderItems.length"
                  class="rounded-[20px] border border-dashed border-slate-200 bg-slate-50/80 px-4 py-5 text-center text-sm text-slate-500"
                >
                  暂时没有新的消息提醒
                </div>
                <div v-else class="space-y-2">
                  <button
                    v-for="item in messageReminderItems"
                    :key="item.threadKey"
                    type="button"
                    class="flex w-full items-start gap-3 rounded-[20px] border border-slate-100 bg-white px-3.5 py-3 text-left transition hover:-translate-y-0.5 hover:border-slate-200"
                    @click="openReminderThread(item)"
                  >
                    <div class="flex h-10 w-10 shrink-0 items-center justify-center overflow-hidden rounded-2xl bg-slate-900 text-sm font-black text-white">
                      <img
                        v-if="item.avatar"
                        :src="item.avatar"
                        :alt="item.title"
                        class="h-full w-full object-cover"
                      >
                      <AppIcon v-else-if="item.kind === 'group'" :name="item.icon" class="text-[18px]" />
                      <span v-else>{{ item.fallback }}</span>
                    </div>
                    <div class="min-w-0 flex-1">
                      <div class="flex items-start justify-between gap-3">
                        <p class="line-clamp-1 text-sm font-black text-slate-900">{{ item.title }}</p>
                        <span class="shrink-0 text-[11px] font-semibold text-slate-400">{{ item.timeLabel }}</span>
                      </div>
                      <p class="mt-1 line-clamp-2 text-[13px] leading-5 text-slate-500">{{ item.subtitle }}</p>
                    </div>
                    <span
                      class="inline-flex min-w-6 shrink-0 items-center justify-center rounded-full bg-rose-500 px-2 py-1 text-[10px] font-black leading-none text-white"
                    >
                      {{ item.unreadLabel }}
                    </span>
                  </button>
                </div>
              </template>

              <template v-else-if="activeMessageCenterTab === 'interaction'">
                <div class="mb-3 flex items-center gap-2">
                  <span class="inline-flex h-8 w-8 items-center justify-center rounded-2xl bg-violet-50 text-violet-600">
                    <AppIcon name="favorite" class="text-[17px]" />
                  </span>
                  <div>
                    <p class="text-sm font-black text-slate-900">互动提醒</p>
                    <p class="text-[11px] text-slate-400">点赞提醒、评论提醒、关注提醒、收藏提醒</p>
                  </div>
                </div>

                <div v-if="interactionNotificationLoading" class="space-y-2">
                  <div
                    v-for="index in 3"
                    :key="`interaction-notification-skeleton-${index}`"
                    class="h-16 animate-pulse rounded-[18px] bg-slate-100"
                  ></div>
                </div>
                <div
                  v-else-if="interactionNotificationError"
                  class="rounded-[20px] border border-rose-100 bg-rose-50 px-4 py-3 text-sm text-rose-500"
                >
                  {{ interactionNotificationError }}
                </div>
                <div
                  v-else-if="!interactionNotificationItems.length"
                  class="rounded-[20px] border border-dashed border-slate-200 bg-slate-50/80 px-4 py-5 text-center text-sm text-slate-500"
                >
                  暂时没有新的互动提醒
                </div>
                <div v-else class="space-y-2">
                  <div
                    v-for="item in interactionNotificationItems"
                    :key="item.id"
                    class="flex items-start gap-3 rounded-[20px] border border-slate-100 bg-white px-3.5 py-3 transition hover:-translate-y-0.5 hover:border-slate-200"
                  >
                    <button
                      type="button"
                      class="flex min-w-0 flex-1 items-start gap-3 text-left"
                      :disabled="notificationActionLoadingId === item.id"
                      @click="handleInteractionNotificationClick(item)"
                    >
                      <div class="flex h-10 w-10 shrink-0 items-center justify-center overflow-hidden rounded-2xl bg-slate-100 text-sm font-black text-slate-600">
                        <img
                          v-if="item.actor.avatar"
                          :src="item.actor.avatar"
                          :alt="item.actor.nickname"
                          class="h-full w-full object-cover"
                        >
                        <span v-else>{{ item.actor.fallback }}</span>
                      </div>
                      <div class="min-w-0 flex-1">
                        <div class="flex items-start justify-between gap-3">
                          <div class="min-w-0">
                            <p class="line-clamp-1 text-sm font-black text-slate-900">{{ item.title }}</p>
                            <span class="mt-1 inline-flex rounded-full bg-slate-100 px-2 py-0.5 text-[11px] font-bold text-slate-500">
                              {{ item.categoryLabel }}
                            </span>
                          </div>
                          <span class="shrink-0 text-[11px] font-semibold text-slate-400">{{ item.timeLabel }}</span>
                        </div>
                        <p class="mt-1 line-clamp-2 text-[13px] leading-5 text-slate-500">{{ item.content }}</p>
                      </div>
                    </button>
                    <button
                      type="button"
                      class="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full border border-slate-200 bg-white text-slate-400 transition hover:border-rose-200 hover:bg-rose-50 hover:text-rose-500"
                      title="删除通知"
                      :disabled="notificationActionLoadingId === item.id"
                      @click.stop="handleDeleteNotification(item, 'interaction')"
                    >
                      <AppIcon name="delete" class="text-[15px]" />
                    </button>
                    <span
                      v-if="item.unread"
                      class="mt-1 inline-flex h-2.5 w-2.5 shrink-0 rounded-full bg-rose-500"
                    ></span>
                  </div>
                </div>
              </template>

              <template v-else>
                <div class="mb-3 flex items-center gap-2">
                  <span class="inline-flex h-8 w-8 items-center justify-center rounded-2xl bg-blue-50 text-blue-600">
                    <AppIcon name="campaign" class="text-[17px]" />
                  </span>
                  <div>
                    <p class="text-sm font-black text-slate-900">系统通知</p>
                    <p class="text-[11px] text-slate-400">封号、审核结果、系统变更提醒</p>
                  </div>
                </div>

                <div v-if="notificationLoading" class="space-y-2">
                  <div
                    v-for="index in 3"
                    :key="`notification-skeleton-${index}`"
                    class="h-16 animate-pulse rounded-[18px] bg-slate-100"
                  ></div>
                </div>
                <div
                  v-else-if="notificationError"
                  class="rounded-[20px] border border-rose-100 bg-rose-50 px-4 py-3 text-sm text-rose-500"
                >
                  {{ notificationError }}
                </div>
                <div
                  v-else-if="!notificationItems.length"
                  class="rounded-[20px] border border-dashed border-slate-200 bg-slate-50/80 px-4 py-5 text-center text-sm text-slate-500"
                >
                  暂时没有系统通知
                </div>
                <div v-else class="space-y-2">
                  <div
                    v-for="item in notificationItems"
                    :key="item.id"
                    class="flex items-start gap-3 rounded-[20px] border border-slate-100 bg-white px-3.5 py-3 transition hover:-translate-y-0.5 hover:border-slate-200"
                  >
                    <button
                      type="button"
                      class="flex min-w-0 flex-1 items-start gap-3 text-left"
                      :disabled="notificationActionLoadingId === item.id"
                      @click="handleNotificationClick(item)"
                    >
                      <div class="flex h-10 w-10 shrink-0 items-center justify-center overflow-hidden rounded-2xl bg-slate-100 text-sm font-black text-slate-600">
                        <img
                          v-if="item.actor.avatar"
                          :src="item.actor.avatar"
                          :alt="item.actor.nickname"
                          class="h-full w-full object-cover"
                        >
                        <span v-else>{{ item.actor.fallback }}</span>
                      </div>
                      <div class="min-w-0 flex-1">
                        <div class="flex items-start justify-between gap-3">
                          <p class="line-clamp-1 text-sm font-black text-slate-900">{{ item.title }}</p>
                          <span class="shrink-0 text-[11px] font-semibold text-slate-400">{{ item.timeLabel }}</span>
                        </div>
                        <p class="mt-1 line-clamp-2 text-[13px] leading-5 text-slate-500">{{ item.content }}</p>
                      </div>
                    </button>
                    <button
                      type="button"
                      class="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full border border-slate-200 bg-white text-slate-400 transition hover:border-rose-200 hover:bg-rose-50 hover:text-rose-500"
                      title="删除通知"
                      :disabled="notificationActionLoadingId === item.id"
                      @click.stop="handleDeleteNotification(item, 'system')"
                    >
                      <AppIcon name="delete" class="text-[15px]" />
                    </button>
                    <span
                      v-if="item.unread"
                      class="mt-1 inline-flex h-2.5 w-2.5 shrink-0 rounded-full bg-rose-500"
                    ></span>
                  </div>
                </div>
              </template>
            </div>
          </div>
        </div>

        <div
          v-if="isAuthenticated"
          ref="accountMenuRef"
          class="relative"
        >
          <button
            type="button"
            class="inline-flex items-center gap-2 rounded-full border border-white/70 bg-white/75 px-2 py-1.5 text-left shadow-sm hover:-translate-y-0.5"
            @click="toggleAccountMenu"
          >
            <div v-if="user.avatar" class="h-9 w-9 overflow-hidden rounded-full border border-blue-100">
              <img :src="user.avatar" :alt="user.nickname" class="h-full w-full object-cover">
            </div>
            <div v-else class="sl-avatar h-9 w-9 text-xs">
              {{ avatarFallback }}
            </div>
            <div class="hidden pr-1 leading-tight sm:block">
              <p class="text-sm font-bold text-slate-900">{{ user.nickname }}</p>
              <p class="text-[11px] text-slate-400">{{ user.badge }}</p>
            </div>
            <AppIcon
              name="expand_more"
              class="text-[18px] text-slate-400 transition"
              :class="{ 'rotate-180': isAccountMenuOpen }"
            />
          </button>

          <div
            v-if="isAccountMenuOpen"
            class="absolute right-0 top-[calc(100%+0.55rem)] z-30 w-44 rounded-[22px] border border-slate-200 bg-white p-2 shadow-xl shadow-slate-900/10"
          >
            <RouterLink
              to="/me"
              class="flex items-center gap-2 rounded-2xl px-3 py-2 text-[13px] font-semibold text-slate-600 hover:bg-slate-50 hover:text-slate-900"
              @click="closeAccountMenu"
            >
              <AppIcon name="person" class="text-[17px]" />
              <span>我的主页</span>
            </RouterLink>
            <RouterLink
              to="/settings/profile"
              class="mt-1 flex items-center gap-2 rounded-2xl px-3 py-2 text-[13px] font-semibold text-slate-600 hover:bg-slate-50 hover:text-slate-900"
              @click="closeAccountMenu"
            >
              <AppIcon name="settings" class="text-[17px]" />
              <span>个人设置</span>
            </RouterLink>
            <button
              type="button"
              class="mt-1 flex w-full items-center gap-2 rounded-2xl px-3 py-2 text-[13px] font-semibold text-rose-500 hover:bg-rose-50"
              @click="handleLogout"
            >
              <AppIcon name="logout" class="text-[17px]" />
              <span>退出</span>
            </button>
          </div>
        </div>

        <RouterLink
          v-else
          to="/login"
          class="inline-flex items-center gap-2 rounded-full border border-white/70 bg-slate-900 px-3.5 py-2 text-[13px] font-semibold text-white shadow-lg shadow-slate-900/10 hover:-translate-y-0.5"
        >
          <AppIcon name="login" class="text-[16px]" />
          登录 / 注册
        </RouterLink>

        <RouterLink
          :to="createEntryTarget"
          class="hidden items-center gap-2 rounded-full bg-slate-900 px-3.5 py-2 text-[13px] font-semibold text-white shadow-lg shadow-slate-900/10 transition hover:-translate-y-0.5 lg:-mr-1 lg:inline-flex"
        >
          <AppIcon name="edit_note" class="text-[17px]" />
          <span>{{ createEntryLabel }}</span>
        </RouterLink>
      </div>
    </div>
  </header>
</template>

<style scoped>
@keyframes messageCenterPulse {
  0%,
  100% {
    transform: translateY(0) scale(1);
    box-shadow: 0 4px 14px rgba(37, 99, 235, 0.08);
  }

  35% {
    transform: translateY(-1px) scale(1.03);
    box-shadow: 0 8px 24px rgba(37, 99, 235, 0.2);
  }

  70% {
    transform: translateY(0) scale(1.01);
    box-shadow: 0 6px 18px rgba(37, 99, 235, 0.14);
  }
}
</style>
