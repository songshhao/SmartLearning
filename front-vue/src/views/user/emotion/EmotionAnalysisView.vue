<script setup>
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { useToast } from '../../../composables/useToast'
import { analyzeEmotion, getMyEmotionRecords } from '../../../shared/api/emotion'
import AiFullscreenLoadingOverlay from '../../../shared/components/AiFullscreenLoadingOverlay.vue'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'
import {
  createEmptyEmotionForm,
  normalizeOptionValue
} from '../shared/creator-config'

const route = useRoute()
const { success, warning, info } = useToast()

const form = ref(createEmptyEmotionForm())
const analyzing = ref(false)
const analysis = ref(null)
const analysisError = ref('')

const createEmptyAnalysis = () => ({
  dominantEmotion: '未分析',
  positiveScore: 0,
  negativeScore: 0,
  confidenceScore: 0,
  emotionTags: [],
  suggestions: [],
  tone: 'slate',
  icon: 'psychology',
  createdAtLabel: ''
})

const currentAnalysis = computed(() => analysis.value || createEmptyAnalysis())
const hasAnalysis = computed(
  () => Boolean(analysis.value && (
    currentAnalysis.value.dominantEmotion !== '未分析'
    || currentAnalysis.value.emotionTags.length
    || currentAnalysis.value.suggestions.length
    || currentAnalysis.value.positiveScore
    || currentAnalysis.value.negativeScore
  ))
)

const editorStats = computed(() => {
  const wordCount = String(form.value.content || '').replace(/\s+/g, '').length
  return {
    wordCount,
    readingTime: Math.max(1, Math.ceil(wordCount / 260))
  }
})

const progressStyle = computed(() => ({ width: `${currentAnalysis.value.positiveScore || 0}%` }))
const negativeStyle = computed(() => ({ width: `${currentAnalysis.value.negativeScore || 0}%` }))

const toneClass = (tone) => {
  const toneMap = {
    blue: 'border-blue-100 bg-blue-50/70 text-blue-700',
    orange: 'border-orange-100 bg-orange-50/70 text-orange-700',
    slate: 'border-slate-200 bg-slate-50 text-slate-600',
    green: 'border-emerald-100 bg-emerald-50/70 text-emerald-700'
  }

  return toneMap[tone] || toneMap.blue
}

const normalizeTextValue = (value) => String(value || '').trim()

const buildExcerptPreview = (content) => {
  const text = normalizeTextValue(content)
  if (text.length <= 96) {
    return text
  }
  return `${text.slice(0, 96)}...`
}

const normalizeEmotionPayload = (payload = {}) => {
  const emotionTags = Array.isArray(payload.emotionTags)
    ? payload.emotionTags.map((item) => normalizeOptionValue(item)).filter(Boolean)
    : []
  const suggestions = Array.isArray(payload.suggestions)
    ? payload.suggestions.map((item) => normalizeOptionValue(item)).filter(Boolean)
    : []
  return {
    ...createEmptyAnalysis(),
    ...payload,
    title: normalizeOptionValue(payload.title, form.value.title),
    excerpt: normalizeOptionValue(payload.excerpt),
    emotionLabel: normalizeOptionValue(payload.emotionLabel, payload.dominantEmotion),
    dominantEmotion: normalizeOptionValue(payload.dominantEmotion, payload.emotionLabel || '未分析'),
    positiveScore: Number(payload.positiveScore || 0) || 0,
    negativeScore: Number(payload.negativeScore || 0) || 0,
    confidenceScore: Number(payload.confidenceScore || 0) || 0,
    emotionTags,
    suggestions,
    icon: normalizeOptionValue(payload.icon, 'psychology'),
    tone: normalizeOptionValue(payload.tone, 'slate'),
    createdAtLabel: normalizeOptionValue(payload.createdAtLabel)
  }
}

const findRecoveredRecord = async () => {
  const title = normalizeTextValue(form.value.title)
  const content = normalizeTextValue(form.value.content)
  const excerpt = buildExcerptPreview(content)
  if (!title || !content) {
    return null
  }

  try {
    const payload = await getMyEmotionRecords()
    const records = Array.isArray(payload) ? payload : []
    return records.find((item) => (
      normalizeTextValue(item?.title) === title
      && normalizeTextValue(item?.excerpt) === excerpt
    )) || null
  } catch {
    return null
  }
}

