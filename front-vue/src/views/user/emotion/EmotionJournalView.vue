<script setup>
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { useToast } from '../../../composables/useToast'
import { getMyEmotionRecords } from '../../../shared/api/emotion'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppStateBlock from '../../../shared/components/AppStateBlock.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'

const { info } = useToast()

const records = ref([])
const loading = ref(true)
const DUPLICATE_RECORD_WINDOW_MS = 20 * 60 * 1000

const toneClass = (tone) => {
  const toneMap = {
    blue: 'bg-blue-50 text-blue-600',
    orange: 'bg-orange-50 text-orange-600',
    slate: 'bg-slate-100 text-slate-500',
    green: 'bg-emerald-50 text-emerald-600'
  }

  return toneMap[tone] || toneMap.blue
}

const normalizeTextKey = (value) => String(value || '').trim()

const resolveCreatedAtTime = (value) => {
  const date = new Date(value || '')
  return Number.isNaN(date.getTime()) ? 0 : date.getTime()
}

const dedupeRecords = (items = []) => {
  const sorted = [...items].sort((left, right) => {
    const timeGap = resolveCreatedAtTime(right?.createdAt) - resolveCreatedAtTime(left?.createdAt)
    if (timeGap !== 0) {
      return timeGap
    }
    return Number(right?.recordId || 0) - Number(left?.recordId || 0)
  })

  const result = []
  for (const record of sorted) {
    const titleKey = normalizeTextKey(record?.title)
    const excerptKey = normalizeTextKey(record?.excerpt)
    const createdAt = resolveCreatedAtTime(record?.createdAt)
    const duplicated = result.some((existing) => (
      normalizeTextKey(existing?.title) === titleKey
      && normalizeTextKey(existing?.excerpt) === excerptKey
      && Math.abs(resolveCreatedAtTime(existing?.createdAt) - createdAt) <= DUPLICATE_RECORD_WINDOW_MS
    ))

    if (!duplicated) {
      result.push(record)
    }
  }
  return result
}

const loadRecords = async () => {
  loading.value = true
  try {
    const payload = await getMyEmotionRecords()
    records.value = dedupeRecords(Array.isArray(payload) ? payload : [])
  } catch (error) {
    records.value = []
    info(error.message || '加载情绪记录失败')
  } finally {
    loading.value = false
  }
}

onMounted(loadRecords)

const visibleRecords = computed(() => records.value.slice(0, 5))
const trendRecords = computed(() => [...records.value].slice(0, 8).reverse())

const averagePositive = computed(() => {
  if (!records.value.length) {
    return 0
  }
  return Math.round(records.value.reduce((sum, item) => sum + (item.positiveScore || 0), 0) / records.value.length)
})

const primaryEmotion = computed(() => visibleRecords.value[0]?.emotionLabel || '暂无记录')

const stabilityLabel = computed(() => {
  if (!records.value.length) {
    return '暂无记录'
  }
  const scores = records.value.map((item) => item.positiveScore || 0)
  const spread = Math.max(...scores) - Math.min(...scores)
  if (spread < 15) {
    return '低波动（平稳）'
  }
  if (spread < 30) {
    return '中等波动'
  }
  return '高波动'
})

const buildPoints = (items, resolver) => {
  if (!items.length) {
    return ''
  }
  return items
    .map((item, index) => {
      const x = items.length === 1 ? 400 : (800 / (items.length - 1)) * index
      const y = 180 - ((resolver(item) || 0) / 100) * 140
      return `${x},${y}`
    })
    .join(' ')
}

const positivePoints = computed(() => buildPoints(trendRecords.value, (item) => item.positiveScore))
const confidencePoints = computed(() => buildPoints(trendRecords.value, (item) => item.confidenceScore))

const calendarCells = computed(() => {
  if (!records.value.length) {
    return Array.from({ length: 28 }, (_, index) => ({ key: index, level: 1 }))
  }

  return Array.from({ length: 28 }, (_, index) => {
    const record = records.value[index % records.value.length]
    const score = record?.positiveScore || 50
    const level = score >= 85 ? 4 : score >= 70 ? 3 : score >= 55 ? 2 : 1
    return {
      key: index,
      level,
      title: record?.title || '情绪记录'
    }
  })
})

