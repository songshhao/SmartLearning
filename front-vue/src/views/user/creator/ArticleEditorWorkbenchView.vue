<script setup>
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import DOMPurify from 'dompurify'
import { marked } from 'marked'
import { useToast } from '../../../composables/useToast'
import AiFullscreenLoadingOverlay from '../../../shared/components/AiFullscreenLoadingOverlay.vue'
import {
  createContent,
  getContentDetail,
  runContentAssistant,
  updateContent,
  updateContentSummaryAi
} from '../../../shared/api/content'
import { uploadImageAsset } from '../../../shared/api/upload'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'
import { sanitizeArticleAiSummary } from '../../../utils/articleDetail'
import { extractMarkdownImageUrls, normalizeMediaAssetUrl } from '../../../utils/mediaAssets'
import { normalizeArticleRichTextHtmlImages } from '../../../utils/articleRichText'
import {
  buildTextMetrics,
  createEmptyEditorForm,
  editorActionOptions,
  normalizeOptionValue
} from '../shared/creator-config'

const route = useRoute()
const router = useRouter()
const { success, warning, info, error: toastError } = useToast()

const form = ref(createEmptyEditorForm())
const tagInput = ref('')
const loadingArticle = ref(false)
const savingDraft = ref(false)
const publishing = ref(false)
const currentArticleId = ref(null)

const aiActionLoading = ref('')
const aiResultType = ref('')
const aiResultTitle = ref('')
const aiResultText = ref('')
const aiResultError = ref('')

const editorTextarea = ref(null)
const inlineImageInput = ref(null)
const coverInput = ref(null)
const inlineImageUploading = ref(false)
const coverUploading = ref(false)
const editorDisplayMode = ref('edit')

const articleMetrics = computed(() => buildTextMetrics(form.value.title, form.value.content))
const cleanSummaryAi = computed(() => sanitizeArticleAiSummary(form.value.summaryAi))
const normalizedCoverUrl = computed(() => normalizeMediaAssetUrl(form.value.coverUrl))
const markdownImageUrls = computed(() => extractMarkdownImageUrls(form.value.content))
const publishedPreviewDate = computed(() =>
  new Date().toLocaleDateString('zh-CN', { month: 'numeric', day: 'numeric' })
)

const hasAiResult = computed(() => Boolean(aiResultText.value))
const canApplyToTitle = computed(() => aiResultType.value === 'title' && Boolean(aiResultText.value))
const canApplyToContent = computed(() =>
  ['summary', 'polish'].includes(aiResultType.value) && Boolean(aiResultText.value)
)

const renderMarkdownPreview = (source) => {
  const nextSource = String(source || '').trim()
  const previewMarkdown = nextSource || '## 开始写作\n\n左侧输入 Markdown，右侧实时预览。'
  const rendered = marked.parse(previewMarkdown, { breaks: true, gfm: true })
  const safeHtml = DOMPurify.sanitize(typeof rendered === 'string' ? rendered : String(rendered || ''))
  return normalizeArticleRichTextHtmlImages(safeHtml, { origin: window.location.origin })
}

const markdownPreviewHtml = computed(() => renderMarkdownPreview(form.value.content))

const markdownToolbarActions = [
  {
    key: 'bold',
    label: '加粗',
    icon: 'format_bold',
    run: () => wrapSelection('**', '**', '加粗内容')
  },
  {
    key: 'italic',
    label: '斜体',
    icon: 'format_italic',
    run: () => wrapSelection('*', '*', '斜体内容')
  },
  {
    key: 'underline',
    label: '下划线',
    icon: 'format_underlined',
    run: () => wrapSelection('<u>', '</u>', '下划线内容')
  },
  {
    key: 'strike',
    label: '删除线',
    icon: 'strikethrough_s',
    run: () => wrapSelection('~~', '~~', '删除线内容')
  },
  {
    key: 'heading',
    label: '标题',
    icon: 'title',
    run: () => prefixSelection('# ', '标题')
  },
  {
    key: 'quote',
    label: '引用',
    icon: 'format_quote',
    run: () => prefixSelection('> ', '引用内容')
  },
  {
    key: 'bullet',
    label: '无序列表',
    icon: 'format_list_bulleted',
    run: () => prefixSelection('- ', '列表项')
  },
  {
    key: 'ordered',
    label: '有序列表',
    icon: 'format_list_numbered',
    run: () => numberSelection()
  },
  {
    key: 'inline-code',
    label: '行内代码',
    icon: 'code',
    run: () => wrapSelection('`', '`', 'code')
  },
  {
    key: 'code-block',
    label: '代码块',
    icon: 'terminal',
    run: () => wrapSelection('```\n', '\n```', '代码片段')
  },
  {
    key: 'link',
    label: '链接',
    icon: 'link',
    run: () => wrapSelection('[', '](https://example.com)', '链接文字')
  },
  {
    key: 'divider',
    label: '分隔线',
    icon: 'horizontal_rule',
    run: () => insertAtSelection('\n\n---\n\n')
  }
]

