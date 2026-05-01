import { normalizeMediaAssetUrl } from './mediaAssets.js'

export const normalizeArticleImageSrc = (src, options = {}) => {
  return normalizeMediaAssetUrl(src, options)
}

export const normalizeArticleRichTextHtmlImages = (html, options = {}) => {
  const source = String(html || '')
  if (!source.trim()) {
    return source
  }

  return source.replace(
    /(<img\b[^>]*\bsrc\s*=\s*)(?:"([^"]*)"|'([^']*)'|([^\s>]+))/gi,
    (matched, prefix, doubleQuotedSrc, singleQuotedSrc, bareSrc) => {
      const originalSrc = doubleQuotedSrc ?? singleQuotedSrc ?? bareSrc ?? ''
      const normalizedSrc = normalizeArticleImageSrc(originalSrc, options)
      return `${prefix}"${normalizedSrc}"`
    }
  )
}
