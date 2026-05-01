<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { getAdminDashboard, getAdminTrend } from '../../../api/admin'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'

const loading = ref(true)
const trendDays = ref(7)
const dashboard = ref({
  userTotal: 0,
  pendingArticleTotal: 0
})
const trend = ref({
  days: 7,
  records: []
})

const normalizeTrend = (payload = {}, fallbackDays = 7) => ({
  days: Number(payload.days || fallbackDays),
  records: Array.isArray(payload.records) ? payload.records : []
})

const loadTrend = async () => {
  loading.value = true
  try {
    const [dashboardPayload, trendPayload] = await Promise.all([
      getAdminDashboard(),
      getAdminTrend(trendDays.value)
    ])
    dashboard.value = {
      userTotal: Number(dashboardPayload?.userTotal || 0),
      pendingArticleTotal: Number(dashboardPayload?.pendingArticleTotal || 0)
    }
    trend.value = normalizeTrend(trendPayload, trendDays.value)
  } catch {
    dashboard.value = {
      userTotal: Number(dashboard.value?.userTotal || 0),
      pendingArticleTotal: Number(dashboard.value?.pendingArticleTotal || 0)
    }
    trend.value = normalizeTrend(trend.value, trendDays.value)
  } finally {
    loading.value = false
  }
}

const maxMetric = computed(() => {
  const values = trend.value.records.flatMap((item) => [item.newUsers, item.newArticles, item.newComments]).map((value) => Number(value || 0))
  return Math.max(...values, 1)
})

const buildPoints = (resolver) => trend.value.records.map((item, index) => {
  const x = trend.value.records.length === 1 ? 400 : (800 / (trend.value.records.length - 1)) * index
  const y = 210 - ((Number(resolver(item) || 0) / maxMetric.value) * 170)
  return `${x},${y}`
}).join(' ')

const usersPoints = computed(() => buildPoints((item) => item.newUsers))
const articlesPoints = computed(() => buildPoints((item) => item.newArticles))
const commentsPoints = computed(() => buildPoints((item) => item.newComments))

const totalUsers = computed(() => trend.value.records.reduce((sum, item) => sum + Number(item.newUsers || 0), 0))
const totalArticles = computed(() => trend.value.records.reduce((sum, item) => sum + Number(item.newArticles || 0), 0))
const totalComments = computed(() => trend.value.records.reduce((sum, item) => sum + Number(item.newComments || 0), 0))
const avgArticles = computed(() => Math.round(totalArticles.value / Math.max(trend.value.records.length, 1)))

watch(trendDays, loadTrend)

onMounted(loadTrend)
</script>

