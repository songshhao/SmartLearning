<script setup>
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { getAdminActiveUserList, getAdminDashboard } from '../../../api/admin'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'

const loading = ref(true)
const createEmptyDashboard = () => ({
  userTotal: 0,
  activeUserTotal: 0,
  activeUserWindowDays: 30,
  publishedArticleTotal: 0,
  todayReviewedTotal: 0,
  pendingArticleTotal: 0,
  todaySubmittedTotal: 0,
  tagDistribution: [],
  recentArticles: [],
  system: {
    memoryUsagePercent: 0,
    memoryUsedMb: 0,
    memoryTotalMb: 0,
    cpuCoreCount: 0,
    threadCount: 0
  }
})

const dashboard = ref(createEmptyDashboard())
const activeUsers = ref([])

const normalizeDashboard = (payload = {}) => ({
  ...createEmptyDashboard(),
  ...payload,
  tagDistribution: Array.isArray(payload.tagDistribution) ? payload.tagDistribution : [],
  recentArticles: Array.isArray(payload.recentArticles) ? payload.recentArticles : [],
  system: {
    ...createEmptyDashboard().system,
    ...(payload.system || {})
  }
})

const loadDashboard = async () => {
  loading.value = true
  try {
    const [dashboardPayload, activePayload] = await Promise.all([
      getAdminDashboard(),
      getAdminActiveUserList({ page: 1, size: 4 })
    ])
    dashboard.value = normalizeDashboard(dashboardPayload)
    activeUsers.value = Array.isArray(activePayload?.records) ? activePayload.records : []
  } catch {
    dashboard.value = normalizeDashboard(dashboard.value)
    activeUsers.value = Array.isArray(activeUsers.value) ? activeUsers.value : []
  } finally {
    loading.value = false
  }
}

const statCards = computed(() => ([
  { label: '总用户数', value: dashboard.value.userTotal, hint: '实时累计', icon: 'person_add', tone: 'blue' },
  { label: '活跃用户', value: dashboard.value.activeUserTotal, hint: `近 ${dashboard.value.activeUserWindowDays || 30} 天`, icon: 'groups', tone: 'emerald' },
  { label: '已发布内容', value: dashboard.value.publishedArticleTotal, hint: `今日审核 ${dashboard.value.todayReviewedTotal}`, icon: 'article', tone: 'violet' },
  { label: '待审核内容', value: dashboard.value.pendingArticleTotal, hint: `今日提交 ${dashboard.value.todaySubmittedTotal}`, icon: 'fact_check', tone: 'amber' }
]))

const toneClass = (tone) => ({
  blue: 'bg-blue-50 text-blue-600',
  emerald: 'bg-emerald-50 text-emerald-600',
  violet: 'bg-violet-50 text-violet-600',
  amber: 'bg-amber-50 text-amber-600'
}[tone] || 'bg-slate-100 text-slate-500')

const maxTagCount = computed(() => {
  const counts = dashboard.value.tagDistribution.map((item) => Number(item.count || 0))
  return Math.max(...counts, 1)
})

onMounted(loadDashboard)
</script>

