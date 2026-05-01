const normalizeText = (value = '') => String(value ?? '').trim()

const stripMarkdown = (value = '') => normalizeText(value).replace(/[#>*`-]/g, ' ')

export const creatorActionOptions = [
  { value: 'polish', label: '润色优化' },
  { value: 'summary', label: '自动摘要' },
  { value: 'logic', label: '逻辑检查' },
  { value: 'title', label: '标题优化' }
]

export const editorActionOptions = [
  { value: 'summary', label: '生成摘要' },
  { value: 'title', label: '标题优化' },
  { value: 'polish', label: '润色内容' }
]

export const visibilityOptions = [
  { value: 'public', label: '公开可见', note: '所有人均可查看' },
  { value: 'followers_only', label: '仅粉丝可见', note: '更适合私域运营' }
]

export const createEmptyAiArticleForm = () => ({
  sessionTitle: '',
  draftTitle: '',
  draftContent: '',
  action: 'polish'
})

export const createEmptyEditorForm = () => ({
  title: '',
  content: '',
  coverUrl: '',
  summaryAi: '',
  tags: []
})

export const createEmptyVideoPublishForm = () => ({
  title: '',
  description: '',
  mediaUrl: '',
  coverUrl: '',
  visibility: 'public',
  tags: []
})

export const createEmptyEmotionForm = () => ({
  title: '',
  content: ''
})

export const estimateTextUnits = (text = '') => normalizeText(text).replace(/\s+/g, '').length

export const estimateReadingMinutes = (value = '') => {
  const wordCount = typeof value === 'number' ? value : estimateTextUnits(value)
  return Math.max(1, Math.ceil(wordCount / 260))
}

export const buildShortSummary = (title = '', content = '', limit = 88, emptyText = '') => {
  const source = stripMarkdown(content) || normalizeText(title)
  if (!source) {
    return emptyText
  }
  return source.length > limit ? `${source.slice(0, limit)}...` : source
}

export const buildTextMetrics = (title = '', content = '', limit = 110) => {
  const merged = `${normalizeText(title)} ${normalizeText(content)}`.trim()
  const wordCount = estimateTextUnits(merged)
  return {
    wordCount,
    readingMinutes: estimateReadingMinutes(wordCount),
    summary: buildShortSummary(title, content, limit, '')
  }
}

export const resolveCreatorActionLabel = (value = '') => {
  const matched = creatorActionOptions.find((item) => item.value === value)
  return matched?.label || '润色优化'
}

export const normalizeOptionValue = (value = '', fallback = '') => {
  const normalized = normalizeText(value)
  return normalized || fallback
}