const applyRouteSeed = () => {
  const nextTitle = String(route.query.title || '').trim()
  const nextContent = String(route.query.content || '').trim()
  const nextEmotionLabel = String(route.query.emotionLabel || '').trim()
  const nextEmotionTags = String(route.query.emotionTags || '')
    .split('|')
    .map((item) => item.trim())
    .filter(Boolean)

  if (!nextTitle && !nextContent && !nextEmotionLabel && !nextEmotionTags.length) {
    return
  }

  if (!nextTitle) {
    form.value = {
      title: '',
      content: nextContent
    }
  } else {
    form.value = {
      title: nextTitle,
      content: nextContent
    }
  }
  analysisError.value = ''
  if (nextEmotionLabel || nextEmotionTags.length) {
    analysis.value = normalizeEmotionPayload({
      title: nextTitle,
      content: nextContent,
      excerpt: nextContent,
      emotionLabel: nextEmotionLabel,
      dominantEmotion: nextEmotionLabel,
      positiveScore: Number(route.query.positiveScore || 0) || 0,
      negativeScore: Number(route.query.negativeScore || 0) || 0,
      confidenceScore: Number(route.query.confidenceScore || 0) || 0,
      emotionTags: nextEmotionTags,
      suggestions: [],
      tone: String(route.query.tone || '').trim(),
      icon: String(route.query.icon || '').trim(),
      createdAtLabel: String(route.query.createdAtLabel || '').trim()
    })
  } else {
    analysis.value = null
  }
}

const runAnalysis = async () => {
  if (!form.value.title.trim()) {
    warning('请先填写分析标题')
    return
  }
  if (!form.value.content.trim()) {
    warning('请先填写待分析内容')
    return
  }

  analyzing.value = true
  analysisError.value = ''
  try {
    const payload = await analyzeEmotion({
      title: form.value.title,
      content: form.value.content,
      sourceType: 'article'
    })
    analysis.value = normalizeEmotionPayload(payload)
    success('情绪画像已生成，并写入你的情绪档案')
  } catch (error) {
    const recoveredRecord = await findRecoveredRecord()
    if (recoveredRecord) {
      analysis.value = normalizeEmotionPayload(recoveredRecord)
      analysisError.value = ''
      success('这次分析请求虽然超时了，但结果已经生成并恢复到页面。')
    } else {
      analysis.value = null
      analysisError.value = error.message || '情绪分析失败，请稍后重试'
      info(analysisError.value)
    }
  } finally {
    analyzing.value = false
  }
}

watch(
  () => route.fullPath,
  () => {
    applyRouteSeed()
  },
  { immediate: true }
)
</script>

