<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { useToast } from '../../../composables/useToast'
import { getDailyNews } from '../../../shared/api/dailyNews'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppStateBlock from '../../../shared/components/AppStateBlock.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'

const route = useRoute()
const router = useRouter()
const { info, warning } = useToast()

const createEmptyNewsPayload = () => ({
  date: '',
  news: [],
  tip: '',
  link: '',
  image: '',
  cover: '',
  dayOfWeek: '',
  lunarDate: ''
})

const loading = ref(true)
const selectedIndex = ref(0)
const newsPayload = ref(createEmptyNewsPayload())

const clampIndex = (index, length) => {
  if (!Number.isFinite(index) || length <= 0) {
    return 0
  }

  return Math.min(Math.max(index, 0), length - 1)
}

const parseRouteIndex = () => {
  const raw = Number(route.params.index)
  if (!Number.isFinite(raw) || raw <= 0) {
    return 0
  }
  return raw - 1
}

const syncRouteIndex = (index, replace = false) => {
  const nextValue = String(index + 1)
  if (String(route.params.index || '') === nextValue) {
    return
  }

  const target = {
    name: 'DailyNewsDigestPage',
    params: { index: nextValue }
  }

  if (replace) {
    router.replace(target)
    return
  }

  router.push(target)
}

const selectedNews = computed(() => newsPayload.value.news?.[selectedIndex.value] || '')
const totalNews = computed(() => newsPayload.value.news?.length || 0)
const hasPrev = computed(() => selectedIndex.value > 0)
const hasNext = computed(() => selectedIndex.value < totalNews.value - 1)
const headerMeta = computed(() => {
  return [newsPayload.value.date, newsPayload.value.dayOfWeek, newsPayload.value.lunarDate]
    .filter(Boolean)
    .join(' · ')
})
const coverAsset = computed(() => newsPayload.value.image || newsPayload.value.cover || '')

const quickStats = computed(() => [
  {
    label: '今日条数',
    value: totalNews.value,
    hint: '按日更新'
  },
  {
    label: '当前序号',
    value: totalNews.value ? selectedIndex.value + 1 : 0,
    hint: '可逐条浏览'
  },
  {
    label: '内容类型',
    value: '热议摘要',
    hint: '来自每日资讯源'
  }
])

const openByIndex = (index) => {
  const nextIndex = clampIndex(index, totalNews.value)
  selectedIndex.value = nextIndex
  syncRouteIndex(nextIndex)
}

const goPrev = () => {
  if (!hasPrev.value) return
  openByIndex(selectedIndex.value - 1)
}

const goNext = () => {
  if (!hasNext.value) return
  openByIndex(selectedIndex.value + 1)
}

const openSourceLink = () => {
  if (!newsPayload.value.link) {
    warning('当前没有可打开的原文链接')
    return
  }

  window.open(newsPayload.value.link, '_blank', 'noopener,noreferrer')
}

const loadDailyNews = async () => {
  loading.value = true

  try {
    const controller = new AbortController()
    const timeoutId = setTimeout(() => controller.abort(), 10000)
    let data

    try {
      data = await getDailyNews({ signal: controller.signal })
    } finally {
      clearTimeout(timeoutId)
    }

    if (!Array.isArray(data.news) || !data.news.length) {
      throw new Error('每日热议为空')
    }

    newsPayload.value = data
  } catch (error) {
    newsPayload.value = createEmptyNewsPayload()
    info(error.message || '每日热议加载失败')
  } finally {
    const nextIndex = clampIndex(parseRouteIndex(), newsPayload.value.news.length)
    selectedIndex.value = nextIndex
    syncRouteIndex(nextIndex, true)
    loading.value = false
  }
}

watch(
  () => route.params.index,
  () => {
    if (!newsPayload.value.news.length) {
      return
    }

    selectedIndex.value = clampIndex(parseRouteIndex(), newsPayload.value.news.length)
  }
)

onMounted(loadDailyNews)
</script>

