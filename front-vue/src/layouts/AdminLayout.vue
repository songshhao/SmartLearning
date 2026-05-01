<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { getAdminDashboard } from '../api/admin'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import { getWhoAMI } from '../api/auth'
import { useMessage } from '../composables/useMessage'
import { useToast } from '../composables/useToast'
import { adminNavItems, isAdminRouteActive } from '../views/admin/shared/navigation'
import { clearAuthSession, getAvatarFallback, normalizeUserProfile, readStoredUser, storeUserProfile } from '../views/user/shared/session'

const ADMIN_REVIEW_REALTIME_DESTINATION = '/topic/admin/content-review'

const route = useRoute()
const router = useRouter()
const { connect, subscribe, unsubscribe, disconnect } = useMessage()
const { info } = useToast()
const currentUser = ref(normalizeUserProfile({
  ...readStoredUser(),
  role: 'ADMIN',
  badge: '社区管理者',
  headline: '负责内容审核、数据看板与系统治理。'
}))
const pendingReviewCount = ref(0)
const showReviewPulse = ref(false)
let reviewCountRefreshTimer = null
let reviewPulseTimer = null

const currentNav = computed(() => adminNavItems.find((item) => isAdminRouteActive(route, item)) || adminNavItems[0])
const pageTitle = computed(() => route.meta?.pageTitle || currentNav.value?.label || '管理控制台')
const pageSubtitle = computed(() => route.meta?.pageSubtitle || '')
const avatarFallback = computed(() => getAvatarFallback(currentUser.value))
const pendingReviewBadgeLabel = computed(() => (
  pendingReviewCount.value > 99 ? '99+' : String(pendingReviewCount.value || 0)
))

const syncPendingReviewCount = async () => {
  try {
    const payload = await getAdminDashboard()
    pendingReviewCount.value = Number(payload?.pendingArticleTotal || 0)
  } catch {
    pendingReviewCount.value = Number(pendingReviewCount.value || 0)
  }
}

const emitAdminReviewQueueUpdated = (payload = {}) => {
  if (typeof window !== 'undefined') {
    window.dispatchEvent(new CustomEvent('admin-review-queue-updated', { detail: payload }))
  }
}

const startReviewPulse = () => {
  showReviewPulse.value = true
  if (reviewPulseTimer) {
    window.clearTimeout(reviewPulseTimer)
  }
  reviewPulseTimer = window.setTimeout(() => {
    showReviewPulse.value = false
  }, 6000)
}

const handleAdminReviewRealtime = (payload = {}) => {
  const nextPendingTotal = Number(payload?.pendingTotal)
  if (Number.isFinite(nextPendingTotal) && nextPendingTotal >= 0) {
    pendingReviewCount.value = nextPendingTotal
  }

  emitAdminReviewQueueUpdated(payload)

  if (payload?.code === 'CONTENT_REVIEW_PENDING_CREATED') {
    startReviewPulse()
    info(payload?.message || '有新的内容进入待审核队列。')
  }
}

const syncAdminProfile = async () => {
  try {
    const profile = await getWhoAMI()
    const normalized = normalizeUserProfile({
      ...profile,
      role: String(profile?.role || profile?.userRole || '').toUpperCase() || 'ADMIN',
      badge: profile?.badge || '社区管理者',
      headline: profile?.headline || '负责内容审核、数据看板与系统治理。'
    })

    if (normalized.role !== 'ADMIN') {
      clearAuthSession()
      router.replace('/login')
      return
    }

    currentUser.value = storeUserProfile(normalized)
  } catch {
    const stored = normalizeUserProfile({
      ...readStoredUser(),
      role: 'ADMIN',
      badge: '社区管理者',
      headline: '负责内容审核、数据看板与系统治理。'
    })
    currentUser.value = stored
  }
}

const handleStorage = () => {
  currentUser.value = normalizeUserProfile({
    ...readStoredUser(),
    role: 'ADMIN',
    badge: '社区管理者',
    headline: '负责内容审核、数据看板与系统治理。'
  })
  syncPendingReviewCount()
}

const handleLogout = () => {
  disconnect()
  clearAuthSession()
  router.push('/login')
}

watch(
  () => route.meta?.pageTitle,
  (title) => {
    document.title = title ? `智学管理系统 - ${title}` : '智学管理系统'
  },
  { immediate: true }
)

onMounted(async () => {
  await syncAdminProfile()
  if (currentUser.value.role === 'ADMIN') {
    await syncPendingReviewCount()
    connect()
    subscribe(ADMIN_REVIEW_REALTIME_DESTINATION, handleAdminReviewRealtime)
    reviewCountRefreshTimer = window.setInterval(syncPendingReviewCount, 30000)
  }
  window.addEventListener('storage', handleStorage)
  window.addEventListener('user-login', handleStorage)
})

onBeforeUnmount(() => {
  unsubscribe(ADMIN_REVIEW_REALTIME_DESTINATION)
  disconnect()
  window.removeEventListener('storage', handleStorage)
  window.removeEventListener('user-login', handleStorage)
  if (reviewCountRefreshTimer) {
    window.clearInterval(reviewCountRefreshTimer)
    reviewCountRefreshTimer = null
  }
  if (reviewPulseTimer) {
    window.clearTimeout(reviewPulseTimer)
    reviewPulseTimer = null
  }
})
</script>

