<script setup>
import { computed, ref, watch } from 'vue'
import DOMPurify from 'dompurify'
import MarkdownIt from 'markdown-it'
import { useToast } from '../../../../composables/useToast'
import AiFullscreenLoadingOverlay from '../../../../shared/components/AiFullscreenLoadingOverlay.vue'
import { generateLearningPlan } from '../../../../shared/api/productivity'
import AiToolDialogShell from './AiToolDialogShell.vue'
import { useFakeAiProgress } from './useFakeAiProgress'

const markdown = new MarkdownIt({
  html: false,
  linkify: true,
  breaks: true
})
markdown.enable(['table'])

const props = defineProps({
  open: {
    type: Boolean,
    default: false
  },
  planner: {
    type: Object,
    default: () => ({})
  }
})

const emit = defineEmits(['close'])

const { success, warning, info } = useToast()

const major = ref('')
const generating = ref(false)
const planMarkdown = ref('')
const model = ref('')
const generatedAt = ref('')
const { progressValue, startProgress, finishProgress, resetProgress } = useFakeAiProgress()

const suggestionChips = computed(() => {
  if (!Array.isArray(props.planner?.suggestions)) {
    return []
  }

  return props.planner.suggestions
    .map((item) => String(item || '').trim())
    .filter(Boolean)
})

const quickStats = computed(() => {
  if (!Array.isArray(props.planner?.quickStats)) {
    return []
  }

  return props.planner.quickStats.filter(Boolean)
})

const plannerSummary = computed(() => String(props.planner?.summary || '').trim())

const plannerSeed = computed(() => JSON.stringify({
  summary: plannerSummary.value,
  suggestedTopic: String(props.planner?.suggestedTopic || '').trim(),
  suggestions: suggestionChips.value,
  quickStats: quickStats.value
}))

const generatedAtText = computed(() => {
  if (!generatedAt.value) {
    return ''
  }

  const nextDate = new Date(generatedAt.value)
  if (Number.isNaN(nextDate.getTime())) {
    return generatedAt.value
  }

  return nextDate.toLocaleString('zh-CN')
})

const renderedPlan = computed(() => {
  if (!planMarkdown.value) {
    return ''
  }

  return DOMPurify.sanitize(markdown.render(String(planMarkdown.value || '').trim()))
})

const resetState = () => {
  major.value = ''
  generating.value = false
  planMarkdown.value = ''
  model.value = ''
  generatedAt.value = ''
  resetProgress()
}

const hydrateFromPlanner = () => {
  resetState()

  const suggestedTopic = String(props.planner?.suggestedTopic || '').trim()
  major.value = suggestedTopic || suggestionChips.value[0] || ''
}

const applyPreset = (preset) => {
  major.value = preset
}

const copyResult = async () => {
  if (!planMarkdown.value.trim()) {
    warning('当前没有可复制的学习路径')
    return
  }

  try {
    await navigator.clipboard.writeText(planMarkdown.value)
    success('学习路径已复制到剪贴板')
  } catch {
    warning('复制失败，请手动复制')
  }
}