const calendarClass = (level) => {
  const classMap = {
    1: 'bg-slate-100',
    2: 'bg-blue-100',
    3: 'bg-blue-300',
    4: 'bg-blue-500'
  }

  return classMap[level] || classMap[1]
}

const buildRecordLink = (record) => ({
  path: '/emotion/analyze',
  query: {
    title: record?.title || '',
    content: record?.excerpt || '',
    emotionLabel: record?.emotionLabel || '',
    positiveScore: String(record?.positiveScore ?? ''),
    negativeScore: String(record?.negativeScore ?? ''),
    confidenceScore: String(record?.confidenceScore ?? ''),
    tone: record?.tone || '',
    icon: record?.icon || '',
    emotionTags: Array.isArray(record?.emotionTags) ? record.emotionTags.join('|') : '',
    createdAtLabel: record?.createdAtLabel || ''
  }
})
</script>

<template>
  <section class="mx-auto max-w-[1440px] space-y-6">
    <AppSectionHeading
      eyebrow="Emotion Archive"
      title="情绪档案"
      description="把 new-front 的趋势折线、情绪日历和历史记录列表全部接到新的情绪记录接口，并按真实数据展示。"
    >
      <template #actions>
        <span class="rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-500">最近 30 天</span>
        <RouterLink
          to="/emotion/analyze"
          class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-4 py-2 text-sm font-semibold text-white hover:-translate-y-0.5"
        >
          <AppIcon name="psychology" class="text-[18px]" />
          <span>继续分析</span>
        </RouterLink>
      </template>
    </AppSectionHeading>

    <div v-if="loading" class="grid gap-6 xl:grid-cols-[minmax(0,1fr)_320px]">
      <div class="h-[360px] animate-pulse rounded-[32px] bg-slate-100"></div>
      <div class="h-[360px] animate-pulse rounded-[32px] bg-slate-100"></div>
    </div>

    <template v-else>
      <div class="grid gap-6 xl:grid-cols-[minmax(0,1fr)_320px]">
        <AppSurfaceCard variant="strong" padding="xl" class="space-y-6 overflow-hidden">
          <div class="flex items-center justify-between gap-4">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Trend</p>
              <h3 class="mt-2 text-2xl font-black text-slate-900">情绪趋势折线</h3>
            </div>
            <div class="flex gap-4 text-xs font-bold text-slate-400">
              <span class="inline-flex items-center gap-2"><span class="h-2 w-2 rounded-full bg-blue-600"></span> 正面度</span>
              <span class="inline-flex items-center gap-2"><span class="h-2 w-2 rounded-full bg-cyan-400"></span> 置信度</span>
            </div>
          </div>

          <div class="rounded-[28px] bg-slate-50/80 p-4">
            <svg viewBox="0 0 800 220" class="h-[280px] w-full">
              <line x1="0" y1="50" x2="800" y2="50" stroke="#e2e8f0" stroke-dasharray="4"></line>
              <line x1="0" y1="110" x2="800" y2="110" stroke="#e2e8f0" stroke-dasharray="4"></line>
              <line x1="0" y1="170" x2="800" y2="170" stroke="#e2e8f0" stroke-dasharray="4"></line>
              <polyline :points="confidencePoints" fill="none" stroke="#22d3ee" stroke-linecap="round" stroke-width="4"></polyline>
              <polyline :points="positivePoints" fill="none" stroke="#2563eb" stroke-linecap="round" stroke-width="4"></polyline>
            </svg>
          </div>

          <div class="flex justify-between gap-3 text-[10px] font-black uppercase tracking-[0.28em] text-slate-400">
            <span v-for="(item, index) in trendRecords" :key="item.recordId || index">第 {{ index + 1 }} 次</span>
          </div>
        </AppSurfaceCard>

        <div class="space-y-6">
          <AppSurfaceCard variant="strong" padding="lg" class="space-y-5">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Calendar</p>
              <h3 class="mt-2 text-xl font-black text-slate-900">情绪日历</h3>
            </div>

            <div class="grid grid-cols-7 gap-2">
              <div
                v-for="cell in calendarCells"
                :key="cell.key"
                class="aspect-square rounded-xl"
                :class="calendarClass(cell.level)"
                :title="cell.title"
              ></div>
            </div>

            <div class="space-y-3 text-sm">
              <div class="flex items-center justify-between">
                <span class="text-slate-500">主要情绪</span>
                <span class="font-black text-blue-600">{{ primaryEmotion }}</span>
              </div>
              <div class="flex items-center justify-between">
                <span class="text-slate-500">波动频率</span>
                <span class="font-black text-slate-900">{{ stabilityLabel }}</span>
              </div>
              <div class="flex items-center justify-between">
                <span class="text-slate-500">平均正面度</span>
                <span class="font-black text-cyan-600">{{ averagePositive }}%</span>
              </div>
            </div>
          </AppSurfaceCard>

          <AppSurfaceCard variant="ghost" padding="lg" class="space-y-3">
            <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">AI Suggestion</p>
            <p class="text-sm leading-7 text-slate-500">
              你最近的状态整体在回升。继续保留阶段性复盘，会更容易把波动转化成稳定的创作节奏。
            </p>
          </AppSurfaceCard>
        </div>
      </div>

      <AppSurfaceCard variant="strong" padding="xl" class="space-y-5">
        <div class="flex items-center justify-between gap-4">
          <div>
            <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Records</p>
            <h3 class="mt-2 text-2xl font-black text-slate-900">最近情绪分析记录</h3>
          </div>
          <span class="text-sm font-semibold text-slate-400">共 {{ records.length }} 条</span>
        </div>

        <div v-if="visibleRecords.length" class="space-y-3">
          <RouterLink
            v-for="record in visibleRecords"
            :key="record.recordId"
            :to="buildRecordLink(record)"
            class="flex flex-col gap-4 rounded-[26px] border border-slate-100 bg-white p-5 transition hover:-translate-y-0.5 hover:border-blue-100 md:flex-row md:items-center md:justify-between"
          >
            <div class="flex items-start gap-4">
              <div class="inline-flex h-12 w-12 items-center justify-center rounded-full" :class="toneClass(record.tone)">
                <AppIcon :name="record.icon" class="text-[22px]" />
              </div>
              <div class="space-y-2">
                <h4 class="text-lg font-black text-slate-900">{{ record.title }}</h4>
                <p class="max-w-3xl text-sm leading-7 text-slate-500">{{ record.excerpt }}</p>
                <div class="flex flex-wrap gap-2">
                  <span
                    v-for="tag in record.emotionTags"
                    :key="tag"
                    class="rounded-full border border-slate-100 bg-slate-50 px-3 py-1 text-xs font-bold text-slate-500"
                  >
                    {{ tag }}
                  </span>
                </div>
              </div>
            </div>

            <div class="space-y-2 text-right">
              <p class="text-sm font-black" :class="record.tone === 'orange' ? 'text-orange-600' : record.tone === 'green' ? 'text-emerald-600' : 'text-blue-600'">
                {{ record.emotionLabel }}
              </p>
              <p class="text-xs text-slate-400">正面度 {{ record.positiveScore }} / 置信度 {{ record.confidenceScore }}</p>
              <p class="text-xs font-semibold text-slate-400">{{ record.createdAtLabel }}</p>
              <span class="inline-flex items-center gap-1.5 rounded-full bg-blue-50 px-3 py-1.5 text-[12px] font-bold text-blue-600">
                <span>查看分析</span>
                <AppIcon name="arrow_outward" class="text-[15px]" />
              </span>
            </div>
          </RouterLink>
        </div>

        <AppStateBlock
          v-else
          icon="mood"
          title="还没有情绪分析记录"
          message="先去做一次情绪分析，新的记录会自动出现在这里。"
        />
      </AppSurfaceCard>
    </template>
  </section>
</template>
