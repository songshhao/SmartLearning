<script setup>
import { computed, ref, watch } from 'vue'
import DOMPurify from 'dompurify'
import MarkdownIt from 'markdown-it'
import { useToast } from '../../../../composables/useToast'
import AiFullscreenLoadingOverlay from '../../../../shared/components/AiFullscreenLoadingOverlay.vue'
import { generateQuizBuilder } from '../../../../shared/api/productivity'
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
const content = ref('')
const questionCount = ref(5)
const result = ref('')
const loading = ref(false)
const model = ref('')
const generatedAt = ref('')
const { progressValue, startProgress, finishProgress, resetProgress } = useFakeAiProgress()

const defaultsSeed = computed(() => JSON.stringify({
  quizTitle: String(props.defaults?.quizTitle || '').trim(),
  questionCount: Number(props.defaults?.questionCount || props.defaults?.quizQuestionCount || 5)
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

const normalizeQuestionCount = (value) => {
  const numericValue = Number(value || 0)
  if (!Number.isFinite(numericValue)) {
    return 5
  }

  return Math.min(10, Math.max(3, Math.round(numericValue)))
}

const resetState = () => {
  title.value = ''
  content.value = ''
  questionCount.value = 5
  result.value = ''
  loading.value = false
  model.value = ''
  generatedAt.value = ''
  resetProgress()
}

const hydrateFromDefaults = () => {
  resetState()
  title.value = String(props.defaults?.quizTitle || '').trim()
  questionCount.value = normalizeQuestionCount(props.defaults?.questionCount || props.defaults?.quizQuestionCount || 5)
}

const copyResult = async () => {
  if (!result.value.trim()) {
    warning('当前没有可复制的题目内容')
    return
  }

  try {
    await navigator.clipboard.writeText(result.value)
    success('题目内容已复制到剪贴板')
  } catch {
    warning('复制失败，请手动复制')
  }
}

const downloadResult = () => {
  if (!result.value.trim()) {
    warning('当前没有可下载的题目内容')
    return
  }

  const filename = `${(title.value.trim() || '练习题').replace(/[\\\\/:*?\"<>|]/g, '-').slice(0, 40)}.md`
  const blob = new Blob([result.value], { type: 'text/markdown;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.click()
  URL.revokeObjectURL(url)
  success('练习题 Markdown 已开始下载')
}

const runQuizBuilder = async () => {
  const normalizedContent = content.value.trim()
  if (!normalizedContent) {
    warning('请先输入用于出题的内容')
    return
  }

  loading.value = true
  startProgress()
  result.value = ''
  model.value = ''
  generatedAt.value = ''

  try {
    const payload = await generateQuizBuilder({
      title: title.value.trim(),
      content: normalizedContent,
      questionCount: normalizeQuestionCount(questionCount.value)
    })
    const nextResult = String(payload?.quiz || payload?.content || '').trim()
    if (!nextResult) {
      throw new Error('接口未返回有效题目内容')
    }

    result.value = nextResult
    model.value = String(payload?.model || '').trim()
    generatedAt.value = String(payload?.generatedAt || '').trim()
    success('练习题已生成')
  } catch (error) {
    info(error.message || '练习题生成失败')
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
    title="AI 正在生成练习题"
    description="正在根据你的内容组织题目与训练点，请稍等片刻。"
  />
  <AiToolDialogShell
    :open="open"
    :loading="loading"
    :progress-value="progressValue"
    eyebrow="Quiz Builder"
    title="一键出题"
    subtitle="用真实内容生成练习题，适合课后训练、打卡和小组共学。"
    icon="quiz"
    size="2xl"
    @close="emit('close')"
  >
    <div class="grid gap-6 xl:grid-cols-[minmax(0,1fr)_280px]">
      <div class="space-y-6">
        <div class="space-y-4 rounded-[28px] border border-slate-100 bg-white p-5">
          <div class="grid gap-4 md:grid-cols-[minmax(0,1fr)_160px]">
            <label class="space-y-2">
              <span class="ml-1 text-xs font-black uppercase tracking-[0.24em] text-slate-400">标题（可选）</span>
              <input
                v-model="title"
                type="text"
                maxlength="80"
                placeholder="例如：RAG 工作流基础"
                class="w-full rounded-[22px] border border-slate-200 bg-slate-50/85 px-4 py-3 text-sm outline-none placeholder:text-slate-300 focus:border-blue-200"
              >
            </label>

            <label class="space-y-2">
              <span class="ml-1 text-xs font-black uppercase tracking-[0.24em] text-slate-400">题目数量</span>
              <input
                v-model.number="questionCount"
                type="number"
                min="3"
                max="10"
                class="w-full rounded-[22px] border border-slate-200 bg-slate-50/85 px-4 py-3 text-sm outline-none focus:border-blue-200"
              >
            </label>
          </div>

          <label class="space-y-2">
            <span class="ml-1 text-xs font-black uppercase tracking-[0.24em] text-slate-400">用于出题的内容</span>
            <textarea
              v-model="content"
              rows="11"
              maxlength="6000"
              placeholder="粘贴课程内容、文章摘要、项目说明或整理后的笔记..."
              class="w-full rounded-[28px] border border-slate-200 bg-slate-50/85 px-5 py-4 text-sm leading-7 outline-none placeholder:text-slate-300 focus:border-blue-200"
            ></textarea>
          </label>

          <div class="flex flex-wrap gap-3">
            <button
              type="button"
              class="rounded-full bg-slate-900 px-5 py-3 text-sm font-bold text-white transition hover:-translate-y-0.5 disabled:cursor-not-allowed disabled:opacity-60"
              :disabled="loading"
              @click="runQuizBuilder"
            >
              {{ loading ? '生成中...' : '生成练习题' }}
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
              <h4 class="mt-2 text-2xl font-black text-slate-900">题目结果</h4>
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
            粘贴原始内容并选择题目数量后，AI 会生成可直接用于训练的 Markdown 题目。
          </div>
        </div>
      </div>

      <div class="space-y-4">
        <div class="rounded-[24px] border border-slate-100 bg-slate-50/80 p-4">
          <p class="text-sm font-black text-slate-900">题量建议</p>
          <p class="mt-2 text-sm leading-7 text-slate-500">
            3 到 5 题适合快速复盘，6 到 10 题更适合小组讨论或集中训练。
          </p>
        </div>
        <div class="rounded-[24px] border border-slate-100 bg-white p-4">
          <p class="text-sm font-black text-slate-900">更容易出好题的输入</p>
          <p class="mt-2 text-sm leading-7 text-slate-500">
            内容里最好有概念、步骤、案例或结论，AI 更容易生成层次清楚、覆盖面合理的题目。
          </p>
        </div>
      </div>
    </div>
  </AiToolDialogShell>
</template>