<template>
  <section class="mx-auto max-w-[1440px] space-y-6">
    <AiFullscreenLoadingOverlay
      :visible="analyzing"
      title="AI 正在分析情绪"
      description="系统正在结合标题与正文生成情绪画像，请稍等片刻。"
    />
    <AppSectionHeading
      eyebrow="Emotion Analyze"
      title="情绪分析工作台"
      description="保留 new-front 的编辑器 + 右侧情绪画像结构，支持把正文直接送入新接口并生成记录。"
    >
      <template #actions>
        <RouterLink
          to="/emotion/journal"
          class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600 hover:-translate-y-0.5"
        >
          <AppIcon name="calendar_month" class="text-[18px]" />
          <span>查看情绪档案</span>
        </RouterLink>
        <button
          type="button"
          class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-4 py-2 text-sm font-semibold text-white hover:-translate-y-0.5 disabled:opacity-60"
          :disabled="analyzing"
          @click="runAnalysis"
        >
          <AppIcon name="analytics" class="text-[18px]" />
          <span>{{ analyzing ? '分析中...' : '开始分析' }}</span>
        </button>
      </template>
    </AppSectionHeading>

    <div class="grid gap-6 xl:grid-cols-[minmax(0,1fr)_320px]">
      <AppSurfaceCard variant="strong" padding="xl" class="space-y-6">
        <div class="flex flex-wrap items-center justify-between gap-4 border-b border-slate-100 pb-5">
          <div class="flex items-center gap-3 rounded-full bg-slate-100 px-4 py-2 text-sm font-semibold text-slate-500">
            <AppIcon name="psychology" class="text-[18px]" />
            <span>AI 情绪分析工作台</span>
          </div>
          <p class="text-xs font-semibold text-slate-400">
            {{ editorStats.wordCount }} 字 · {{ editorStats.readingTime }} 分钟阅读
          </p>
        </div>

        <input
          v-model="form.title"
          type="text"
          placeholder="输入分析标题..."
          class="w-full border-none bg-transparent p-0 text-4xl font-black tracking-tight text-slate-900 outline-none placeholder:text-slate-200"
        >

        <textarea
          v-model="form.content"
          rows="18"
          placeholder="把文章正文、情绪随笔或一段复盘记录直接贴进这里，AI 会给出正负向比例、主要情绪标签与建议。"
          class="min-h-[520px] w-full rounded-[28px] border border-slate-100 bg-slate-50/70 px-6 py-5 text-sm leading-8 text-slate-700 outline-none placeholder:text-slate-300 focus:border-blue-200"
        ></textarea>

        <div class="grid gap-4 md:grid-cols-3">
          <div class="rounded-[24px] bg-slate-50 p-4">
            <p class="text-[11px] font-black uppercase tracking-[0.24em] text-slate-400">字数</p>
            <p class="mt-2 text-2xl font-black text-slate-900">{{ editorStats.wordCount }}</p>
          </div>
          <div class="rounded-[24px] bg-slate-50 p-4">
            <p class="text-[11px] font-black uppercase tracking-[0.24em] text-slate-400">阅读时长</p>
            <p class="mt-2 text-2xl font-black text-blue-600">{{ editorStats.readingTime }}m</p>
          </div>
          <div class="rounded-[24px] bg-slate-50 p-4">
            <p class="text-[11px] font-black uppercase tracking-[0.24em] text-slate-400">当前主情绪</p>
            <p class="mt-2 text-2xl font-black text-cyan-600">{{ currentAnalysis.dominantEmotion }}</p>
          </div>
        </div>
      </AppSurfaceCard>

      <div class="space-y-6">
        <AppSurfaceCard variant="strong" padding="lg" class="space-y-5">
          <div class="flex items-center justify-between">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Emotion Profile</p>
              <h3 class="mt-2 text-xl font-black text-slate-900">内容情绪画像</h3>
            </div>
            <AppIcon name="analytics" class="text-blue-600" />
          </div>

          <div v-if="hasAnalysis" class="space-y-5">
            <div class="space-y-2">
              <div class="flex items-center justify-between text-xs font-black">
                <span class="text-blue-600">积极 {{ currentAnalysis.positiveScore }}%</span>
                <span class="text-slate-400">消极 {{ currentAnalysis.negativeScore }}%</span>
              </div>
              <div class="flex h-2 overflow-hidden rounded-full bg-slate-100">
                <div class="bg-blue-600" :style="progressStyle"></div>
                <div class="bg-slate-300" :style="negativeStyle"></div>
              </div>
            </div>

            <div class="flex flex-wrap gap-2">
              <span
                v-for="tag in currentAnalysis.emotionTags"
                :key="tag"
                class="rounded-full border px-3 py-1.5 text-xs font-bold"
                :class="toneClass(currentAnalysis.tone)"
              >
                {{ tag }}
              </span>
            </div>
          </div>
          <div
            v-else
            class="rounded-[24px] border border-dashed border-slate-200 bg-slate-50/80 px-4 py-4 text-sm leading-7 text-slate-500"
          >
            这里会展示后端返回的真实情绪画像结果。先输入标题与正文，再点击“开始分析”生成记录。
          </div>
        </AppSurfaceCard>

        <AppSurfaceCard variant="muted" padding="lg" class="space-y-4">
          <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Advice</p>
          <div
            v-if="analysisError"
            class="rounded-[22px] border border-amber-100 bg-amber-50 px-4 py-3 text-sm leading-7 text-amber-700"
          >
            {{ analysisError }}
          </div>
          <div
            v-for="suggestion in currentAnalysis.suggestions"
            v-else-if="hasAnalysis"
            :key="suggestion"
            class="rounded-[22px] border border-slate-100 bg-white px-4 py-3 text-sm leading-7 text-slate-600"
          >
            {{ suggestion }}
          </div>
          <div
            v-else
            class="rounded-[22px] border border-dashed border-slate-200 bg-white px-4 py-3 text-sm leading-7 text-slate-500"
          >
            分析完成后，这里会展示后端生成的情绪建议与复盘提示。
          </div>
        </AppSurfaceCard>

        <AppSurfaceCard variant="ghost" padding="lg" class="space-y-3">
          <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Archive</p>
          <p class="text-sm leading-7 text-slate-500">
            每次分析都会写入情绪档案，后续会在情绪趋势图和日历热力图中展示你的状态变化轨迹。
          </p>
          <RouterLink
            to="/emotion/journal"
            class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-4 py-2.5 text-sm font-bold text-white hover:-translate-y-0.5"
          >
            <span>进入情绪档案</span>
            <AppIcon name="arrow_forward" class="text-[18px]" />
          </RouterLink>
        </AppSurfaceCard>
      </div>
    </div>
  </section>
</template>