const markdownToolbarGroups = [
  ['bold', 'italic', 'underline', 'strike'],
  ['heading', 'quote'],
  ['bullet', 'ordered'],
  ['inline-code', 'code-block'],
  ['link', 'divider']
]

const findMarkdownToolbarAction = (key) => markdownToolbarActions.find((item) => item.key === key) || null

const commitTag = () => {
  const value = tagInput.value.trim().replace(/^#/, '')
  if (!value) {
    return
  }

  if (!form.value.tags.includes(value)) {
    form.value.tags.push(value)
  }
  tagInput.value = ''
}

const removeTag = (tag) => {
  form.value.tags = form.value.tags.filter((item) => item !== tag)
}

const resetAiResult = () => {
  aiActionLoading.value = ''
  aiResultType.value = ''
  aiResultTitle.value = ''
  aiResultText.value = ''
  aiResultError.value = ''
}

const resetEditor = () => {
  currentArticleId.value = null
  form.value = createEmptyEditorForm()
  tagInput.value = ''
  editorDisplayMode.value = 'edit'
  resetAiResult()
}

const assistantResultTitleMap = {
  summary: '摘要建议',
  title: '标题建议',
  polish: '润色建议'
}

const focusEditor = async (selectionStart, selectionEnd = selectionStart) => {
  await nextTick()
  if (!editorTextarea.value) {
    return
  }

  editorTextarea.value.focus()
  editorTextarea.value.setSelectionRange(selectionStart, selectionEnd)
}

const updateContentWithSelection = (buildInsertedText) => {
  const source = form.value.content || ''
  const start = editorTextarea.value?.selectionStart ?? source.length
  const end = editorTextarea.value?.selectionEnd ?? source.length
  const selected = source.slice(start, end)
  const inserted = buildInsertedText(selected)

  form.value.content = `${source.slice(0, start)}${inserted.text}${source.slice(end)}`
  focusEditor(start + inserted.selectionStart, start + inserted.selectionEnd)
}

const wrapSelection = (before, after = before, placeholder = '内容') => {
  updateContentWithSelection((selected) => {
    const body = selected || placeholder
    return {
      text: `${before}${body}${after}`,
      selectionStart: before.length,
      selectionEnd: before.length + body.length
    }
  })
}

const prefixSelection = (prefix, placeholder = '内容') => {
  updateContentWithSelection((selected) => {
    const body = selected || placeholder
    const lines = body.split('\n')
    const text = lines.map((line) => `${prefix}${line || placeholder}`).join('\n')

    return {
      text,
      selectionStart: prefix.length,
      selectionEnd: text.length
    }
  })
}

const numberSelection = () => {
  updateContentWithSelection((selected) => {
    const body = selected || '列表项'
    const lines = body.split('\n')
    const text = lines.map((line, index) => `${index + 1}. ${line || '列表项'}`).join('\n')

    return {
      text,
      selectionStart: 3,
      selectionEnd: text.length
    }
  })
}

const insertAtSelection = (text) => {
  updateContentWithSelection(() => ({
    text,
    selectionStart: text.length,
    selectionEnd: text.length
  }))
}

const insertMarkdownImage = (imageUrl, alt = '图片') => {
  insertAtSelection(`![${alt}](${imageUrl})\n`)
}

const triggerInlineImageUpload = () => {
  inlineImageInput.value?.click()
}

const triggerCoverUpload = () => {
  coverInput.value?.click()
}

const switchEditorDisplayMode = async (mode) => {
  editorDisplayMode.value = mode
  if (mode === 'edit') {
    await nextTick()
    editorTextarea.value?.focus?.()
  }
}

const handleInlineImageUpload = async (event) => {
  const file = event?.target?.files?.[0]
  if (!file) {
    return
  }

  inlineImageUploading.value = true
  try {
    const payload = await uploadImageAsset(file, 'article')
    const imageUrl = normalizeMediaAssetUrl(payload?.url)
    if (!imageUrl) {
      throw new Error('图片上传成功，但未返回有效地址')
    }

    const alt = file.name.replace(/\.[^.]+$/, '') || '图片'
    insertMarkdownImage(imageUrl, alt)
    success('正文图片已插入 Markdown')
  } catch (error) {
    toastError(error.message || '正文图片上传失败')
  } finally {
    inlineImageUploading.value = false
    if (event?.target) {
      event.target.value = ''
    }
  }
}

const handleCoverUpload = async (event) => {
  const file = event?.target?.files?.[0]
  if (!file) {
    return
  }

  coverUploading.value = true
  try {
    const payload = await uploadImageAsset(file, 'cover')
    const coverUrl = normalizeMediaAssetUrl(payload?.url)
    if (!coverUrl) {
      throw new Error('封面上传成功，但未返回有效地址')
    }

    form.value.coverUrl = coverUrl
    success('封面已上传')
  } catch (error) {
    toastError(error.message || '封面上传失败')
  } finally {
    coverUploading.value = false
    if (event?.target) {
      event.target.value = ''
    }
  }
}

const resolveAssistantResult = (action, response = {}) => {
  const normalizedAction = normalizeOptionValue(action, 'polish')
  const rawText = normalizedAction === 'summary'
    ? normalizeOptionValue(response?.summary, normalizeOptionValue(response?.content))
    : normalizedAction === 'title'
      ? normalizeOptionValue(response?.title)
      : normalizeOptionValue(response?.content, normalizeOptionValue(response?.summary))
  const text = normalizedAction === 'summary'
    ? sanitizeArticleAiSummary(rawText)
    : rawText

  if (!text) {
    throw new Error('AI 暂未返回可用内容，请稍后重试')
  }

  const resultType = ['summary', 'title'].includes(normalizedAction) ? normalizedAction : 'polish'
  return {
    type: resultType,
    title: assistantResultTitleMap[resultType],
    text
  }
}

const runAiAction = async (action) => {
  const normalizedTitle = form.value.title.trim()
  const normalizedContent = form.value.content.trim()

  if (!normalizedTitle && !normalizedContent) {
    warning('请先输入标题或正文内容')
    return
  }

  if (action !== 'title' && !normalizedContent) {
    warning('请先输入正文内容')
    return
  }

  aiActionLoading.value = action
  aiResultError.value = ''

  try {
    const payload = await runContentAssistant({
      title: normalizedTitle,
      content: normalizedContent,
      action
    })

    const result = resolveAssistantResult(action, payload)
    aiResultType.value = result.type
    aiResultTitle.value = result.title
    aiResultText.value = result.text

    if (result.type === 'summary' && result.text) {
      form.value.summaryAi = result.text
      if (currentArticleId.value) {
        try {
          await updateContentSummaryAi(currentArticleId.value, result.text)
        } catch {
          // ignore summary sync failure
        }
      }
    }

    success('AI 建议已生成')
  } catch (error) {
    aiResultType.value = ''
    aiResultTitle.value = ''
    aiResultText.value = ''
    aiResultError.value = error.message || 'AI 请求失败，请稍后重试。'
    info(aiResultError.value)
  } finally {
    aiActionLoading.value = ''
  }
}

const applyAiResultToTitle = () => {
  if (!canApplyToTitle.value) {
    return
  }

  form.value.title = aiResultText.value.trim()
  success('已应用到标题')
}

const applyAiResultToContent = () => {
  if (!canApplyToContent.value) {
    return
  }

  if (aiResultType.value === 'summary') {
    form.value.summaryAi = sanitizeArticleAiSummary(aiResultText.value)
  } else {
    form.value.content = aiResultText.value.trim()
  }

  success('已应用到正文')
}

const copyAiResult = async () => {
  if (!aiResultText.value) {
    warning('当前没有可复制的 AI 结果')
    return
  }

  try {
    await navigator.clipboard.writeText(aiResultText.value)
    success('AI 结果已复制')
  } catch {
    warning('复制失败，请手动复制')
  }
}

const ensureEditorPayload = () => {
  if (!form.value.title.trim()) {
    warning('请先填写文章标题')
    return false
  }

  if (!form.value.content.trim()) {
    warning('请先填写正文内容')
    return false
  }

  return true
}

const buildEditorPayload = (saveAsDraft = false) => ({
  title: form.value.title.trim(),
  content: form.value.content.trim(),
  cover: normalizedCoverUrl.value || undefined,
  coverUrl: normalizedCoverUrl.value || undefined,
  mediaType: 'text',
  contentType: 'article',
  imagesJson: JSON.stringify(markdownImageUrls.value),
  excerpt: articleMetrics.value.summary || cleanSummaryAi.value,
  saveAsDraft,
  tagNames: form.value.tags,
  summaryAi: cleanSummaryAi.value
})

const notifyMySpaceRefresh = () => {
  if (typeof window !== 'undefined') {
    window.dispatchEvent(new Event('my-space-refresh'))
  }
}

const submitEditor = async (saveAsDraft = false) => {
  if (!ensureEditorPayload()) {
    return
  }

  if (saveAsDraft) {
    savingDraft.value = true
  } else {
    publishing.value = true
  }

  try {
    let response = null
    if (currentArticleId.value) {
      response = await updateContent(currentArticleId.value, buildEditorPayload(saveAsDraft))
    } else {
      response = await createContent(buildEditorPayload(saveAsDraft))
      if (response?.id) {
        currentArticleId.value = response.id
        router.replace({
          path: route.path,
          query: {
            ...route.query,
            articleId: response.id
          }
        }).catch(() => {})
      }
    }

    success(saveAsDraft ? '草稿已保存' : '文章已提交发布')
    if (!saveAsDraft) {
      notifyMySpaceRefresh()
      router.push('/me')
    }
  } catch (error) {
    toastError(error.message || '保存失败，请稍后重试')
  } finally {
    savingDraft.value = false
    publishing.value = false
  }
}

const loadArticle = async () => {
  const rawId = String(route.query.articleId || '').trim()
  if (!rawId) {
    resetEditor()
    return
  }

  loadingArticle.value = true
  currentArticleId.value = null
  try {
    const payload = await getContentDetail(rawId)
    if (!payload) {
      throw new Error('文章不存在或暂不可访问')
    }

    currentArticleId.value = payload.id ?? rawId
    editorDisplayMode.value = 'edit'
    form.value = {
      title: String(payload.title || '').trim(),
      content: String(payload.content || '').trim(),
      coverUrl: String(payload.coverUrl || payload.cover || '').trim(),
      summaryAi: sanitizeArticleAiSummary(String(payload.summaryAi || '').trim()),
      tags: Array.isArray(payload.tags) ? payload.tags : []
    }
    success('已载入待编辑文章')
  } catch (error) {
    info(error.message || '文章加载失败，已保留当前本地草稿')
  } finally {
    loadingArticle.value = false
  }
}

watch(() => route.query.articleId, loadArticle)
onMounted(loadArticle)
</script>

<template>
  <section class="mx-auto max-w-[1360px] space-y-5">
    <AiFullscreenLoadingOverlay
      :visible="Boolean(aiActionLoading)"
      title="AI 正在生成创作结果"
      description="正在处理摘要生成、标题优化或内容润色，请稍等片刻。"
    />
    <AppSectionHeading
      eyebrow="Advanced Editor"
      title="创作区"
    >
      <template #actions>
        <RouterLink
          to="/"
          class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600 hover:-translate-y-0.5"
        >
          <AppIcon name="arrow_back" class="text-[18px]" />
          <span>返回社区首页</span>
        </RouterLink>
        <RouterLink
          to="/creator/video"
          class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600 hover:-translate-y-0.5"
        >
          <AppIcon name="play_circle" class="text-[18px]" />
          <span>视频发布</span>
        </RouterLink>
        <RouterLink
          to="/creator/drafts"
          class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-4 py-2 text-sm font-semibold text-white hover:-translate-y-0.5"
        >
          <AppIcon name="save" class="text-[18px]" />
          <span>草稿箱</span>
        </RouterLink>
      </template>
    </AppSectionHeading>

    <div v-if="loadingArticle" class="grid gap-5 xl:grid-cols-[minmax(0,1fr)_360px]">
      <div class="h-[780px] animate-pulse rounded-[32px] bg-slate-100"></div>
      <div class="h-[640px] animate-pulse rounded-[32px] bg-slate-100"></div>
    </div>

    <div v-else class="editor-shell">
      <AppSurfaceCard variant="strong" padding="xl" class="space-y-5">
        <div class="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 pb-4">
          <div class="flex flex-wrap gap-2 text-xs font-semibold text-slate-400">
            <span class="rounded-full border border-slate-200 bg-white px-3 py-1.5">
              {{ articleMetrics.wordCount }} 字
            </span>
            <span class="rounded-full border border-slate-200 bg-white px-3 py-1.5">
              {{ articleMetrics.readingMinutes }} 分钟阅读
            </span>
            <span class="rounded-full border border-slate-200 bg-white px-3 py-1.5">
              {{ markdownImageUrls.length }} 张图片
            </span>
            <span
              v-if="currentArticleId"
              class="rounded-full border border-blue-100 bg-blue-50 px-3 py-1.5 text-blue-700"
            >
              编辑现有文章
            </span>
          </div>

          <span class="rounded-full bg-slate-900 px-3 py-1.5 text-xs font-bold text-white">
            Markdown 工作台
          </span>
        </div>

        <div class="space-y-4">
          <input
            v-model="form.title"
            type="text"
            placeholder="输入文章标题..."
            class="w-full border-none bg-transparent p-0 text-[2.5rem] font-black tracking-tight text-slate-900 outline-none placeholder:text-slate-200 md:text-[3rem]"
          >

          <div class="editor-cover-panel">
            <div class="editor-cover-panel__preview">
              <div v-if="normalizedCoverUrl" class="editor-cover-panel__preview-media">
                <img :src="normalizedCoverUrl" alt="文章封面预览" class="h-full w-full object-cover object-center">
              </div>
              <div v-else class="editor-cover-panel__preview-empty">
                <AppIcon name="image" class="text-[26px] text-slate-400" />
                <p class="text-sm font-bold text-slate-700">暂未设置封面</p>
                <p class="text-xs leading-6 text-slate-400">建议上传横向封面，发布后的展示会更完整。</p>
              </div>
            </div>

            <div class="editor-cover-panel__form">
              <div class="flex flex-wrap items-start justify-between gap-3">
                <div class="space-y-2">
                  <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Cover</p>
                  <h3 class="text-lg font-black text-slate-900">文章封面</h3>
                  <p class="max-w-2xl text-sm leading-7 text-slate-500">
                    这里会直接预览社区发布时使用的封面样式，上传后右侧预览会立即更新。
                  </p>
                </div>
                <div class="flex flex-wrap gap-2">
                  <input
                    ref="coverInput"
                    type="file"
                    accept="image/png,image/jpeg,image/webp"
                    class="hidden"
                    @change="handleCoverUpload"
                  >
                  <button
                    type="button"
                    class="rounded-full border border-slate-200 bg-white px-3.5 py-2 text-xs font-bold text-slate-700 hover:-translate-y-0.5 disabled:opacity-60"
                    :disabled="coverUploading"
                    @click="triggerCoverUpload"
                  >
                    {{ coverUploading ? '上传中...' : '上传封面' }}
                  </button>
                  <button
                    v-if="form.coverUrl"
                    type="button"
                    class="rounded-full border border-slate-200 bg-slate-50 px-3.5 py-2 text-xs font-bold text-slate-500 hover:-translate-y-0.5"
                    @click="form.coverUrl = ''"
                  >
                    移除封面
                  </button>
                </div>
              </div>

              <div class="grid gap-3 sm:grid-cols-2">
                <div class="rounded-[18px] border border-slate-200 bg-slate-50/75 px-4 py-3">
                  <p class="text-[11px] font-black uppercase tracking-[0.22em] text-slate-400">封面建议</p>
                  <p class="mt-2 text-sm leading-7 text-slate-500">
                    推荐 16:9 横图，封面预览与社区首页卡片、详情页顶部展示会更一致。
                  </p>
                </div>
                <div class="rounded-[18px] border border-slate-200 bg-slate-50/75 px-4 py-3">
                  <p class="text-[11px] font-black uppercase tracking-[0.22em] text-slate-400">发布摘要</p>
                  <p class="mt-2 line-clamp-3 text-sm leading-7 text-slate-500">
                    {{ cleanSummaryAi || articleMetrics.summary || '运行“生成摘要”后，这里会自动显示当前文章的发布摘要。' }}
                  </p>
                </div>
              </div>
            </div>
          </div>
        </div>

        <div class="space-y-4">
          <div class="flex flex-wrap items-center justify-between gap-3 rounded-[24px] border border-slate-100 bg-slate-50/80 px-4 py-3">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.24em] text-slate-400">Editor Mode</p>
              <h3 class="mt-1 text-base font-black text-slate-900">正文编辑与发布效果预览</h3>
            </div>
            <div class="editor-display-toggle">
              <button
                type="button"
                class="editor-display-toggle__button"
                :class="editorDisplayMode === 'edit' ? 'editor-display-toggle__button--active' : ''"
                @click="switchEditorDisplayMode('edit')"
              >
                编辑正文
              </button>
              <button
                type="button"
                class="editor-display-toggle__button"
                :class="editorDisplayMode === 'preview' ? 'editor-display-toggle__button--active' : ''"
                @click="switchEditorDisplayMode('preview')"
              >
                实时预览
              </button>
            </div>
          </div>

          <template v-if="editorDisplayMode === 'edit'">
            <div class="editor-toolbar">
              <div class="editor-toolbar__scroll">
                <div
                  v-for="group in markdownToolbarGroups"
                  :key="group.join('-')"
                  class="editor-toolbar__group"
                >
                  <button
                    v-for="actionKey in group"
                    :key="actionKey"
                    type="button"
                    class="editor-toolbar__button"
                    :title="findMarkdownToolbarAction(actionKey)?.label"
                    :aria-label="findMarkdownToolbarAction(actionKey)?.label"
                    @click="findMarkdownToolbarAction(actionKey)?.run()"
                  >
                    <AppIcon :name="findMarkdownToolbarAction(actionKey)?.icon" class="text-[18px]" />
                    <span class="sr-only">{{ findMarkdownToolbarAction(actionKey)?.label }}</span>
                  </button>
                </div>

                <div class="editor-toolbar__group">
                  <input
                    ref="inlineImageInput"
                    type="file"
                    accept="image/png,image/jpeg,image/webp"
                    class="hidden"
                    @change="handleInlineImageUpload"
                  >
                  <button
                    type="button"
                    class="editor-toolbar__button"
                    :title="inlineImageUploading ? '上传图片中' : '插入图片'"
                    :aria-label="inlineImageUploading ? '上传图片中' : '插入图片'"
                    :disabled="inlineImageUploading"
                    @click="triggerInlineImageUpload"
                  >
                    <AppIcon name="image" class="text-[18px]" />
                    <span class="sr-only">{{ inlineImageUploading ? '上传图片中' : '插入图片' }}</span>
                  </button>
                  <button
                    type="button"
                    class="editor-toolbar__button editor-toolbar__button--accent"
                    title="一键排版"
                    aria-label="一键排版"
                    @click="runAiAction('polish')"
                  >
                    <AppIcon name="auto_fix_high" class="text-[18px]" />
                    <span>一键排版</span>
                  </button>
                </div>
              </div>
            </div>

            <textarea
              ref="editorTextarea"
              v-model="form.content"
              rows="20"
              placeholder="在这里继续整理你的文章、脚本或课程提纲，支持 Markdown 语法与图片上传。"
              class="min-h-[560px] w-full rounded-[28px] border border-slate-100 bg-slate-50/70 px-6 py-5 font-mono text-sm leading-8 text-slate-700 outline-none placeholder:text-slate-300 focus:border-blue-200"
            ></textarea>
          </template>

          <div v-else class="editor-live-preview">
            <div class="editor-live-preview__header">
              <div>
                <p class="text-[11px] font-black uppercase tracking-[0.24em] text-slate-400">Preview</p>
                <h3 class="mt-1 text-lg font-black text-slate-900">发布效果预览</h3>
              </div>
              <span class="rounded-full border border-slate-200 bg-white px-3 py-1.5 text-xs font-bold text-slate-500">
                社区文章样式
              </span>
            </div>

            <article class="editor-live-preview__article">
              <header class="space-y-4 border-b border-slate-100 pb-5">
                <div class="flex flex-wrap items-center gap-2 text-xs font-semibold text-slate-400">
                  <span class="rounded-full bg-blue-50 px-3 py-1 text-blue-600">文章</span>
                  <span>预览作者</span>
                  <span>{{ publishedPreviewDate }}</span>
                  <span>{{ articleMetrics.readingMinutes }} 分钟阅读</span>
                </div>
                <h1 class="text-[1.8rem] font-black leading-tight tracking-tight text-slate-900 md:text-[2.25rem]">
                  {{ form.title || '未命名文章标题' }}
                </h1>
                <p class="text-[15px] leading-7 text-slate-500">
                  {{ cleanSummaryAi || articleMetrics.summary || '这里会显示发布后的摘要效果，方便你在正式发布前先检查版式。' }}
                </p>
                <div v-if="form.tags.length" class="flex flex-wrap gap-2">
                  <span
                    v-for="tag in form.tags"
                    :key="tag"
                    class="rounded-full bg-slate-100 px-3 py-1 text-xs font-semibold text-slate-500"
                  >
                    {{ tag }}
                  </span>
                </div>
              </header>

              <div
                v-if="normalizedCoverUrl"
                class="overflow-hidden rounded-[26px] border border-slate-200 bg-slate-50"
              >
                <img :src="normalizedCoverUrl" :alt="form.title || '文章封面'" class="max-h-[360px] w-full object-cover">
              </div>

              <!-- eslint-disable vue/no-v-html -->
              <div
                class="prose prose-slate max-w-none prose-headings:font-black prose-p:leading-8 prose-li:leading-7"
                v-html="markdownPreviewHtml"
              ></div>
              <!-- eslint-enable vue/no-v-html -->
            </article>
          </div>
        </div>

        <div class="space-y-3">
          <div class="flex items-center justify-between">
            <span class="ml-1 text-xs font-black uppercase tracking-[0.24em] text-slate-400">标签</span>
            <span class="text-xs font-semibold text-slate-400">建议 3 - 5 个</span>
          </div>

          <div class="flex flex-wrap gap-2 rounded-[24px] border border-slate-100 bg-slate-50/80 p-4">
            <span
              v-for="tag in form.tags"
              :key="tag"
              class="inline-flex items-center gap-1 rounded-full border border-blue-100 bg-blue-50 px-3 py-1.5 text-xs font-bold text-blue-600"
            >
              <span>{{ tag }}</span>
              <button type="button" class="inline-flex" @click="removeTag(tag)">
                <AppIcon name="close" class="text-[14px]" />
              </button>
            </span>
            <input
              v-model="tagInput"
              type="text"
              placeholder="输入标签回车添加"
              class="min-w-[160px] flex-1 bg-transparent text-sm outline-none placeholder:text-slate-300"
              @keydown.enter.prevent="commitTag"
            >
          </div>
        </div>

        <div class="flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 pt-5">
          <p class="text-xs font-semibold italic text-slate-400">
            当前是高级编辑模式，Markdown 预览、封面上传和 AI 辅助都已经整合到这个页面。
          </p>

          <div class="flex flex-wrap gap-3">
            <button
              type="button"
              class="rounded-full border border-blue-100 bg-blue-50 px-5 py-3 text-sm font-bold text-blue-600 hover:-translate-y-0.5 disabled:opacity-60"
              :disabled="savingDraft"
              @click="submitEditor(true)"
            >
              {{ savingDraft ? '保存中...' : '保存草稿' }}
            </button>
            <button
              type="button"
              class="rounded-full bg-slate-900 px-5 py-3 text-sm font-bold text-white hover:-translate-y-0.5 disabled:opacity-60"
              :disabled="publishing"
              @click="submitEditor(false)"
            >
              {{ publishing ? '发布中...' : '发布文章' }}
            </button>
          </div>
        </div>
      </AppSurfaceCard>

      <AppSurfaceCard variant="strong" padding="lg" class="editor-sidebar">
        <section class="editor-sidebar__section">
          <div class="flex items-start justify-between gap-3">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Assistant Actions</p>
              <h3 class="mt-2 text-xl font-black text-slate-900">AI 指令</h3>
            </div>
            <button
              type="button"
              class="rounded-full border border-slate-200 bg-white px-3 py-1.5 text-xs font-bold text-slate-600 hover:border-blue-100 hover:text-blue-600"
              @click="copyAiResult"
            >
              复制结果
            </button>
          </div>

          <div class="grid gap-2 sm:grid-cols-2 xl:grid-cols-1">
            <button
              v-for="action in editorActionOptions"
              :key="action.value"
              type="button"
              class="editor-ai-action"
              :class="aiActionLoading === action.value ? 'editor-ai-action--active' : ''"
              @click="runAiAction(action.value)"
            >
              <span>{{ action.label }}</span>
              <AppIcon :name="aiActionLoading === action.value ? 'autorenew' : 'auto_awesome'" class="text-[18px]" />
            </button>
          </div>

          <div v-if="aiActionLoading" class="rounded-[20px] bg-slate-50 px-4 py-3 text-sm text-slate-500">
            AI 正在生成 {{ editorActionOptions.find((item) => item.value === aiActionLoading)?.label }}...
          </div>
        </section>

        <section class="editor-sidebar__section">
          <div class="flex items-center justify-between gap-3">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Editor Status</p>
              <h3 class="mt-2 text-xl font-black text-slate-900">内容概览</h3>
            </div>
            <span class="rounded-full bg-slate-100 px-3 py-1.5 text-xs font-bold text-slate-500">
              编辑状态
            </span>
          </div>

          <div class="grid gap-3">
            <div class="rounded-[22px] bg-slate-50/80 px-4 py-4">
              <p class="text-xs font-semibold text-slate-400">发布摘要</p>
              <p class="mt-2 text-sm leading-7 text-slate-500">
                {{ cleanSummaryAi || articleMetrics.summary || '先运行“生成摘要”或继续写正文，这里会自动显示当前摘要。' }}
              </p>
            </div>
            <div class="rounded-[22px] bg-slate-50/80 px-4 py-4">
              <p class="text-xs font-semibold text-slate-400">当前状态</p>
              <p class="mt-2 text-base font-black text-slate-900">
                {{ editorDisplayMode === 'preview' ? '预览发布效果中' : '编辑正文中' }}
              </p>
              <p class="mt-2 text-sm leading-7 text-slate-500">
                可以随时在“编辑正文”和“实时预览”之间切换，检查发布后的排版效果。
              </p>
            </div>
          </div>
        </section>

        <section class="editor-sidebar__section">
          <div>
            <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">AI Result</p>
            <h3 class="mt-2 text-xl font-black text-slate-900">AI 结果面板</h3>
          </div>

          <div
            v-if="aiResultError"
            class="rounded-[20px] border border-amber-100 bg-amber-50 px-4 py-3 text-sm leading-7 text-amber-700"
          >
            {{ aiResultError }}
          </div>

          <template v-if="hasAiResult">
            <div class="rounded-[22px] bg-slate-50/80 px-4 py-4">
              <p class="text-sm font-black text-slate-900">{{ aiResultTitle }}</p>
              <p class="mt-3 whitespace-pre-wrap text-sm leading-7 text-slate-600">{{ aiResultText }}</p>
            </div>

            <div class="flex flex-wrap gap-3">
              <button
                v-if="canApplyToTitle"
                type="button"
                class="rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-bold text-slate-700"
                @click="applyAiResultToTitle"
              >
                应用到标题
              </button>
              <button
                v-if="canApplyToContent"
                type="button"
                class="rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-bold text-slate-700"
                @click="applyAiResultToContent"
              >
                应用到正文
              </button>
            </div>
          </template>

          <div v-else class="rounded-[22px] bg-slate-50/80 px-4 py-4 text-sm leading-7 text-slate-500">
            这里会承接 AI 生成的标题、摘要或润色结果，你可以选择复制，或者直接应用到正文。
          </div>
        </section>
      </AppSurfaceCard>
    </div>
  </section>