<template>
  <section class="mx-auto max-w-[1360px] space-y-5">
    <AppSectionHeading
      eyebrow="Daily Digest"
      title="今日热议"
      description="把旧版 daily-news 重构成新的社区信息页：左侧看单条详情，右侧快速切换整份热议列表。"
    >
      <template #actions>
        <button
          type="button"
          class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-3.5 py-2 text-[13px] font-semibold text-slate-600 hover:-translate-y-0.5"
          @click="loadDailyNews"
        >
          <AppIcon name="refresh" class="text-[18px]" />
          <span>刷新</span>
        </button>
        <RouterLink
          to="/"
          class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-3.5 py-2 text-[13px] font-semibold text-white hover:-translate-y-0.5"
        >
          <AppIcon name="home" class="text-[18px]" />
          <span>回到首页</span>
        </RouterLink>
      </template>
    </AppSectionHeading>

    <div v-if="loading" class="grid gap-5 xl:grid-cols-[minmax(0,1fr)_320px]">
      <div class="h-[340px] animate-pulse rounded-[24px] bg-slate-100"></div>
      <div class="h-[340px] animate-pulse rounded-[24px] bg-slate-100"></div>
    </div>

    <template v-else-if="totalNews">
      <div class="grid gap-5 xl:grid-cols-[minmax(0,1fr)_320px]">
        <div class="space-y-5">
          <AppSurfaceCard variant="tint" padding="lg" class="overflow-hidden">
            <div class="grid gap-5 lg:grid-cols-[1.1fr_0.9fr] lg:items-end">
              <div class="space-y-4">
                <div class="flex flex-wrap gap-2 text-xs font-semibold text-slate-400">
                  <span class="rounded-full border border-slate-200 bg-white px-3 py-1">
                    {{ headerMeta || '每日更新' }}
                  </span>
                </div>

                <div>
                  <h2 class="text-[1.95rem] font-black tracking-tight text-slate-900 md:text-[2.35rem]">
                    第 {{ selectedIndex + 1 }} 条热议
                  </h2>
                  <p class="mt-3 max-w-3xl text-sm leading-6 text-slate-600 md:text-[15px]">
                    {{ selectedNews }}
                  </p>
                </div>

                <div
                  v-if="newsPayload.tip"
                  class="rounded-[20px] border border-white/70 bg-white/72 p-3.5 text-sm leading-6 text-slate-500"
                >
                  今日一句：{{ newsPayload.tip }}
                </div>

                <div class="flex flex-wrap gap-3">
                  <button
                    type="button"
                    class="inline-flex items-center gap-2 rounded-full px-3.5 py-2 text-[13px] font-bold ring-1 transition"
                    :class="hasPrev
                      ? 'bg-white text-slate-700 ring-slate-200 hover:-translate-y-0.5'
                      : 'cursor-not-allowed bg-slate-100 text-slate-300 ring-slate-100'"
                    :disabled="!hasPrev"
                    @click="goPrev"
                  >
                    <AppIcon name="chevron_left" class="text-[18px]" />
                    <span>上一条</span>
                  </button>
                  <button
                    type="button"
                    class="inline-flex items-center gap-2 rounded-full px-3.5 py-2 text-[13px] font-bold ring-1 transition"
                    :class="hasNext
                      ? 'bg-white text-slate-700 ring-slate-200 hover:-translate-y-0.5'
                      : 'cursor-not-allowed bg-slate-100 text-slate-300 ring-slate-100'"
                    :disabled="!hasNext"
                    @click="goNext"
                  >
                    <span>下一条</span>
                    <AppIcon name="chevron_right" class="text-[18px]" />
                  </button>
                  <button
                    type="button"
                    class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-3.5 py-2 text-[13px] font-bold text-white hover:-translate-y-0.5"
                    @click="openSourceLink"
                  >
                    <AppIcon name="open_in_new" class="text-[18px]" />
                    <span>原文链接</span>
                  </button>
                </div>
              </div>

              <div class="grid gap-3 sm:grid-cols-3 lg:grid-cols-1">
                <div
                  v-for="item in quickStats"
                  :key="item.label"
                  class="rounded-[18px] border border-white/70 bg-white/72 p-3"
                >
                  <p class="text-xs font-semibold text-slate-400">{{ item.label }}</p>
                  <p class="mt-2 text-[1.65rem] font-black text-slate-900">{{ item.value }}</p>
                  <p class="mt-1 text-sm text-slate-500">{{ item.hint }}</p>
                </div>
              </div>
            </div>
          </AppSurfaceCard>

          <AppSurfaceCard
            v-if="coverAsset"
            variant="strong"
            padding="sm"
            class="overflow-hidden"
          >
            <img
              :src="coverAsset"
              alt="今日热议配图"
              class="w-full rounded-[22px] object-cover"
            >
          </AppSurfaceCard>
        </div>

        <div class="space-y-5">
          <AppSurfaceCard variant="strong" padding="md" class="space-y-4">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">News List</p>
              <h3 class="mt-2 text-xl font-black text-slate-900">今日完整列表</h3>
            </div>

            <div class="space-y-3">
              <button
                v-for="(item, index) in newsPayload.news"
                :key="`${newsPayload.date}-${index}`"
                type="button"
                class="w-full rounded-[20px] border p-3.5 text-left transition"
                :class="selectedIndex === index
                  ? 'border-blue-200 bg-blue-50/70 shadow-sm shadow-blue-500/10'
                  : 'border-slate-100 bg-white hover:border-blue-100'"
                @click="openByIndex(index)"
              >
                <p class="text-[11px] font-black uppercase tracking-[0.24em] text-slate-400">
                  NO.{{ index + 1 }}
                </p>
                <p class="mt-2 text-sm leading-6 text-slate-600">
                  {{ item }}
                </p>
              </button>
            </div>
          </AppSurfaceCard>

          <AppSurfaceCard variant="ghost" padding="md" class="space-y-3">
            <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Next Step</p>
            <p class="text-sm leading-7 text-slate-500">
              如果今天的热议里有一条特别值得追踪，可以继续转到 AI 工具箱整理成学习卡片，或者直接进高级编辑器写成一篇观察稿。
            </p>
            <div class="flex flex-col gap-3">
              <RouterLink
                to="/ai-tools"
                class="flex items-center justify-between rounded-[18px] border border-slate-100 bg-white px-3.5 py-2.5 text-[13px] font-bold text-slate-700"
              >
                <span>前往 AI 工具箱</span>
                <AppIcon name="arrow_forward" class="text-[18px]" />
              </RouterLink>
              <RouterLink
                to="/editor"
                class="flex items-center justify-between rounded-[18px] border border-slate-100 bg-white px-3.5 py-2.5 text-[13px] font-bold text-slate-700"
              >
                <span>进入高级编辑器</span>
                <AppIcon name="arrow_forward" class="text-[18px]" />
              </RouterLink>
            </div>
          </AppSurfaceCard>
        </div>
      </div>
    </template>

    <div v-else class="grid gap-5 xl:grid-cols-[minmax(0,1fr)_320px]">
      <AppSurfaceCard variant="strong" padding="xl">
        <AppStateBlock
          icon="newspaper"
          title="暂时没有可展示的热议内容"
          message="每日资讯源当前没有返回可用数据，可以稍后刷新重试。"
          action-label="重新加载"
          @action="loadDailyNews"
        />
      </AppSurfaceCard>

      <AppSurfaceCard variant="ghost" padding="md" class="space-y-3">
        <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Next Step</p>
        <p class="text-sm leading-7 text-slate-500">
          你也可以先回到首页、学习路径或 AI 工具箱继续处理其他任务，稍后再回来查看今日热议。
        </p>
        <div class="flex flex-col gap-3">
          <RouterLink
            to="/"
            class="flex items-center justify-between rounded-[18px] border border-slate-100 bg-white px-3.5 py-2.5 text-[13px] font-bold text-slate-700"
          >
            <span>回到首页</span>
            <AppIcon name="arrow_forward" class="text-[18px]" />
          </RouterLink>
          <RouterLink
            to="/ai-tools"
            class="flex items-center justify-between rounded-[18px] border border-slate-100 bg-white px-3.5 py-2.5 text-[13px] font-bold text-slate-700"
          >
            <span>前往 AI 工具箱</span>
            <AppIcon name="arrow_forward" class="text-[18px]" />
          </RouterLink>
        </div>
      </AppSurfaceCard>
    </div>
  </section>
</template>
