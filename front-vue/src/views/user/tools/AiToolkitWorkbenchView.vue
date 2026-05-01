<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { generateLearningPlan, getProductivityOverview } from '../../../shared/api/productivity'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'
import LearningPlanToolDialog from './components/LearningPlanToolDialog.vue'
import QuizBuilderToolDialog from './components/QuizBuilderToolDialog.vue'
import StudyCardToolDialog from './components/StudyCardToolDialog.vue'
import WeeklyPlanToolDialog from './components/WeeklyPlanToolDialog.vue'

const route = useRoute()
const router = useRouter()

const overviewLoading = ref(true)
const plannerOverview = ref({})
const toolkitOverview = ref({})
const toolDialogOpen = ref(false)
const activeToolId = ref('learning-plan')

const toolOrder = ['learning-plan', 'study-card', 'quiz-builder', 'weekly-plan']

const defaultToolMeta = {
  'learning-plan': {
    id: 'learning-plan',
    tag: 'Planner',
    title: '学习路径规划',
    description: '先定方向，再拆执行路线，把一个学习主题整理成阶段化路径。',
    icon: 'map',
    metric: '基于真实学习画像生成',
    actionLabel: '打开规划弹窗'
  },
  'study-card': {
    id: 'study-card',
    tag: 'Review',
    title: '学习卡片生成',
    description: '把课程、文章或会议纪要压缩成复习友好的结构卡片。',
    icon: 'style',
    metric: '适合复盘与回顾',
    actionLabel: '打开学习卡片'
  },
  'quiz-builder': {
    id: 'quiz-builder',
    tag: 'Practice',
    title: '一键出题',
    description: '根据现有内容自动生成练习题，适合课后训练与团队共学。',
    icon: 'quiz',
    metric: '适合即时训练',
    actionLabel: '打开出题弹窗'
  },
  'weekly-plan': {
    id: 'weekly-plan',
    tag: 'Execute',
    title: '周计划细化',
    description: '把目标拆成每天可执行的动作，让学习安排更可落地。',
    icon: 'calendar_month',
    metric: '适合每周推进',
    actionLabel: '打开周计划弹窗'
  }
}

const normalizeText = (value, fallback = '') => {
  const nextValue = String(value || '').trim()
  return nextValue || fallback
}

const isSupportedTool = (toolId) => toolOrder.includes(toolId)

const plannerSummary = computed(() => normalizeText(plannerOverview.value?.summary))
const plannerQuickStats = computed(() => {
  if (!Array.isArray(plannerOverview.value?.quickStats)) {
    return []
  }

  return plannerOverview.value.quickStats.filter(Boolean).slice(0, 3)
})

const toolkitDefaults = computed(() => {
  if (!toolkitOverview.value || typeof toolkitOverview.value !== 'object') {
    return {}
  }

  return toolkitOverview.value.defaults || {}
})

const toolkitHighlights = computed(() => {
  if (!Array.isArray(toolkitOverview.value?.highlights)) {
    return []
  }

  return toolkitOverview.value.highlights.filter(Boolean).slice(0, 3)
})

const buildLearningPlanCard = () => {
  const defaultCard = defaultToolMeta['learning-plan']
  const firstStat = plannerQuickStats.value[0]
  const statLabel = normalizeText(firstStat?.label, '规划视角')
  const statValue = normalizeText(firstStat?.value, '已就绪')

  return {
    ...defaultCard,
    description: plannerSummary.value || defaultCard.description,
    metric: firstStat ? `${statLabel} · ${statValue}` : defaultCard.metric
  }
}

const buildToolkitCard = (toolId) => {
  const defaultCard = defaultToolMeta[toolId]
  const serverCard = Array.isArray(toolkitOverview.value?.tools)
    ? toolkitOverview.value.tools.find((item) => normalizeText(item?.id) === toolId)
    : null

  return {
    ...defaultCard,
    ...(serverCard || {}),
    id: toolId,
    icon: defaultCard.icon,
    tag: normalizeText(serverCard?.tag, defaultCard.tag),
    title: normalizeText(serverCard?.title, defaultCard.title),
    description: normalizeText(serverCard?.description, defaultCard.description),
    metric: normalizeText(serverCard?.metric, defaultCard.metric),
    actionLabel: defaultCard.actionLabel
  }
}

const toolkitCards = computed(() => {
  return toolOrder.map((toolId) => {
    if (toolId === 'learning-plan') {
      return buildLearningPlanCard()
    }

    return buildToolkitCard(toolId)
  })
})

const activeToolCard = computed(() => {
  return toolkitCards.value.find((item) => item.id === activeToolId.value) || toolkitCards.value[0] || defaultToolMeta['learning-plan']
})

const toolDialogRegistry = {
  'learning-plan': {
    component: LearningPlanToolDialog,
    request: generateLearningPlan,
    getProps: () => ({
      planner: plannerOverview.value
    })
  },
  'study-card': {
    component: StudyCardToolDialog,
    getProps: () => ({
      defaults: toolkitDefaults.value
    })
  },
  'quiz-builder': {
    component: QuizBuilderToolDialog,
    getProps: () => ({
      defaults: toolkitDefaults.value
    })
  },
  'weekly-plan': {
    component: WeeklyPlanToolDialog,
    getProps: () => ({
      defaults: toolkitDefaults.value
    })
  }
}

const activeToolDialog = computed(() => toolDialogRegistry[activeToolId.value]?.component || null)

const activeToolDialogProps = computed(() => {
  return toolDialogRegistry[activeToolId.value]?.getProps?.() || {}
})