</template>

<style scoped>
.editor-shell {
  display: grid;
  gap: 1.25rem;
  align-items: start;
}

.editor-shell input:focus,
.editor-shell input:focus-visible,
.editor-shell textarea:focus,
.editor-shell textarea:focus-visible {
  box-shadow: none !important;
}

.editor-sidebar {
  display: flex;
  flex-direction: column;
  gap: 1rem;
}

.editor-sidebar__section {
  display: flex;
  flex-direction: column;
  gap: 0.875rem;
}

.editor-sidebar__section + .editor-sidebar__section {
  border-top: 1px solid rgba(226, 232, 240, 0.95);
  padding-top: 1rem;
}

.editor-cover-panel {
  display: grid;
  gap: 1rem;
  border: 1px solid rgba(226, 232, 240, 0.95);
  border-radius: 1.75rem;
  background: rgba(248, 250, 252, 0.9);
  padding: 1rem;
}

.editor-cover-panel__preview {
  align-self: start;
  overflow: hidden;
  border: 1px solid rgba(226, 232, 240, 0.95);
  border-radius: 1.375rem;
  background: linear-gradient(135deg, rgba(248, 250, 252, 1), rgba(226, 232, 240, 0.75));
}

.editor-cover-panel__preview-media {
  aspect-ratio: 16 / 9;
}