<template>
  <div class="flex min-h-screen bg-slate-50 text-slate-900">
    <aside class="hidden w-64 shrink-0 border-r border-slate-100 bg-white lg:flex lg:flex-col">
      <div class="px-7 py-7">
        <p class="text-lg font-black tracking-tight text-slate-900">管理控制台</p>
        <p class="mt-1 text-xs font-semibold uppercase tracking-[0.28em] text-slate-400">System Admin</p>
      </div>

      <nav class="flex-1 space-y-1.5 px-3.5 pb-3.5">
        <RouterLink
          v-for="item in adminNavItems"
          :key="item.to"
          :to="item.to"
          class="flex items-center gap-3 rounded-2xl px-3.5 py-2.5 text-[13px] font-semibold transition"
          :class="isAdminRouteActive(route, item)
            ? 'bg-blue-50 text-blue-700 shadow-sm'
            : 'text-slate-500 hover:bg-slate-50 hover:text-slate-900'"
        >
          <AppIcon :name="item.icon" class="text-[20px]" />
          <span>{{ item.label }}</span>
          <span
            v-if="item.to === '/content/review' && pendingReviewCount > 0"
            class="ml-auto inline-flex min-w-[1.75rem] items-center justify-center rounded-full bg-rose-500 px-2 py-0.5 text-[11px] font-black text-white"
          >
            {{ pendingReviewBadgeLabel }}
          </span>
        </RouterLink>
      </nav>

      <div class="p-5">
        <div class="rounded-[22px] bg-slate-100/90 p-3.5">
          <div class="flex items-center gap-3">
            <div v-if="currentUser.avatar" class="h-11 w-11 overflow-hidden rounded-2xl bg-slate-200">
              <img :src="currentUser.avatar" :alt="currentUser.nickname" class="h-full w-full object-cover">
            </div>
            <div v-else class="flex h-11 w-11 items-center justify-center rounded-2xl bg-blue-600 text-sm font-black text-white">
              {{ avatarFallback }}
            </div>
            <div class="min-w-0">
              <p class="truncate text-sm font-black text-slate-900">{{ currentUser.nickname }}</p>
              <p class="truncate text-[11px] text-slate-500">{{ currentUser.badge || '社区管理者' }}</p>
            </div>
          </div>
          <button
            type="button"
            class="mt-3 inline-flex w-full items-center justify-center gap-2 rounded-2xl bg-slate-900 px-4 py-2.5 text-[13px] font-black text-white transition hover:-translate-y-0.5"
            @click="handleLogout"
          >
            <AppIcon name="logout" class="text-[18px]" />
            <span>退出管理端</span>
          </button>
        </div>
      </div>
    </aside>

    <div class="flex min-h-screen min-w-0 flex-1 flex-col">
      <header class="sticky top-0 z-20 border-b border-slate-200/80 bg-white/96 px-5 py-3.5 lg:px-7">
        <div class="flex flex-wrap items-center justify-between gap-4">
          <div>
            <p class="text-xs font-black uppercase tracking-[0.28em] text-slate-400">后台 / {{ currentNav?.label || '控制台' }}</p>
            <p v-if="pageSubtitle" class="mt-1 text-sm text-slate-500">{{ pageSubtitle }}</p>
          </div>

          <div class="flex flex-wrap items-center gap-3">
            <RouterLink
              to="/content/review"
              class="inline-flex items-center gap-2 rounded-full border border-amber-200 bg-amber-50 px-4 py-2 text-sm font-bold text-amber-700 shadow-sm transition hover:-translate-y-0.5"
            >
              <AppIcon name="fact_check" class="text-[18px]" />
              <span>待审核</span>
              <span
                v-if="pendingReviewCount > 0"
                class="inline-flex min-w-[1.5rem] items-center justify-center rounded-full bg-rose-500 px-1.5 py-0.5 text-[11px] font-black text-white"
              >
                {{ pendingReviewBadgeLabel }}
              </span>
            </RouterLink>

            <div
              v-if="showReviewPulse"
              class="inline-flex items-center gap-2 rounded-full border border-blue-100 bg-blue-50 px-4 py-2 text-sm font-semibold text-blue-700 shadow-sm"
            >
              <AppIcon name="notifications_active" class="text-[18px]" />
              <span>审核队列有新内容</span>
            </div>

            <div class="flex items-center gap-3 rounded-full border border-slate-200 bg-white px-4 py-2 shadow-sm">
              <div v-if="currentUser.avatar" class="h-9 w-9 overflow-hidden rounded-xl bg-slate-200">
                <img :src="currentUser.avatar" :alt="currentUser.nickname" class="h-full w-full object-cover">
              </div>
              <div v-else class="flex h-9 w-9 items-center justify-center rounded-xl bg-blue-600 text-xs font-black text-white">
                {{ avatarFallback }}
              </div>
              <div class="text-right">
                <p class="text-sm font-black text-slate-900">{{ currentUser.nickname }}</p>
                <p class="text-[11px] text-slate-500">{{ currentUser.badge || '社区管理者' }}</p>
              </div>
            </div>
          </div>
        </div>
      </header>

      <main class="min-w-0 flex-1 px-4 py-5 md:px-5 lg:px-7">
        <RouterView />
      </main>
    </div>
  </div>
</template>
