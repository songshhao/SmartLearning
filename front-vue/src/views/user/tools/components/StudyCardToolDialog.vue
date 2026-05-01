<script setup>
import { computed, ref, watch } from 'vue'
import DOMPurify from 'dompurify'
import MarkdownIt from 'markdown-it'
import { useToast } from '../../../../composables/useToast'
import AiFullscreenLoadingOverlay from '../../../../shared/components/AiFullscreenLoadingOverlay.vue'
import { generateStudyCard } from '../../../../shared/api/productivity'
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
const result = ref('')
const loading = ref(false)
const model = ref('')
const generatedAt = ref('')
const { progressValue, startProgress, finishProgress, resetProgress } = useFakeAiProgress()

const defaultsSeed = computed(() => JSON.stringify({
  studyTitle: String(props.defaults?.studyTitle || '').trim()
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

const resetState = () => {
  title.value = ''
  content.value = ''
  result.value = ''
  loading.value = false
  model.value = ''
  generatedAt.value = ''
  resetProgress()
}

const hydrateFromDefaults = () => {
  resetState()
  title.value = String(props.defaults?.studyTitle || '').trim()
}

const copyResult = async () => {
  if (!result.value.trim()) {
    warning('当前没有可复制的学习卡片')
    return
  }

  try {
    await navigator.clipboard.writeText(result.value)
    success('学习卡片已复制到剪贴板')
  } catch {
    warning('复制失败，请手动复制')
  }
}

const downloadResult = () => {
  if (!result.value.trim()) {
    warning('当前没有可下载的学习卡片')
    return
  }

  const filename = `${(title.value.trim() || '学习卡片').replace(/[\\\\/:*?\"<>|]/g, '-').slice(0, 40)}.md`
  const blob = new Blob([result.value], { type: 'text/markdown;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.click()
  URL.revokeObjectURL(url)
  success('学习卡片 Markdown 已开始下载')
}

const runStudyCard = async () => {
  const normalizedContent = content.value.trim()
  if (!normalizedContent) {
    warning('请先输入学习内容')
    return
  }

  loading.value = true
  startProgress()
  result.value = ''
  model.value = ''
  generatedAt.value = ''

  try {
    const payload = await generateStudyCard({
      title: title.value.trim(),
      content: normalizedContent
    })
    const nextResult = String(payload?.card || payload?.content || '').trim()
    if (!nextResult) {
      throw new Error('接口未返回有效卡片内容')
    }

    result.value = nextResult
    model.value = String(payload?.model || '').trim()
    generatedAt.value = String(payload?.generatedAt || '').trim()
    success('学习卡片已生成')
  } catch (error) {
    info(error.message || '学习卡片生成失败')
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
    title="AI 正在生成学习卡片"
    description="正在整理知识点、重点摘要和复习结构，请稍等片刻。"
  />
  <AiToolDialogShell
    :open="open"
    :loading="loading"
    :progress-value="progressValue"
    eyebrow="Study Card"
    title="学习卡片生成"
    subtitle="把文章、课堂笔记和复盘内容压缩成便于复习的结构化卡片。"
    icon="style"
    size="2xl"
    @close="emit('close')"
  >
    <div class="grid gap-6 xl:grid-cols-[minmax(0,1fr)_280px]">
      <div class="space-y-6">
        <div class="space-y-4 rounded-[28px] border border-slate-100 bg-white p-5">
          <label class="space-y-2">
            <span class="ml-1 text-xs font-black uppercase tracking-[0.24em] text-slate-400">标题（可选）</span>
            <input
              v-model="title"
              type="text"
              maxlength="80"
              placeholder="例如：计算机网络核心知识点"
              class="w-full rounded-[22px] border border-slate-200 bg-slate-50/85 px-4 py-3 text-sm outline-none placeholder:text-slate-300 focus:border-blue-200"
            >
          </label>

          <label class="space-y-2">
            <span class="ml-1 text-xs font-black uppercase tracking-[0.24em] text-slate-400">学习内容</span>
            <textarea
              v-model="content"
              rows="11"
              maxlength="6000"
              placeholder="粘贴文章、课堂笔记、复盘摘要或任意学习资料..."
              class="w-full rounded-[28px] border border-slate-200 bg-slate-50/85 px-5 py-4 text-sm leading-7 outline-none placeholder:text-slate-300 focus:border-blue-200"
            ></textarea>
          </label>

          <div class="flex flex-wrap gap-3">
            <button
              type="button"
              class="rounded-full bg-slate-900 px-5 py-3 text-sm font-bold text-white transition hover:-translate-y-0.5 disabled:cursor-not-allowed disabled:opacity-60"
              :disabled="loading"
              @click="runStudyCard"
            >
              {{ loading ? '生成中...' : '生成学习卡片' }}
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
              <h4 class="mt-2 text-2xl font-black text-slate-900">卡片结果</h4>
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
            贴入内容后点击生成，AI 会整理出更适合复习和回顾的 Markdown 卡片。
          </div>
        </div>
      </div>

      <div class="space-y-4">
        <div class="rounded-[24px] border border-slate-100 bg-slate-50/80 p-4">
          <p class="text-sm font-black text-slate-900">默认标题</p>
          <p class="mt-2 text-sm leading-7 text-slate-500">
            {{ title || '当前概览没有预设标题，你可以直接输入自己的主题。' }}
          </p>
        </div>
        <div class="rounded-[24px] border border-slate-100 bg-white p-4">
          <p class="text-sm font-black text-slate-900">适合输入什么</p>
          <p class="mt-2 text-sm leading-7 text-slate-500">
            课堂笔记、文章摘要、项目复盘、视频脚本提纲都可以，内容越完整，卡片越容易整理得清晰。
          </p>
        </div>
      </div>
    </div>
  </AiToolDialogShell>
</template>