.editor-cover-panel__preview-empty {
  display: flex;
  min-height: 11.5rem;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 0.5rem;
  padding: 1.25rem;
  text-align: center;
}

.editor-cover-panel__form {
  display: flex;
  flex-direction: column;
  gap: 0.875rem;
}

.editor-display-toggle {
  display: inline-flex;
  align-items: center;
  gap: 0.375rem;
  border: 1px solid rgba(226, 232, 240, 0.95);
  border-radius: 999px;
  background: #ffffff;
  padding: 0.25rem;
}

.editor-display-toggle__button {
  border-radius: 999px;
  padding: 0.625rem 1rem;
  color: #64748b;
  font-size: 0.875rem;
  font-weight: 800;
  transition: background-color 0.18s ease, color 0.18s ease, transform 0.18s ease;
}

.editor-display-toggle__button:hover {
  transform: translateY(-1px);
}

.editor-display-toggle__button--active {
  background: #0f172a;
  color: #ffffff;
}

.editor-toolbar {
  border: 1px solid rgba(226, 232, 240, 0.9);
  border-radius: 1.5rem;
  background: rgba(248, 250, 252, 0.92);
  padding: 0.75rem;
}

.editor-toolbar__scroll {
  display: flex;
  gap: 0.75rem;
  overflow-x: auto;
  padding-bottom: 0.25rem;
  scrollbar-width: thin;
}