<template>
  <section class="space-y-6">
    <AppSectionHeading
      eyebrow="Admin Overview"
      title="智学AI 数据总览"
      description="对照 new-front 的后台仪表盘原型，优先把核心运营指标、近期动态和活跃用户面板接到现有后台接口。"
    >
      <template #actions>
        <RouterLink to="/analytics" class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600 hover:-translate-y-0.5">
          <AppIcon name="analytics" class="text-[18px]" />
          <span>查看数据大屏</span>
        </RouterLink>
        <RouterLink to="/content/review" class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-4 py-2 text-sm font-black text-white hover:-translate-y-0.5">
          <AppIcon name="fact_check" class="text-[18px]" />
          <span>处理待审内容</span>
        </RouterLink>
      </template>
    </AppSectionHeading>

    <div v-if="loading" class="grid gap-6 xl:grid-cols-4">
      <div v-for="index in 4" :key="index" class="h-40 animate-pulse rounded-[30px] bg-slate-100"></div>
    </div>

    <template v-else>
      <div class="grid gap-6 xl:grid-cols-4">
        <AppSurfaceCard
          v-for="card in statCards"
          :key="card.label"
          variant="strong"
          padding="lg"
          class="space-y-4"
        >
          <div class="flex items-start justify-between gap-4">
            <div>
              <p class="text-sm font-semibold text-slate-500">{{ card.label }}</p>
              <p class="mt-3 text-4xl font-black tracking-tight text-slate-900">{{ card.value }}</p>
            </div>
            <span class="inline-flex h-12 w-12 items-center justify-center rounded-2xl" :class="toneClass(card.tone)">
              <AppIcon :name="card.icon" />
            </span>
          </div>
          <p class="text-sm text-slate-500">{{ card.hint }}</p>
        </AppSurfaceCard>
      </div>

      <div class="grid gap-6 xl:grid-cols-[minmax(0,1.2fr)_380px]">
        <div class="space-y-6">
          <AppSurfaceCard variant="strong" padding="xl" class="space-y-6">
            <div class="flex items-center justify-between gap-4">
              <div>
                <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Recent Activity</p>
                <h3 class="mt-2 text-2xl font-black text-slate-900">最近内容动态</h3>
              </div>
              <span class="rounded-full bg-slate-100 px-4 py-2 text-sm font-semibold text-slate-500">
                {{ dashboard.recentArticles.length }} 条
              </span>
            </div>

            <div class="space-y-3">
              <div
                v-for="article in dashboard.recentArticles"
                :key="article.id"
                class="flex flex-col gap-3 rounded-[24px] border border-slate-100 bg-white p-5 md:flex-row md:items-center md:justify-between"
              >
                <div class="min-w-0">
                  <p class="truncate text-lg font-black text-slate-900">{{ article.title }}</p>
                  <p class="mt-2 text-sm text-slate-500">{{ article.author }} · {{ article.time }}</p>
                </div>
                <span
                  class="inline-flex items-center rounded-full px-3 py-1 text-xs font-black"
                  :class="article.status === 'approved'
                    ? 'bg-emerald-50 text-emerald-600'
                    : article.status === 'rejected'
                      ? 'bg-rose-50 text-rose-600'
                      : 'bg-amber-50 text-amber-600'"
                >
                  {{ article.status === 'approved' ? '已通过' : article.status === 'rejected' ? '已驳回' : '待审核' }}
                </span>
              </div>
            </div>
          </AppSurfaceCard>

          <AppSurfaceCard variant="strong" padding="xl" class="space-y-6">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Tag Distribution</p>
              <h3 class="mt-2 text-2xl font-black text-slate-900">标签分布</h3>
            </div>

            <div class="space-y-4">
              <div v-for="tag in dashboard.tagDistribution" :key="tag.name" class="space-y-2">
                <div class="flex items-center justify-between text-sm">
                  <span class="font-semibold text-slate-600">{{ tag.name }}</span>
                  <span class="font-black text-slate-900">{{ tag.count }}</span>
                </div>
                <div class="h-3 overflow-hidden rounded-full bg-slate-100">
                  <div class="h-full rounded-full bg-gradient-to-r from-blue-600 to-cyan-400" :style="{ width: `${(Number(tag.count || 0) / maxTagCount) * 100}%` }"></div>
                </div>
              </div>
            </div>
          </AppSurfaceCard>
        </div>

        <div class="space-y-6">
          <AppSurfaceCard variant="strong" padding="lg" class="space-y-5">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">System</p>
              <h3 class="mt-2 text-xl font-black text-slate-900">系统健康度</h3>
            </div>

            <div class="grid gap-3">
              <div class="rounded-[24px] bg-slate-50/80 p-4">
                <p class="text-xs font-semibold text-slate-400">内存占用</p>
                <p class="mt-2 text-2xl font-black text-slate-900">{{ dashboard.system.memoryUsagePercent }}%</p>
                <p class="mt-1 text-sm text-slate-500">{{ dashboard.system.memoryUsedMb }} / {{ dashboard.system.memoryTotalMb }} MB</p>
              </div>
              <div class="rounded-[24px] bg-slate-50/80 p-4">
                <p class="text-xs font-semibold text-slate-400">CPU 核心数</p>
                <p class="mt-2 text-2xl font-black text-slate-900">{{ dashboard.system.cpuCoreCount }}</p>
                <p class="mt-1 text-sm text-slate-500">线程数 {{ dashboard.system.threadCount }}</p>
              </div>
              <div class="rounded-[24px] bg-slate-50/80 p-4">
                <p class="text-xs font-semibold text-slate-400">待审队列</p>
                <p class="mt-2 text-2xl font-black text-slate-900">{{ dashboard.pendingArticleTotal }}</p>
                <p class="mt-1 text-sm text-slate-500">建议优先处理近 24 小时新增内容</p>
              </div>
            </div>
          </AppSurfaceCard>

          <AppSurfaceCard variant="strong" padding="lg" class="space-y-5">
            <div class="flex items-center justify-between gap-4">
              <div>
                <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Active Users</p>
                <h3 class="mt-2 text-xl font-black text-slate-900">高活跃用户</h3>
              </div>
              <RouterLink to="/users" class="text-sm font-black text-blue-600">查看全部</RouterLink>
            </div>

            <div class="space-y-3">
              <div v-for="user in activeUsers" :key="user.id" class="rounded-[22px] border border-slate-100 bg-white p-4">
                <div class="flex items-center justify-between gap-4">
                  <div>
                    <p class="text-sm font-black text-slate-900">{{ user.nickname }}</p>
                    <p class="mt-1 text-xs text-slate-500">{{ user.email }}</p>
                  </div>
                  <span class="rounded-full bg-blue-50 px-3 py-1 text-xs font-black text-blue-600">{{ user.score }} 分</span>
                </div>
                <div class="mt-3 flex items-center justify-between text-xs text-slate-500">
                  <span>文章 {{ user.articleCount }}</span>
                  <span>评论 {{ user.commentCount }}</span>
                  <span>{{ user.lastActiveTime }}</span>
                </div>
              </div>
            </div>
          </AppSurfaceCard>
        </div>
      </div>
    </template>
  </section>
</template>