const clearDialogQuery = () => {
  const nextQuery = { ...route.query }
  delete nextQuery.tool
  delete nextQuery.open
  return nextQuery
}

const syncDialogFromRoute = () => {
  const queryToolId = normalizeText(route.query.tool)
  const shouldOpen = route.query.open === '1' && isSupportedTool(queryToolId)

  if (shouldOpen) {
    activeToolId.value = queryToolId
    toolDialogOpen.value = true
    return
  }

  toolDialogOpen.value = false
}

const openToolDialog = (toolId) => {
  if (!isSupportedTool(toolId)) {
    return
  }

  activeToolId.value = toolId
  toolDialogOpen.value = true

  router.replace({
    path: route.path,
    query: {
      ...route.query,
      tool: toolId,
      open: '1'
    }
  }).catch(() => {})
}

const closeToolDialog = () => {
  toolDialogOpen.value = false

  router.replace({
    path: route.path,
    query: clearDialogQuery()
  }).catch(() => {})
}

const loadOverview = async () => {
  overviewLoading.value = true

  try {
    const payload = await getProductivityOverview()
    plannerOverview.value = payload?.planner || {}
    toolkitOverview.value = payload?.toolkit || {}
  } catch {
    plannerOverview.value = {}
    toolkitOverview.value = {}
  } finally {
    overviewLoading.value = false
  }
}

watch(
  () => [route.query.tool, route.query.open],
  () => {
    syncDialogFromRoute()
  },
  { immediate: true }
)

onMounted(loadOverview)
</script>

<template>
  <section class="mx-auto max-w-[1440px] space-y-6">
    <AppSectionHeading
      eyebrow="AI Toolkit"
      title="AI 工具箱"
      description="四个真实能力统一收口到一个工作台里，点击工具卡片后直接弹出对应对话框生成内容。"
    />

    <div class="space-y-6">
      <div class="flex flex-wrap gap-3 text-xs font-semibold text-slate-500">
        <span class="rounded-full border border-slate-200 bg-white px-3 py-1">
          当前聚焦：{{ activeToolCard.title }}
        </span>
        <span class="rounded-full border border-slate-200 bg-white px-3 py-1">
          {{ activeToolCard.metric }}
        </span>
        <span class="rounded-full border border-slate-200 bg-white px-3 py-1">
          {{ overviewLoading ? '真实概览同步中...' : '真实概览已接入' }}
        </span>
      </div>

      <div class="grid gap-4 md:grid-cols-2 xl:grid-cols-4">
        <button
          v-for="tool in toolkitCards"
          :key="tool.id"
          type="button"
          class="group rounded-[28px] border border-slate-100 bg-white p-5 text-left transition hover:-translate-y-1 hover:border-blue-100 hover:shadow-lg hover:shadow-blue-500/10"
          @click="openToolDialog(tool.id)"
        >
          <div class="flex items-center justify-between gap-3">
            <span class="inline-flex h-12 w-12 items-center justify-center rounded-[18px] bg-slate-50 text-blue-600 transition group-hover:bg-blue-50">
              <AppIcon :name="tool.icon" class="text-[22px]" />
            </span>
            <span class="rounded-full bg-slate-900 px-3 py-1 text-[11px] font-black uppercase tracking-[0.24em] text-white">
              {{ tool.tag }}
            </span>
          </div>

          <h3 class="mt-4 text-xl font-black text-slate-900">{{ tool.title }}</h3>
          <p class="mt-2 min-h-[84px] text-sm leading-7 text-slate-500">{{ tool.description }}</p>
          <p class="mt-3 text-xs font-semibold text-blue-600">{{ tool.metric }}</p>
          <div class="mt-5 inline-flex items-center gap-2 text-sm font-bold text-slate-700">
            <span>{{ tool.actionLabel }}</span>
            <AppIcon name="arrow_forward" class="text-[18px] transition group-hover:translate-x-0.5" />
          </div>
        </button>
      </div>

      <AppSurfaceCard variant="strong" padding="lg" class="space-y-4">
        <div>
          <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Flow</p>
          <h3 class="mt-2 text-2xl font-black text-slate-900">推荐使用顺序</h3>
        </div>

        <div class="grid gap-3 md:grid-cols-3">
          <div class="rounded-[24px] bg-slate-50/80 p-4">
            <p class="text-sm font-black text-slate-900">1. 先做学习路径规划</p>
            <p class="mt-2 text-sm leading-7 text-slate-500">
              先把大方向定下来，再去做复习卡片、练习题和周计划，执行会更顺。
            </p>
          </div>
          <div class="rounded-[24px] bg-slate-50/80 p-4">
            <p class="text-sm font-black text-slate-900">2. 再做拆解与训练</p>
            <p class="mt-2 text-sm leading-7 text-slate-500">
              学习卡片适合复盘，一键出题适合训练，周计划适合把目标落成每天的动作。
            </p>
          </div>
          <div class="rounded-[24px] bg-slate-50/80 p-4">
            <p class="text-sm font-black text-slate-900">{{ toolkitHighlights[0]?.title || '3. 持续沉淀产出' }}</p>
            <p class="mt-2 text-sm leading-7 text-slate-500">
              {{ toolkitHighlights[0]?.description || '生成结果先拿去执行和复盘，后面再决定是否继续整理成更正式的内容。' }}
            </p>
          </div>
        </div>
      </AppSurfaceCard>
    </div>

    <component
      :is="activeToolDialog"
      v-if="activeToolDialog"
      :key="activeToolId"
      :open="toolDialogOpen"
      v-bind="activeToolDialogProps"
      @close="closeToolDialog"
    />
  </section>
</template>