<template>
  <section class="space-y-6">
    <AppSectionHeading
      eyebrow="Analytics Board"
      title="数据大屏"
      description="基于现有趋势统计接口，把 new-front 的活跃度趋势视图改成可切换 7 / 14 / 30 天的分析页。"
    >
      <template #actions>
        <div class="flex rounded-full bg-slate-100 p-1">
          <button
            v-for="days in [7, 14, 30]"
            :key="days"
            type="button"
            class="rounded-full px-4 py-2 text-sm font-black transition"
            :class="trendDays === days ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-500'"
            @click="trendDays = days"
          >
            {{ days }} 天
          </button>
        </div>
      </template>
    </AppSectionHeading>

    <div v-if="loading" class="grid gap-6 xl:grid-cols-[minmax(0,1fr)_340px]">
      <div class="h-[420px] animate-pulse rounded-[32px] bg-slate-100"></div>
      <div class="h-[420px] animate-pulse rounded-[32px] bg-slate-100"></div>
    </div>

    <template v-else>
      <div class="grid gap-6 xl:grid-cols-[minmax(0,1fr)_340px]">
        <AppSurfaceCard variant="strong" padding="xl" class="space-y-6 overflow-hidden">
          <div class="flex items-center justify-between gap-4">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Trend</p>
              <h3 class="mt-2 text-2xl font-black text-slate-900">活跃度趋势分析</h3>
            </div>
            <div class="flex gap-4 text-xs font-bold text-slate-400">
              <span class="inline-flex items-center gap-2"><span class="h-2 w-2 rounded-full bg-blue-600"></span> 新用户</span>
              <span class="inline-flex items-center gap-2"><span class="h-2 w-2 rounded-full bg-cyan-400"></span> 新文章</span>
              <span class="inline-flex items-center gap-2"><span class="h-2 w-2 rounded-full bg-violet-500"></span> 新评论</span>
            </div>
          </div>

          <div class="rounded-[28px] bg-slate-50/80 p-4">
            <svg viewBox="0 0 800 240" class="h-[320px] w-full">
              <line x1="0" y1="40" x2="800" y2="40" stroke="#e2e8f0" stroke-dasharray="4"></line>
              <line x1="0" y1="100" x2="800" y2="100" stroke="#e2e8f0" stroke-dasharray="4"></line>
              <line x1="0" y1="160" x2="800" y2="160" stroke="#e2e8f0" stroke-dasharray="4"></line>
              <line x1="0" y1="220" x2="800" y2="220" stroke="#e2e8f0"></line>
              <polyline :points="commentsPoints" fill="none" stroke="#8b5cf6" stroke-linecap="round" stroke-width="4"></polyline>
              <polyline :points="articlesPoints" fill="none" stroke="#22d3ee" stroke-linecap="round" stroke-width="4"></polyline>
              <polyline :points="usersPoints" fill="none" stroke="#2563eb" stroke-linecap="round" stroke-width="4"></polyline>
            </svg>
          </div>

          <div class="grid grid-cols-2 gap-3 md:grid-cols-4">
            <div class="rounded-[22px] bg-slate-50/80 p-4">
              <p class="text-xs font-semibold text-slate-400">总新增用户</p>
              <p class="mt-2 text-2xl font-black text-slate-900">{{ totalUsers }}</p>
            </div>
            <div class="rounded-[22px] bg-slate-50/80 p-4">
              <p class="text-xs font-semibold text-slate-400">总新增文章</p>
              <p class="mt-2 text-2xl font-black text-slate-900">{{ totalArticles }}</p>
            </div>
            <div class="rounded-[22px] bg-slate-50/80 p-4">
              <p class="text-xs font-semibold text-slate-400">总新增评论</p>
              <p class="mt-2 text-2xl font-black text-slate-900">{{ totalComments }}</p>
            </div>
            <div class="rounded-[22px] bg-slate-50/80 p-4">
              <p class="text-xs font-semibold text-slate-400">日均发文</p>
              <p class="mt-2 text-2xl font-black text-slate-900">{{ avgArticles }}</p>
            </div>
          </div>
        </AppSurfaceCard>

        <div class="space-y-6">
          <AppSurfaceCard variant="strong" padding="lg" class="space-y-5">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Summary</p>
              <h3 class="mt-2 text-xl font-black text-slate-900">运营摘要</h3>
            </div>
            <div class="space-y-4 text-sm leading-7 text-slate-500">
              <p>当前总用户数 <span class="font-black text-slate-900">{{ dashboard.userTotal }}</span>，近 {{ trendDays }} 天新增用户与内容都保持上扬。</p>
              <p>待审核内容当前为 <span class="font-black text-slate-900">{{ dashboard.pendingArticleTotal }}</span> 条，建议优先处理视频发布类和 AI 写作类高互动内容。</p>
              <p>评论增长速度高于新发文，说明社区互动还在放大，审核与用户治理要同步跟上。</p>
            </div>
          </AppSurfaceCard>

          <AppSurfaceCard variant="strong" padding="lg" class="space-y-4">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Timeline</p>
              <h3 class="mt-2 text-xl font-black text-slate-900">逐日趋势</h3>
            </div>
            <div class="space-y-3">
              <div
                v-for="record in trend.records"
                :key="record.date"
                class="rounded-[22px] border border-slate-100 bg-white p-4"
              >
                <div class="flex items-center justify-between gap-4">
                  <p class="text-sm font-black text-slate-900">{{ record.date }}</p>
                  <span class="text-xs font-semibold text-slate-400">{{ trendDays }} 天窗口</span>
                </div>
                <div class="mt-3 grid grid-cols-3 gap-3 text-xs text-slate-500">
                  <span>用户 {{ record.newUsers }}</span>
                  <span>文章 {{ record.newArticles }}</span>
                  <span>评论 {{ record.newComments }}</span>
                </div>
              </div>
            </div>
          </AppSurfaceCard>
        </div>
      </div>
    </template>
  </section>
</template>