.editor-toolbar__scroll::-webkit-scrollbar {
  height: 8px;
}

.editor-toolbar__scroll::-webkit-scrollbar-thumb {
  background: rgba(148, 163, 184, 0.35);
  border-radius: 999px;
}

.editor-toolbar__group {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  gap: 0.375rem;
  border: 1px solid rgba(226, 232, 240, 0.95);
  border-radius: 1rem;
  background: #ffffff;
  padding: 0.375rem;
}

.editor-toolbar__button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 2.125rem;
  height: 2.125rem;
  border: 1px solid transparent;
  border-radius: 0.75rem;
  background: rgba(241, 245, 249, 0.88);
  color: #334155;
  transition: transform 0.18s ease, border-color 0.18s ease, background-color 0.18s ease, color 0.18s ease;
}

.editor-toolbar__button:hover {
  transform: translateY(-1px);
  border-color: rgba(191, 219, 254, 1);
  background: rgba(239, 246, 255, 1);
  color: #2563eb;
}

.editor-toolbar__button:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.editor-toolbar__button--accent {
  width: auto;
  padding: 0 0.875rem;
  gap: 0.375rem;
  border-color: #0f172a;
  background: #0f172a;
  color: #ffffff;
  font-size: 0.8125rem;
  font-weight: 800;
}

