const markdownImagePattern = /!\[[^\]]*]\([^)]*\)/g
const htmlImagePattern = /<img\b[^>]*>/gi
const emptyHtmlBlockPattern = /<(p|div|figure|section|span)\b[^>]*>\s*<\/\1>/gi

const removeSummaryImages = (source = '') => String(source || '')
  .replace(markdownImagePattern, ' ')
  .replace(htmlImagePattern, ' ')

const normalizeSummaryWhitespace = (source = '') => String(source || '')
  .replace(/\r\n?/g, '\n')
  .replace(/[ \t]+\n/g, '\n')
  .replace(/\n[ \t]+/g, '\n')
  .replace(/[ \t]{2,}/g, ' ')
  .replace(/\n{3,}/g, '\n\n')
  .trim()

const stripMarkup = (source = '') => removeSummaryImages(source)
  .replace(emptyHtmlBlockPattern, ' ')
  .replace(/<[^>]+>/g, ' ')
  .replace(/[#>*`~_-]/g, ' ')
  .replace(/\s+/g, ' ')
  .trim()

export const sanitizeArticleAiSummary = (source = '') => {
  const summary = normalizeSummaryWhitespace(
    removeSummaryImages(source).replace(emptyHtmlBlockPattern, ' ')
  )

  return stripMarkup(summary) ? summary : ''
}

const toComparableText = (source = '') => stripMarkup(source)
  .toLowerCase()
  .replace(/[^\p{L}\p{N}]+/gu, '')

const trimLeadingTitle = (summaryText = '', titleText = '') => {
  if (!summaryText || !titleText) {
    return summaryText
  }

  if (!summaryText.startsWith(titleText)) {
    return summaryText
  }

  const nextValue = summaryText.slice(titleText.length)
  return nextValue || summaryText
}

const resolveCommonPrefixLength = (left = '', right = '') => {
  const limit = Math.min(left.length, right.length)
  let index = 0

  while (index < limit && left[index] === right[index]) {
    index += 1
  }

  return index
}

export const shouldShowArticleAiSummary = ({
  title = '',
  summaryAi = '',
  content = ''
} = {}) => {
  const summaryComparable = toComparableText(sanitizeArticleAiSummary(summaryAi))
  if (!summaryComparable) {
    return false
  }

  const contentComparable = toComparableText(content)
  if (!contentComparable) {
    return true
  }

  if (contentComparable.includes(summaryComparable)) {
    return false
  }

  const titleComparable = toComparableText(title)
  const summaryWithoutTitle = trimLeadingTitle(summaryComparable, titleComparable)

  if (summaryWithoutTitle && contentComparable.includes(summaryWithoutTitle)) {
    return false
  }

  const contentLead = contentComparable.slice(0, Math.min(220, contentComparable.length))
  const summaryLead = summaryWithoutTitle.slice(0, Math.min(120, summaryWithoutTitle.length))
  if (summaryLead.length >= 24 && contentLead.includes(summaryLead)) {
    return false
  }

  const overlapLength = resolveCommonPrefixLength(summaryWithoutTitle, contentComparable)
  const shorterLength = Math.min(summaryWithoutTitle.length, contentComparable.length)
  if (shorterLength >= 40 && overlapLength / shorterLength >= 0.72) {
    return false
  }

  return true
}