const downloadResult = () => {
  if (!planMarkdown.value.trim()) {
    warning('当前没有可下载的学习路径')
    return
  }

  const filename = `${(major.value.trim() || '学习路径').replace(/[\\\\/:*?\"<>|]/g, '-').slice(0, 40)}-学习路径.md`
  const blob = new Blob([planMarkdown.value], { type: 'text/markdown;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.click()
  URL.revokeObjectURL(url)
  success('学习路径 Markdown 已开始下载')
}

const runLearningPlan = async () => {
  const normalizedMajor = major.value.trim()
  if (!normalizedMajor) {
    warning('请先输入专业或学习方向')
    return
  }

  generating.value = true
  startProgress()
  planMarkdown.value = ''
  model.value = ''
  generatedAt.value = ''

  try {
    const payload = await generateLearningPlan(normalizedMajor)
    const nextPlan = String(payload?.plan || payload?.content || '').trim()
    if (!nextPlan) {
      throw new Error('接口未返回有效规划内容')
    }

    planMarkdown.value = nextPlan
    model.value = String(payload?.model || '').trim()
    generatedAt.value = String(payload?.generatedAt || '').trim()
    success('学习路径已生成')
  } catch (error) {
    info(error.message || '学习路径生成失败')
  } finally {
    await finishProgress()
    generating.value = false
  }
}

watch(
  () => [props.open, plannerSeed.value],
  ([isOpen]) => {
    if (isOpen) {
      hydrateFromPlanner()
      return
    }

    resetState()
  },
  { immediate: true }
)
</script>

<template>
  <AiFullscreenLoadingOverlay
    :visible="generating"
    title="AI 正在生成学习路径"
    description="系统正在拆解阶段目标与执行路径，请稍等片刻。"
  />
  <AiToolDialogShell
    :open="open"
    :loading="generating"
    :progress-value="progressValue"
    eyebrow="Learning Plan"
    title="学习路径规划"
    subtitle="用真实学习概览做默认值，生成阶段化学习路线和后续执行方向。"
    icon="map"
    size="2xl"
    @close="emit('close')"
  >
    <div class="grid gap-6 xl:grid-cols-[minmax(0,1fr)_280px]">
      <div class="space-y-6">
        <div class="rounded-[28px] border border-slate-100 bg-slate-50/80 p-5">
          <p class="text-sm leading-7 text-slate-600">
            {{ plannerSummary || '输入专业、方向或目标岗位，AI 会帮你拆出阶段化学习路径。' }}
          </p>
        </div>

        <div class="space-y-4 rounded-[28px] border border-slate-100 bg-white p-5">
          <label class="space-y-2">
            <span class="ml-1 text-xs font-black uppercase tracking-[0.24em] text-slate-400">专业 / 方向</span>
            <input
              v-model="major"
              type="text"
              maxlength="80"
              placeholder="例如：软件工程（后端方向）"
              class="w-full rounded-[22px] border border-slate-200 bg-slate-50/85 px-4 py-3 text-sm outline-none placeholder:text-slate-300 focus:border-blue-200"
              @keyup.enter="runLearningPlan"
            >
          </label>

          <div v-if="suggestionChips.length" class="flex flex-wrap gap-2">
            <button
              v-for="preset in suggestionChips"
              :key="preset"
              type="button"
              class="rounded-full border border-slate-200 bg-white px-4 py-2 text-xs font-bold text-slate-500 transition hover:border-blue-100 hover:text-blue-600"
              @click="applyPreset(preset)"
            >
              {{ preset }}
            </button>
          </div>

          <div class="flex flex-wrap gap-3">
            <button
              type="button"
              class="rounded-full bg-slate-900 px-5 py-3 text-sm font-bold text-white transition hover:-translate-y-0.5 disabled:cursor-not-allowed disabled:opacity-60"
              :disabled="generating"
              @click="runLearningPlan"
            >
              {{ generating ? '生成中...' : '生成学习路径' }}
            </button>
            <button
              type="button"
              class="rounded-full border border-slate-200 bg-white px-5 py-3 text-sm font-bold text-slate-600 transition hover:-translate-y-0.5"
              @click="copyResult"
            >
              复制 Markdown
            </button>
            <button
              type="button"
              class="rounded-full border border-blue-200 bg-blue-50 px-5 py-3 text-sm font-bold text-blue-600 transition hover:-translate-y-0.5"
              @click="downloadResult"
            >
              下载 Markdown
            </button>
          </div>
        </div>

        <div class="space-y-4 rounded-[28px] border border-slate-100 bg-white p-5">
          <div class="flex flex-wrap items-center justify-between gap-3">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Result</p>
              <h4 class="mt-2 text-2xl font-black text-slate-900">规划结果</h4>
            </div>

            <div class="flex flex-wrap gap-2 text-xs font-semibold text-slate-400">
              <span v-if="model" class="rounded-full border border-slate-200 bg-slate-50 px-3 py-1">模型：{{ model }}</span>
              <span v-if="generatedAtText" class="rounded-full border border-slate-200 bg-slate-50 px-3 py-1">{{ generatedAtText }}</span>
            </div>
          </div>

          <template v-if="renderedPlan">
            <!-- eslint-disable vue/no-v-html -->
            <div
              class="prose prose-slate max-w-none rounded-[28px] bg-slate-50/80 p-6 prose-headings:font-black prose-p:leading-8 prose-li:leading-8"
              v-html="renderedPlan"
            ></div>
            <!-- eslint-enable vue/no-v-html -->
          </template>

          <div
            v-else
            class="rounded-[24px] border border-dashed border-slate-200 bg-slate-50/80 px-5 py-6 text-sm leading-7 text-slate-500"
          >
            输入方向后点击“生成学习路径”，这里会展示一份结构化 Markdown 规划结果。
          </div>
        </div>
      </div>

      <div class="space-y-4">
        <div
          v-for="stat in quickStats"
          :key="stat.key || stat.label"
          class="rounded-[24px] border border-slate-100 bg-slate-50/80 p-4"
        >
          <p class="text-xs font-semibold text-slate-400">{{ stat.label || '规划维度' }}</p>
          <p class="mt-2 text-3xl font-black text-slate-900">{{ stat.value || '--' }}</p>
          <p class="mt-1 text-sm leading-7 text-slate-500">{{ stat.hint || '根据当前学习画像生成的建议维度。' }}</p>
        </div>

        <div class="rounded-[24px] border border-slate-100 bg-white p-4">
          <p class="text-sm font-black text-slate-900">推荐下一步</p>
          <p class="mt-2 text-sm leading-7 text-slate-500">
            路径规划更适合先定方向，生成后再去做学习卡片、出题和周计划细化，会更容易落到每天执行。
          </p>
        </div>
      </div>
    </div>
  </AiToolDialogShell>
</template>
