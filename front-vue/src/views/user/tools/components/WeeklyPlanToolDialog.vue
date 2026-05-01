<script setup>
import { computed, ref, watch } from 'vue'
import DOMPurify from 'dompurify'
import MarkdownIt from 'markdown-it'
import { useToast } from '../../../../composables/useToast'
import AiFullscreenLoadingOverlay from '../../../../shared/components/AiFullscreenLoadingOverlay.vue'
import { generateWeeklyPlanRefine } from '../../../../shared/api/productivity'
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
  defaults: {
    type: Object,
    default: () => ({})
  }
})

const emit = defineEmits(['close'])

const { success, warning, info } = useToast()

const title = ref('')
const goal = ref('')
const context = ref('')
const dailyMinutes = ref(120)
const result = ref('')
const loading = ref(false)
const model = ref('')
const generatedAt = ref('')
const { progressValue, startProgress, finishProgress, resetProgress } = useFakeAiProgress()

const defaultsSeed = computed(() => JSON.stringify({
  weeklyTitle: String(props.defaults?.weeklyTitle || '').trim(),
  weeklyGoal: String(props.defaults?.weeklyGoal || '').trim(),
  weeklyContext: String(props.defaults?.weeklyContext || '').trim(),
  dailyMinutes: Number(props.defaults?.dailyMinutes || 120)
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

const renderedResult = computed(() => {
  if (!result.value) {
    return ''
  }

  return DOMPurify.sanitize(markdown.render(String(result.value || '').trim()))
})

const normalizeDailyMinutes = (value) => {
  const numericValue = Number(value || 0)
  if (!Number.isFinite(numericValue)) {
    return 120
  }

  return Math.min(360, Math.max(30, Math.round(numericValue)))
}

const resetState = () => {
  title.value = ''
  goal.value = ''
  context.value = ''
  dailyMinutes.value = 120
  result.value = ''
  loading.value = false
  model.value = ''
  generatedAt.value = ''
  resetProgress()
}

const hydrateFromDefaults = () => {
  resetState()
  title.value = String(props.defaults?.weeklyTitle || '').trim()
  goal.value = String(props.defaults?.weeklyGoal || '').trim()
  context.value = String(props.defaults?.weeklyContext || '').trim()
  dailyMinutes.value = normalizeDailyMinutes(props.defaults?.dailyMinutes || 120)
}

const copyResult = async () => {
  if (!result.value.trim()) {
    warning('当前没有可复制的周计划')
    return
  }

  try {
    await navigator.clipboard.writeText(result.value)
    success('周计划已复制到剪贴板')
  } catch {
    warning('复制失败，请手动复制')
  }
}

const downloadResult = () => {
  if (!result.value.trim()) {
    warning('当前没有可下载的周计划')
    return
  }

  const filename = `${(title.value.trim() || goal.value.trim() || '周计划').replace(/[\\\\/:*?\"<>|]/g, '-').slice(0, 40)}.md`
  const blob = new Blob([result.value], { type: 'text/markdown;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.click()
  URL.revokeObjectURL(url)
  success('周计划 Markdown 已开始下载')
}

const runWeeklyPlan = async () => {
  const normalizedGoal = goal.value.trim()
  if (!normalizedGoal) {
    warning('请先输入本周目标')
    return
  }

  loading.value = true
  startProgress()
  result.value = ''
  model.value = ''
  generatedAt.value = ''

  try {
    const payload = await generateWeeklyPlanRefine({
      title: title.value.trim(),
      goal: normalizedGoal,
      context: context.value.trim(),
      dailyMinutes: normalizeDailyMinutes(dailyMinutes.value)
    })
    const nextResult = String(payload?.weeklyPlan || payload?.plan || payload?.content || '').trim()
    if (!nextResult) {
      throw new Error('接口未返回有效周计划内容')
    }

    result.value = nextResult
    model.value = String(payload?.model || '').trim()
    generatedAt.value = String(payload?.generatedAt || '').trim()
    success('周计划已生成')
  } catch (error) {
    info(error.message || '周计划生成失败')
  } finally {
    await finishProgress()
    loading.value = false
  }
}

watch(
  () => [props.open, defaultsSeed.value],
  ([isOpen]) => {
    if (isOpen) {
      hydrateFromDefaults()
      return
    }

    resetState()
  },
  { immediate: true }
)
</script>

<template>
  <AiFullscreenLoadingOverlay
    :visible="loading"
    title="AI 正在生成周计划"
    description="正在细化本周目标、每日安排和执行节奏，请稍等片刻。"
  />
  <AiToolDialogShell
    :open="open"
    :loading="loading"
    :progress-value="progressValue"
    eyebrow="Weekly Plan"
    title="周计划细化"
    subtitle="把本周目标拆成每天可执行的动作安排，直接复用真实默认值。"
    icon="calendar_month"
    size="2xl"
    @close="emit('close')"
  >
    <div class="grid gap-6 xl:grid-cols-[minmax(0,1fr)_280px]">
      <div class="space-y-6">
        <div class="space-y-4 rounded-[28px] border border-slate-100 bg-white p-5">
          <div class="grid gap-4 md:grid-cols-[minmax(0,1fr)_180px]">
            <label class="space-y-2">
              <span class="ml-1 text-xs font-black uppercase tracking-[0.24em] text-slate-400">主题（可选）</span>
              <input
                v-model="title"
                type="text"
                maxlength="80"
                placeholder="例如：RAG 项目实战"
                class="w-full rounded-[22px] border border-slate-200 bg-slate-50/85 px-4 py-3 text-sm outline-none placeholder:text-slate-300 focus:border-blue-200"
              >
            </label>

            <label class="space-y-2">
              <span class="ml-1 text-xs font-black uppercase tracking-[0.24em] text-slate-400">每日时长</span>
              <input
                v-model.number="dailyMinutes"
                type="number"
                min="30"
                max="360"
                class="w-full rounded-[22px] border border-slate-200 bg-slate-50/85 px-4 py-3 text-sm outline-none focus:border-blue-200"
              >
            </label>
          </div>

          <label class="space-y-2">
            <span class="ml-1 text-xs font-black uppercase tracking-[0.24em] text-slate-400">本周目标</span>
            <textarea
              v-model="goal"
              rows="4"
              maxlength="300"
              placeholder="例如：完成一个最小可展示成果，或者啃完某个核心模块。"
              class="w-full rounded-[24px] border border-slate-200 bg-slate-50/85 px-5 py-4 text-sm leading-7 outline-none placeholder:text-slate-300 focus:border-blue-200"
            ></textarea>
          </label>

          <label class="space-y-2">
            <span class="ml-1 text-xs font-black uppercase tracking-[0.24em] text-slate-400">参考内容（可选）</span>
            <textarea
              v-model="context"
              rows="7"
              maxlength="6000"
              placeholder="补充当前背景、资料链接说明、已有进度或本周约束条件..."
              class="w-full rounded-[24px] border border-slate-200 bg-slate-50/85 px-5 py-4 text-sm leading-7 outline-none placeholder:text-slate-300 focus:border-blue-200"
            ></textarea>
          </label>

          <div class="flex flex-wrap gap-3">
            <button
              type="button"
              class="rounded-full bg-slate-900 px-5 py-3 text-sm font-bold text-white transition hover:-translate-y-0.5 disabled:cursor-not-allowed disabled:opacity-60"
              :disabled="loading"
              @click="runWeeklyPlan"
            >
              {{ loading ? '生成中...' : '生成周计划' }}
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
              <h4 class="mt-2 text-2xl font-black text-slate-900">计划结果</h4>
            </div>

            <div class="flex flex-wrap gap-2 text-xs font-semibold text-slate-400">
              <span v-if="model" class="rounded-full border border-slate-200 bg-slate-50 px-3 py-1">模型：{{ model }}</span>
              <span v-if="generatedAtText" class="rounded-full border border-slate-200 bg-slate-50 px-3 py-1">{{ generatedAtText }}</span>
            </div>
          </div>

          <template v-if="renderedResult">
            <!-- eslint-disable vue/no-v-html -->
            <div
              class="prose prose-slate max-w-none rounded-[28px] bg-slate-50/80 p-6 prose-headings:font-black prose-p:leading-8 prose-li:leading-8"
              v-html="renderedResult"
            ></div>
            <!-- eslint-enable vue/no-v-html -->
          </template>

          <div
            v-else
            class="rounded-[24px] border border-dashed border-slate-200 bg-slate-50/80 px-5 py-6 text-sm leading-7 text-slate-500"
          >
            输入本周目标和上下文后，AI 会拆成更适合每天推进的周计划 Markdown。
          </div>
        </div>
      </div>

      <div class="space-y-4">
        <div class="rounded-[24px] border border-slate-100 bg-slate-50/80 p-4">
          <p class="text-sm font-black text-slate-900">使用建议</p>
          <p class="mt-2 text-sm leading-7 text-slate-500">
            写清楚本周的唯一关键目标，再补充已有资料和时间约束，拆出来的计划会更真实更可执行。
          </p>
        </div>
        <div class="rounded-[24px] border border-slate-100 bg-white p-4">
          <p class="text-sm font-black text-slate-900">默认时长</p>
          <p class="mt-2 text-sm leading-7 text-slate-500">
            当前会优先带入你的真实概览默认值；如果你这周更忙，也可以直接把每日时长改小一点。
          </p>
        </div>
      </div>
    </div>
  </AiToolDialogShell>
</template>
