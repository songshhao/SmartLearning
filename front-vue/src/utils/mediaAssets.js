const ABSOLUTE_URL_PATTERN = /^[a-z][a-z\d+.-]*:/i
const PROTOCOL_RELATIVE_URL_PATTERN = /^\/\//
const ROOT_UPLOAD_PATTERN = /^\/+(uploads\/.*)$/i
const API_UPLOAD_PATTERN = /^\/?api\/+(uploads\/.*)$/i
const RELATIVE_UPLOAD_PATTERN = /^(?:\.{1,2}\/)+(uploads\/.*)$/i

const normalizeOrigin = (origin) => {
  const value = String(
    origin ||
      (typeof window !== 'undefined' && window.location ? window.location.origin : 'http://localhost')
  ).trim()

  return value ? value.replace(/\/+$/, '') : 'http://localhost'
}

export const normalizeMediaAssetUrl = (src, options = {}) => {
  const value = String(src || '').trim()
  if (!value) {
    return ''
  }

  if (
    PROTOCOL_RELATIVE_URL_PATTERN.test(value) ||
    ABSOLUTE_URL_PATTERN.test(value) ||
    value.startsWith('#')
  ) {
    return value
  }

  const rootUploadMatch = value.match(ROOT_UPLOAD_PATTERN)
  if (rootUploadMatch) {
    return `/${rootUploadMatch[1]}`
  }

  const apiUploadMatch = value.match(API_UPLOAD_PATTERN)
  if (apiUploadMatch) {
    return `/${apiUploadMatch[1]}`
  }

  if (/^uploads\//i.test(value)) {
    return `/${value.replace(/^\/+/, '')}`
  }

  const relativeUploadMatch = value.match(RELATIVE_UPLOAD_PATTERN)
  if (relativeUploadMatch) {
    return `/${relativeUploadMatch[1]}`
  }

  if (value.startsWith('/')) {
    return value
  }

  try {
    const baseOrigin = normalizeOrigin(options.origin)
    const url = new URL(value, `${baseOrigin}/`)

    if (url.origin === baseOrigin) {
      return `${url.pathname}${url.search}${url.hash}`
    }

    return url.toString()
  } catch {
    return value
  }
}

export const normalizeMediaAssetUrls = (items = [], options = {}) => {
  if (!Array.isArray(items)) {
    return []
  }

  return [...new Set(items.map((item) => normalizeMediaAssetUrl(item, options)).filter(Boolean))]
}

export const extractMarkdownImageUrls = (markdown = '', options = {}) => {
  const source = String(markdown || '')
  if (!source.trim()) {
    return []
  }

  const matches = []
  const pattern = /!\[[^\]]*]\((<[^>]+>|[^)\s]+)(?:\s+"[^"]*")?\)/g

  for (const match of source.matchAll(pattern)) {
    const rawUrl = String(match[1] || '')
      .replace(/^<|>$/g, '')
      .trim()

    if (rawUrl) {
      matches.push(rawUrl)
    }
  }

  return normalizeMediaAssetUrls(matches, options)
}