.editor-toolbar__button--accent:hover {
  border-color: #2563eb;
  background: #2563eb;
  color: #ffffff;
}

.editor-ai-action {
  display: flex;
  width: 100%;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  border: 1px solid rgba(226, 232, 240, 0.95);
  border-radius: 1.125rem;
  background: #ffffff;
  padding: 0.875rem 1rem;
  color: #334155;
  font-size: 0.875rem;
  font-weight: 800;
  transition: border-color 0.18s ease, background-color 0.18s ease, color 0.18s ease, transform 0.18s ease;
}

.editor-ai-action:hover {
  transform: translateY(-1px);
  border-color: rgba(191, 219, 254, 1);
  color: #2563eb;
}

.editor-ai-action--active {
  border-color: rgba(191, 219, 254, 1);
  background: rgba(239, 246, 255, 0.85);
  color: #2563eb;
}

.editor-live-preview {
  border: 1px solid rgba(226, 232, 240, 0.92);
  border-radius: 1.75rem;
  background: linear-gradient(180deg, rgba(255, 255, 255, 1), rgba(248, 250, 252, 0.92));
  padding: 1rem;
}

.editor-live-preview__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  padding-bottom: 0.875rem;
}

.editor-live-preview__article {
  display: flex;
  flex-direction: column;
  gap: 1.25rem;
  border-radius: 1.5rem;
  background: #ffffff;
  padding: 1.25rem;
}

.editor-live-preview :deep(img) {
  border-radius: 1rem;
}

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
  border: 0;
}

@media (min-width: 1280px) {
  .editor-shell {
    grid-template-columns: minmax(0, 1fr) 360px;
  }

  .editor-cover-panel {
    grid-template-columns: 280px minmax(0, 1fr);
    align-items: start;
  }

  .editor-sidebar {
    position: sticky;
    top: 1rem;
  }
}
</style>
