<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { useToast } from '../../../composables/useToast'
import { createContent, getContentDetail, getMyContentList, updateContent } from '../../../shared/api/content'
import AppIcon from '../../../shared/components/AppIcon.vue'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'
import { uploadCoverImage, uploadVideoAsset } from '../../../shared/api/upload'
import { normalizeMediaAssetUrl } from '../../../utils/mediaAssets'
import {
  createEmptyVideoPublishForm,
  visibilityOptions
} from '../shared/creator-config'

const MAX_VIDEO_SIZE_MB = 512
const MAX_VIDEO_SIZE_BYTES = MAX_VIDEO_SIZE_MB * 1024 * 1024
const SUPPORTED_VIDEO_MIME_TYPES = new Set([
  'video/mp4',
  'video/webm',
  'video/ogg',
  'video/quicktime',
  'video/x-matroska',
  'application/octet-stream'
])
const SUPPORTED_VIDEO_EXTENSIONS = new Set(['mp4', 'webm', 'ogg', 'mov', 'mkv'])

const route = useRoute()
const router = useRouter()
const { success, warning, info, error: toastError } = useToast()

const form = ref(createEmptyVideoPublishForm())
const publishing = ref(false)
const savingDraft = ref(false)
const videoUploading = ref(false)
const coverUploading = ref(false)
const loadingCurrentVideo = ref(false)
const currentVideoId = ref(null)
const tagInput = ref('')
const loadingRecentVideos = ref(true)
const recentVideos = ref([])
const videoInput = ref(null)
const coverInput = ref(null)
const previewVideoElement = ref(null)
const previewPosterUrl = ref('')
const previewObjectUrl = ref('')
const videoCompatibilityHint = ref('')
const videoCompatibilityTone = ref('slate')
const previewDecodeFailed = ref(false)

const normalizedMediaUrl = computed(() => normalizeMediaAssetUrl(form.value.mediaUrl))
const normalizedCoverUrl = computed(() => normalizeMediaAssetUrl(form.value.coverUrl))
const resolvedPreviewVideoSrc = computed(() => previewObjectUrl.value || normalizedMediaUrl.value || '')
const hasVideoPreview = computed(() => Boolean(resolvedPreviewVideoSrc.value))
const currentVisibilityLabel = computed(() => {
  return visibilityOptions.find((item) => item.value === form.value.visibility)?.label || '公开可见'
})

const previewCardClass = computed(() => {
  return form.value.visibility === 'followers_only'
    ? 'from-violet-700 via-fuchsia-500 to-slate-950'
    : 'from-sky-700 via-cyan-500 to-slate-950'
})

const videoPreviewBadge = computed(() => {
  if (videoUploading.value) {
    return '上传中'
  }
  if (previewObjectUrl.value && !normalizedMediaUrl.value) {
    return '已选择本地视频'
  }
  if (hasVideoPreview.value) {
    return '已上传本地视频'
  }
  return '等待上传'
})

const resolvedPreviewPoster = computed(() => normalizedCoverUrl.value || previewPosterUrl.value || '')
const videoCompatibilityHintClass = computed(() => (
  videoCompatibilityTone.value === 'amber'
    ? 'border-amber-200 bg-amber-50 text-amber-700'
    : videoCompatibilityTone.value === 'sky'
      ? 'border-sky-200 bg-sky-50 text-sky-700'
      : 'border-slate-200 bg-slate-50 text-slate-600'
))

const publishHelperText = computed(() => {
  if (videoUploading.value) {
    return '正在上传视频，成功后会直接绑定到当前发布内容。'
  }
  if (previewObjectUrl.value && !normalizedMediaUrl.value) {
    return '当前正在使用你刚选择的本地视频做预览。如果上传失败，请重新上传或先转成 H.264/AAC 的 MP4。'
  }
  if (hasVideoPreview.value) {
    return `当前已接入真实视频资源，发布时会直接提交这条视频地址。建议优先使用 MP4(H.264/AAC) 或 WebM，兼容性更稳定。`
  }
  return `请选择本地 MP4 / WebM / OGG / MOV / MKV 视频文件上传，单个文件不超过 ${MAX_VIDEO_SIZE_MB}MB。`
})

const coverHelperText = computed(() => {
  if (coverUploading.value) {
    return '封面图片上传中，上传成功后会直接作为视频封面使用。'
  }
  if (normalizedCoverUrl.value) {
    return '已设置独立封面，社区展示时会优先使用这张本地图片。'
  }
  if (hasVideoPreview.value) {
    return '暂未单独设置封面时，前台会优先展示视频首帧或平台生成预览。'
  }
  return '建议上传一张本地 16:9 封面图，列表页和详情页展示会更完整。'
})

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

const normalizeVideoItem = (payload = {}) => ({
  id: payload.id ?? null,
  title: String(payload.title || '').trim(),
  excerpt: String(payload.excerpt || payload.content || '').trim(),
  mediaUrl: normalizeMediaAssetUrl(payload.mediaUrl || payload.videoUrl || ''),
  coverUrl: normalizeMediaAssetUrl(payload.coverUrl || payload.cover || ''),
  visibility: String(payload.visibility || 'public').trim() || 'public',
  tags: Array.isArray(payload.tags) ? payload.tags : [],
  publishStatus: String(payload.publishStatus || '').trim(),
  mediaType: String(payload.mediaType || '').trim(),
  contentType: String(payload.contentType || '').trim()
})

const resetVideoForm = () => {
  currentVideoId.value = null
  revokePreviewObjectUrl()
  resetPreviewPoster()
  form.value = createEmptyVideoPublishForm()
  tagInput.value = ''
  previewDecodeFailed.value = false
  videoCompatibilityHint.value = ''
  videoCompatibilityTone.value = 'slate'
}

const setVideoCompatibilityHint = (message = '', tone = 'slate') => {
  videoCompatibilityHint.value = String(message || '').trim()
  videoCompatibilityTone.value = tone
}

const requestVideoFullscreen = async (videoElement) => {
  const target = videoElement
  if (!target) {
    return
  }

  try {
    if (typeof target.requestFullscreen === 'function') {
      await target.requestFullscreen()
      return
    }
    if (typeof target.webkitRequestFullscreen === 'function') {
      target.webkitRequestFullscreen()
      return
    }
    if (typeof target.msRequestFullscreen === 'function') {
      target.msRequestFullscreen()
      return
    }
    if (typeof target.webkitEnterFullscreen === 'function') {
      target.webkitEnterFullscreen()
    }
  } catch {
    warning('当前浏览器暂时无法直接进入全屏预览。')
  }
}

const openPreviewFullscreen = () => {
  requestVideoFullscreen(previewVideoElement.value)
}

const revokePreviewObjectUrl = () => {
  if (previewObjectUrl.value && previewObjectUrl.value.startsWith('blob:')) {
    URL.revokeObjectURL(previewObjectUrl.value)
  }
  previewObjectUrl.value = ''
}

const resetPreviewPoster = () => {
  previewPosterUrl.value = ''
}

const extractVideoExtension = (value = '') => {
  const source = String(value || '').split('?')[0].split('#')[0]
  const lastDotIndex = source.lastIndexOf('.')
  if (lastDotIndex < 0 || lastDotIndex === source.length - 1) {
    return ''
  }
  return source.slice(lastDotIndex + 1).trim().toLowerCase()
}

const syncVideoCompatibilityHintByUrl = (mediaUrl = '') => {
  const extension = extractVideoExtension(mediaUrl)
  if (!extension || previewDecodeFailed.value) {
    return
  }

  if (extension === 'mov' || extension === 'mkv') {
    setVideoCompatibilityHint(
      '当前视频容器是 MOV / MKV。可以继续上传和发布，但部分浏览器对这类封装的预览支持不如 MP4 稳定，推荐转成 H.264/AAC 的 MP4。',
      'amber'
    )
    return
  }

  if (extension === 'mp4' || extension === 'webm') {
    setVideoCompatibilityHint(
      '当前视频格式的浏览器兼容性通常更稳定，继续发布即可。',
      'sky'
    )
    return
  }

  if (extension === 'ogg') {
    setVideoCompatibilityHint(
      'OGG 可以正常上传，但不同浏览器的兼容性存在差异；如果要兼顾更多终端，优先建议使用 MP4。',
      'amber'
    )
  }
}

const validateVideoFileBeforeUpload = (file) => {
  const extension = extractVideoExtension(file?.name)
  const mimeType = String(file?.type || '').trim().toLowerCase()

  previewDecodeFailed.value = false
  setVideoCompatibilityHint('')

  if (!file) {
    return false
  }

  if (file.size > MAX_VIDEO_SIZE_BYTES) {
    warning(`视频大小不能超过 ${MAX_VIDEO_SIZE_MB}MB，请压缩后再上传。`)
    return false
  }

  if (!SUPPORTED_VIDEO_EXTENSIONS.has(extension)) {
    warning('当前仅支持 MP4 / WebM / OGG / MOV / MKV 视频。')
    return false
  }

  if (mimeType && !SUPPORTED_VIDEO_MIME_TYPES.has(mimeType)) {
    warning('当前视频编码或容器格式不在支持范围内，请优先转成 MP4(H.264/AAC) 后再上传。')
    return false
  }

  if (extension === 'mov' || extension === 'mkv' || mimeType === 'video/quicktime' || mimeType === 'video/x-matroska') {
    setVideoCompatibilityHint(
      'MOV / MKV 可以上传，但浏览器预览与移动端兼容性通常弱于 MP4。若后续预览异常，建议先转成 H.264/AAC 的 MP4。',
      'amber'
    )
    return true
  }

  if (typeof document !== 'undefined' && mimeType) {
    const probe = document.createElement('video')
    const previewSupport = probe.canPlayType(mimeType)
    if (!previewSupport) {
      setVideoCompatibilityHint(
        '当前浏览器对这段视频的编码支持可能有限。即使可以上传，预览仍可能失败；建议转成 H.264/AAC 的 MP4 后再发布。',
        'amber'
      )
      return true
    }
  }

  setVideoCompatibilityHint(
    '当前文件通过上传前校验，兼容性相对更稳。推荐继续保持 MP4(H.264/AAC) 或 WebM 格式。',
    'sky'
  )
  return true
}

const probeVideoVisualTrack = (file) => new Promise((resolve) => {
  if (typeof document === 'undefined' || typeof URL === 'undefined' || typeof URL.createObjectURL !== 'function') {
    resolve({ ok: true, objectUrl: '' })
    return
  }

  const objectUrl = URL.createObjectURL(file)
  const probeVideo = document.createElement('video')
  const probeCanvas = document.createElement('canvas')
  let settled = false
  let timeoutId = null

  const cleanup = ({ revokeUrl = true } = {}) => {
    if (timeoutId) {
      window.clearTimeout(timeoutId)
      timeoutId = null
    }
    probeVideo.pause?.()
    probeVideo.removeAttribute('src')
    probeVideo.load?.()
    if (revokeUrl) {
      URL.revokeObjectURL(objectUrl)
    }
  }

  const finish = (payload, options = {}) => {
    if (settled) {
      return
    }
    settled = true
    cleanup(options)
    resolve(payload)
  }

  probeVideo.preload = 'auto'
  probeVideo.muted = true
  probeVideo.playsInline = true
  probeVideo.crossOrigin = 'anonymous'

  const verifyVisualFrame = () => {
    if (probeVideo.videoWidth <= 0 || probeVideo.videoHeight <= 0) {
      finish({
        ok: false,
        message: '本地预检没有识别到可显示的视频画面。这个文件通常只剩音轨可播放，建议先转成 H.264/AAC 的 MP4 再上传。'
      })
      return
    }

    try {
      probeCanvas.width = probeVideo.videoWidth
      probeCanvas.height = probeVideo.videoHeight
      const context = probeCanvas.getContext('2d')
      if (!context) {
        throw new Error('无法创建预检画布')
      }

      context.drawImage(probeVideo, 0, 0, probeCanvas.width, probeCanvas.height)
      finish({
        ok: true,
        objectUrl,
        width: probeVideo.videoWidth,
        height: probeVideo.videoHeight
      }, { revokeUrl: false })
    } catch {
      finish({
        ok: false,
        message: '浏览器没能解出这段视频的可显示画面，通常是编码不兼容。建议先转成 H.264/AAC 的 MP4 再上传。'
      })
    }
  }

  const validateDecodedFrame = () => {
    const duration = Number.isFinite(probeVideo.duration) ? probeVideo.duration : 0
    const seekTarget = duration > 0.18 ? Math.min(0.18, duration / 2) : 0
    if (seekTarget > 0 && Math.abs(probeVideo.currentTime - seekTarget) > 0.05) {
      try {
        probeVideo.currentTime = seekTarget
        return
      } catch {
        // ignore and fall through to current frame validation
      }
    }

    verifyVisualFrame()
  }

  probeVideo.addEventListener('loadeddata', validateDecodedFrame, { once: true })
  probeVideo.addEventListener('seeked', verifyVisualFrame, { once: true })

  probeVideo.addEventListener('error', () => {
    finish({
      ok: false,
      message: '当前浏览器无法解码这段本地视频画面。常见原因是 HEVC/H.265、HDR 或特殊封装，建议先转成 H.264/AAC 的 MP4。'
    })
  }, { once: true })

  timeoutId = window.setTimeout(() => {
    finish({
      ok: false,
      message: '本地视频预检超时，浏览器没有及时识别到画面信息。建议先转成 H.264/AAC 的 MP4 后再上传。'
    })
  }, 6000)

  probeVideo.src = objectUrl
  probeVideo.load?.()
})

const captureVideoPoster = (videoUrl) => {
  if (typeof document === 'undefined' || !videoUrl || normalizedCoverUrl.value) {
    return
  }

  const helperVideo = document.createElement('video')
  helperVideo.preload = 'metadata'
  helperVideo.muted = true
  helperVideo.playsInline = true
  helperVideo.crossOrigin = 'anonymous'
  helperVideo.src = videoUrl

  const cleanup = () => {
    helperVideo.removeAttribute('src')
    helperVideo.load?.()
  }

  const captureFrame = () => {
    if (!helperVideo.videoWidth || !helperVideo.videoHeight) {
      cleanup()
      return
    }

    const canvas = document.createElement('canvas')
    canvas.width = helperVideo.videoWidth
    canvas.height = helperVideo.videoHeight
    const context = canvas.getContext('2d')
    if (!context) {
      cleanup()
      return
    }

    context.drawImage(helperVideo, 0, 0, canvas.width, canvas.height)
    previewPosterUrl.value = canvas.toDataURL('image/jpeg', 0.82)
    cleanup()
  }

  helperVideo.addEventListener('loadeddata', () => {
    const seekTarget = Number.isFinite(helperVideo.duration) && helperVideo.duration > 0.35
      ? Math.min(0.35, helperVideo.duration / 2)
      : 0

    if (seekTarget > 0) {
      helperVideo.currentTime = seekTarget
      return
    }

    captureFrame()
  }, { once: true })

  helperVideo.addEventListener('seeked', captureFrame, { once: true })
  helperVideo.addEventListener('error', cleanup, { once: true })
}

const syncPreviewObjectUrl = (objectUrl) => {
  revokePreviewObjectUrl()
  resetPreviewPoster()
  if (!objectUrl) {
    return
  }

  previewObjectUrl.value = objectUrl
  captureVideoPoster(previewObjectUrl.value)
}

const notifyMySpaceRefresh = () => {
  if (typeof window !== 'undefined') {
    window.dispatchEvent(new Event('my-space-refresh'))
  }
}

const triggerVideoUpload = () => {
  videoInput.value?.click()
}

const triggerCoverUpload = () => {
  coverInput.value?.click()
}

const handleVideoUpload = async (event) => {
  const file = event?.target?.files?.[0]
  if (!file) {
    return
  }

  if (!validateVideoFileBeforeUpload(file)) {
    if (event?.target) {
      event.target.value = ''
    }
    return
  }

  const probeResult = await probeVideoVisualTrack(file)
  if (!probeResult?.ok) {
    previewDecodeFailed.value = true
    setVideoCompatibilityHint(probeResult?.message || '当前视频未通过本地画面预检。', 'amber')
    warning(probeResult?.message || '当前视频未通过本地画面预检。')
    if (event?.target) {
      event.target.value = ''
    }
    return
  }

  previewDecodeFailed.value = false
  syncPreviewObjectUrl(probeResult.objectUrl)
  videoUploading.value = true
  try {
    const payload = await uploadVideoAsset(file)
    const mediaUrl = normalizeMediaAssetUrl(payload?.url)
    if (!mediaUrl) {
      throw new Error('视频上传成功，但未返回有效地址')
    }

    form.value.mediaUrl = mediaUrl
    if (!normalizedCoverUrl.value) {
      captureVideoPoster(mediaUrl)
    }
    if (!form.value.title.trim()) {
      form.value.title = file.name.replace(/\.[^.]+$/, '')
    }
    success('视频资源已上传')
  } catch (error) {
    toastError(error.message || '本地视频上传失败')
  } finally {
    videoUploading.value = false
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
    const payload = await uploadCoverImage(file)
    const coverUrl = normalizeMediaAssetUrl(payload?.url)
    if (!coverUrl) {
      throw new Error('封面上传成功，但未返回有效地址')
    }

    form.value.coverUrl = coverUrl
    success('封面图片已上传')
  } catch (error) {
    toastError(error.message || '本地封面上传失败')
  } finally {
    coverUploading.value = false
    if (event?.target) {
      event.target.value = ''
    }
  }
}

const handlePreviewLoadedMetadata = () => {
  previewDecodeFailed.value = false
}

const handlePreviewError = () => {
  previewDecodeFailed.value = true
  setVideoCompatibilityHint(
    '当前浏览器无法正常预览这段视频，常见原因是 HEVC/H.265、HDR、可变帧率或特殊封装。你仍可继续上传，但更推荐转成 H.264/AAC 的 MP4。',
    'amber'
  )
}

const loadRecentVideos = async () => {
  loadingRecentVideos.value = true
  try {
    const payload = await getMyContentList(1, 8)
    const records = Array.isArray(payload?.records) ? payload.records : []
    recentVideos.value = records
      .map((item) => normalizeVideoItem(item))
      .filter((item) => item.mediaType === 'video' || item.contentType === 'video')
      .slice(0, 3)
  } catch {
    recentVideos.value = []
  } finally {
    loadingRecentVideos.value = false
  }
}

const applyRecentVideo = (video) => {
  currentVideoId.value = video.id ?? null
  form.value = {
    title: video.title || '',
    description: video.excerpt || '',
    mediaUrl: video.mediaUrl || '',
    coverUrl: video.coverUrl || '',
    visibility: video.visibility || 'public',
    tags: Array.isArray(video.tags) ? [...video.tags] : []
  }

  if (video.id) {
    router.replace({
      path: route.path,
      query: {
        ...route.query,
        articleId: video.id
      }
    }).catch(() => {})
  }
}

const buildPayload = (saveAsDraft = false) => {
  const mediaUrl = normalizedMediaUrl.value || normalizeMediaAssetUrl(form.value.mediaUrl)
  const coverUrl = normalizedCoverUrl.value || normalizeMediaAssetUrl(form.value.coverUrl)

  return {
    title: form.value.title.trim(),
    content: form.value.description.trim(),
    mediaType: 'video',
    contentType: 'video',
    videoUrl: mediaUrl,
    mediaUrl,
    cover: coverUrl || undefined,
    coverUrl: coverUrl || undefined,
    visibility: form.value.visibility,
    excerpt: form.value.description.trim().slice(0, 120),
    tagNames: form.value.tags,
    saveAsDraft
  }
}

const ensurePayloadReady = () => {
  if (!form.value.title.trim()) {
    warning('请先填写视频标题')
    return false
  }
  if (!form.value.description.trim()) {
    warning('请先填写视频描述')
    return false
  }
  if (!normalizedMediaUrl.value && !form.value.mediaUrl.trim()) {
    warning('请先上传本地视频资源')
    return false
  }
  return true
}

const submitVideo = async (saveAsDraft = false) => {
  if (!ensurePayloadReady()) {
    return
  }

  if (saveAsDraft) {
    savingDraft.value = true
  } else {
    publishing.value = true
  }

  try {
    let response = null
    if (currentVideoId.value) {
      response = await updateContent(currentVideoId.value, buildPayload(saveAsDraft))
    } else {
      response = await createContent(buildPayload(saveAsDraft))
      if (response?.id) {
        currentVideoId.value = response.id
        router.replace({
          path: route.path,
          query: {
            ...route.query,
            articleId: response.id
          }
        }).catch(() => {})
      }
    }

    success(saveAsDraft ? '视频草稿已保存' : '视频已提交发布，正在进入我的主页')
    if (!saveAsDraft) {
      notifyMySpaceRefresh()
      router.push('/me')
    }
  } catch (error) {
    toastError(error.message || '视频提交失败，请稍后重试')
  } finally {
    savingDraft.value = false
    publishing.value = false
  }
}

const loadCurrentVideo = async () => {
  const rawId = String(route.query.articleId || '').trim()
  if (!rawId) {
    resetVideoForm()
    return
  }

  loadingCurrentVideo.value = true
  currentVideoId.value = null
  revokePreviewObjectUrl()
  try {
    const payload = await getContentDetail(rawId)
    if (!payload) {
      throw new Error('视频内容不存在或暂不可访问')
    }

    const video = normalizeVideoItem(payload)
    currentVideoId.value = payload.id ?? rawId
    form.value = {
      title: video.title || '',
      description: video.excerpt || String(payload.content || '').trim(),
      mediaUrl: video.mediaUrl || '',
      coverUrl: video.coverUrl || '',
      visibility: video.visibility || 'public',
      tags: Array.isArray(video.tags) ? [...video.tags] : []
    }
    syncVideoCompatibilityHintByUrl(video.mediaUrl)
    success('已载入待编辑视频')
  } catch (error) {
    info(error.message || '视频加载失败，已保留当前本地内容')
  } finally {
    loadingCurrentVideo.value = false
  }
}

onMounted(async () => {
  await loadCurrentVideo()
  await loadRecentVideos()
})

watch(() => route.query.articleId, loadCurrentVideo)

watch(normalizedMediaUrl, (value) => {
  if (!value) {
    resetPreviewPoster()
    setVideoCompatibilityHint('')
    return
  }

  if (!previewObjectUrl.value && !normalizedCoverUrl.value) {
    captureVideoPoster(value)
  }

  if (!previewObjectUrl.value) {
    syncVideoCompatibilityHintByUrl(value)
  }
}, { immediate: true })

watch(normalizedCoverUrl, (value) => {
  if (value) {
    resetPreviewPoster()
  } else if (normalizedMediaUrl.value && !previewObjectUrl.value) {
    captureVideoPoster(normalizedMediaUrl.value)
  }
})

onBeforeUnmount(() => {
  revokePreviewObjectUrl()
})
</script>

<template>
  <section class="mx-auto max-w-[1360px] space-y-5">
    <AppSectionHeading
      eyebrow="Video Publish"
      title="发布视频课程"
      description="上传本地视频资源，补充标题、简介与可见范围后直接发布。"
    >
      <template #actions>
        <RouterLink
          to="/creator/drafts"
          class="rounded-full border border-slate-200 bg-white px-5 py-2.5 text-sm font-bold text-slate-700 hover:-translate-y-0.5"
        >
          草稿箱
        </RouterLink>
        <button
          type="button"
          class="rounded-full border border-blue-100 bg-blue-50 px-5 py-2.5 text-sm font-bold text-blue-600 hover:-translate-y-0.5 disabled:opacity-60"
          :disabled="savingDraft"
          @click="submitVideo(true)"
        >
          {{ savingDraft ? '保存中...' : '保存草稿' }}
        </button>
        <button
          type="button"
          class="rounded-full bg-slate-900 px-5 py-2.5 text-sm font-bold text-white hover:-translate-y-0.5 disabled:opacity-60"
          :disabled="publishing"
          @click="submitVideo(false)"
        >
          {{ publishing ? '发布中...' : '立即发布' }}
        </button>
      </template>
    </AppSectionHeading>

    <div v-if="loadingCurrentVideo" class="grid gap-5 xl:grid-cols-[minmax(0,1fr)_360px]">
      <div class="h-[680px] animate-pulse rounded-[30px] bg-slate-100"></div>
      <div class="h-[520px] animate-pulse rounded-[30px] bg-slate-100"></div>
    </div>

    <div v-else class="video-publish-shell">
      <AppSurfaceCard variant="strong" padding="xl" class="space-y-6">
        <div class="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 pb-4">
          <div class="flex flex-wrap gap-2 text-xs font-semibold text-slate-400">
            <span class="rounded-full border border-slate-200 bg-white px-3 py-1.5">
              本地视频资源
            </span>
            <span class="rounded-full border border-slate-200 bg-white px-3 py-1.5">
              {{ currentVisibilityLabel }}
            </span>
            <span class="rounded-full border border-slate-200 bg-white px-3 py-1.5">
              {{ form.tags.length }} 个标签
            </span>
            <span
              v-if="currentVideoId"
              class="rounded-full border border-blue-100 bg-blue-50 px-3 py-1.5 text-blue-700"
            >
              编辑现有视频
            </span>
          </div>

          <RouterLink
            to="/creator/article"
            class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600 hover:-translate-y-0.5"
          >
            <AppIcon name="edit_note" class="text-[18px]" />
            <span>切换到文章创作</span>
          </RouterLink>
          <RouterLink
            to="/emotion/journal"
            class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600 hover:-translate-y-0.5"
          >
            <AppIcon name="psychology" class="text-[18px]" />
            <span>情绪档案</span>
          </RouterLink>
        </div>

        <div class="overflow-hidden rounded-[30px] border border-slate-100 bg-slate-50/70">
          <div
            v-if="hasVideoPreview"
            class="relative flex min-h-[280px] items-center justify-center bg-white p-4 md:min-h-[340px]"
          >
            <button
              type="button"
              class="absolute right-4 top-4 z-10 inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white/95 px-3.5 py-2 text-xs font-black text-slate-700 shadow-sm transition hover:-translate-y-0.5"
              @click="openPreviewFullscreen"
            >
              <AppIcon name="fullscreen" class="text-[16px]" />
              <span>全屏预览</span>
            </button>
            <video
              ref="previewVideoElement"
              :src="resolvedPreviewVideoSrc"
              :poster="resolvedPreviewPoster || undefined"
              class="block max-h-[560px] max-w-full rounded-[24px] bg-white object-contain shadow-sm"
              controls
              preload="metadata"
              playsinline
              @loadedmetadata="handlePreviewLoadedMetadata"
              @error="handlePreviewError"
            ></video>
          </div>

          <div
            v-else
            class="relative flex min-h-[260px] flex-col justify-between bg-gradient-to-br p-6 text-white"
            :class="previewCardClass"
          >
            <div class="absolute inset-0 bg-[radial-gradient(circle_at_top_right,rgba(255,255,255,0.18),transparent_32%)]"></div>
            <div class="relative inline-flex h-14 w-14 items-center justify-center rounded-full border border-white/20 bg-white/12">
              <AppIcon name="play_arrow" class="text-[30px]" />
            </div>
            <div class="relative space-y-2">
              <p class="text-sm font-semibold text-white/72">视频预览 · {{ videoPreviewBadge }}</p>
              <h3 class="max-w-2xl text-2xl font-black tracking-tight">
                {{ form.title || '上传本地视频后，这里会直接预览真实资源' }}
              </h3>
              <p class="max-w-xl text-sm leading-6 text-white/82">
                {{ form.description || '页面已经不再堆很多说明卡片，核心信息会集中在主编辑区和右侧发布设置区。' }}
              </p>
            </div>
          </div>
        </div>

        <label class="space-y-2">
          <span class="ml-1 text-xs font-black uppercase tracking-[0.24em] text-slate-400">视频标题</span>
          <input
            v-model="form.title"
            type="text"
            placeholder="输入视频标题..."
            class="w-full rounded-[22px] border border-slate-100 bg-slate-50/80 px-4 py-3 text-sm outline-none placeholder:text-slate-300"
          >
        </label>

        <label class="space-y-2">
          <span class="ml-1 text-xs font-black uppercase tracking-[0.24em] text-slate-400">视频描述</span>
          <textarea
            v-model="form.description"
            rows="8"
            placeholder="简要介绍视频内容、适合谁看、看完能得到什么。"
            class="w-full rounded-[24px] border border-slate-100 bg-slate-50/80 px-4 py-4 text-sm leading-7 outline-none placeholder:text-slate-300"
          ></textarea>
        </label>

        <div class="space-y-3">
          <div class="flex items-center justify-between gap-3">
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
              class="min-w-[150px] flex-1 bg-transparent text-sm outline-none placeholder:text-slate-300"
              @keydown.enter.prevent="commitTag"
            >
          </div>
        </div>
      </AppSurfaceCard>

      <div class="video-sidebar">
        <AppSurfaceCard variant="strong" padding="lg" class="space-y-5">
          <div class="flex items-start justify-between gap-3">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Video Asset</p>
              <h3 class="mt-2 text-xl font-black text-slate-900">本地视频资源</h3>
            </div>
            <span class="rounded-full bg-slate-100 px-3 py-1.5 text-xs font-bold text-slate-500">
              {{ videoPreviewBadge }}
            </span>
          </div>

          <input
            ref="videoInput"
            type="file"
            accept="video/mp4,video/webm,video/ogg,video/quicktime,video/x-matroska"
            class="hidden"
            @change="handleVideoUpload"
          >

          <button
            type="button"
            class="inline-flex items-center justify-center gap-2 rounded-[22px] bg-slate-900 px-4 py-3 text-sm font-bold text-white hover:-translate-y-0.5 disabled:opacity-60"
            :disabled="videoUploading"
            @click="triggerVideoUpload"
          >
            <AppIcon name="movie" class="text-[18px]" />
            <span>{{ videoUploading ? '上传中...' : '上传视频' }}</span>
          </button>

          <div class="rounded-[22px] border border-dashed border-slate-200 bg-slate-50/80 px-4 py-4 text-sm leading-7 text-slate-500">
            {{ publishHelperText }}
          </div>

          <div
            v-if="videoCompatibilityHint"
            class="rounded-[22px] border px-4 py-4 text-sm leading-7"
            :class="videoCompatibilityHintClass"
          >
            {{ videoCompatibilityHint }}
          </div>

          <div class="space-y-3 border-t border-slate-100 pt-5">
            <div class="flex items-center justify-between gap-3">
              <span class="ml-1 text-xs font-black uppercase tracking-[0.24em] text-slate-400">封面图片</span>
              <input
                ref="coverInput"
                type="file"
                accept="image/png,image/jpeg,image/webp"
                class="hidden"
                @change="handleCoverUpload"
              >
              <button
                type="button"
                class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-3 py-1.5 text-xs font-bold text-slate-600 hover:-translate-y-0.5 disabled:opacity-60"
                :disabled="coverUploading"
                @click="triggerCoverUpload"
              >
                <AppIcon name="image" class="text-[16px]" />
                <span>{{ coverUploading ? '上传中...' : '上传封面' }}</span>
              </button>
            </div>

            <div class="overflow-hidden rounded-[22px] border border-slate-100 bg-slate-50/80">
              <div v-if="normalizedCoverUrl" class="aspect-[16/10]">
                <img :src="normalizedCoverUrl" alt="视频封面" class="h-full w-full object-cover">
              </div>
              <div
                v-else
                class="flex min-h-[176px] flex-col items-center justify-center gap-2 px-5 text-center text-slate-500"
              >
                <AppIcon name="image" class="text-[26px] text-slate-400" />
                <p class="text-sm font-bold text-slate-600">暂未上传封面</p>
                <p class="text-xs leading-6 text-slate-400">建议上传一张本地图片，比例 16:9 更适合视频列表展示。</p>
              </div>
            </div>

            <div class="rounded-[20px] bg-gradient-to-br p-4 text-white" :class="previewCardClass">
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-white/70">视频封面</p>
              <p class="mt-2 text-sm leading-7 text-white/84">{{ coverHelperText }}</p>
            </div>
          </div>

          <div class="space-y-3 border-t border-slate-100 pt-5">
            <span class="ml-1 text-xs font-black uppercase tracking-[0.24em] text-slate-400">发布设置</span>
            <div class="grid gap-3">
              <button
                v-for="option in visibilityOptions"
                :key="option.value"
                type="button"
                class="rounded-[22px] border p-4 text-left transition"
                :class="form.visibility === option.value
                  ? 'border-blue-200 bg-blue-50/70 text-blue-700'
                  : 'border-slate-100 bg-white text-slate-600 hover:border-blue-100'"
                @click="form.visibility = option.value"
              >
                <p class="text-sm font-black">{{ option.label }}</p>
                <p class="mt-2 text-xs leading-6 text-slate-400">{{ option.note }}</p>
              </button>
            </div>
          </div>
        </AppSurfaceCard>

        <AppSurfaceCard variant="strong" padding="md" class="space-y-3">
          <div class="flex items-center justify-between gap-3">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">My Videos</p>
              <h3 class="mt-1 text-lg font-black text-slate-900">我的视频内容</h3>
            </div>
            <span class="text-xs font-semibold text-slate-400">真实接口</span>
          </div>

          <div v-if="loadingRecentVideos" class="space-y-2.5">
            <div
              v-for="item in 3"
              :key="item"
              class="h-14 animate-pulse rounded-[18px] bg-slate-100"
            ></div>
          </div>

          <div v-else-if="recentVideos.length" class="space-y-2.5">
            <button
              v-for="video in recentVideos"
              :key="video.id || video.title"
              type="button"
              class="w-full rounded-[18px] border border-slate-100 bg-slate-50/80 p-3 text-left transition hover:border-blue-100 hover:bg-blue-50/50"
              @click="applyRecentVideo(video)"
            >
              <div class="flex items-start justify-between gap-3">
                <div class="min-w-0">
                  <p class="truncate text-sm font-black text-slate-900">{{ video.title || '未命名视频内容' }}</p>
                  <p class="mt-1 line-clamp-1 text-xs leading-5 text-slate-500">
                    {{ video.excerpt || '点击后可把真实视频数据带回当前表单继续编辑。' }}
                  </p>
                </div>
                <span class="rounded-full bg-white px-3 py-1 text-[11px] font-bold text-slate-400">
                  {{ video.publishStatus || 'draft' }}
                </span>
              </div>
            </button>
          </div>

          <div
            v-else
            class="rounded-[18px] border border-dashed border-slate-200 bg-slate-50/80 px-4 py-3 text-sm leading-6 text-slate-500"
          >
            当前账号还没有视频记录。上传并保存后，这里会显示真实草稿或发布内容。
          </div>
        </AppSurfaceCard>
      </div>
    </div>
  </section>
</template>

<style scoped>
.video-publish-shell {
  display: grid;
  gap: 1.25rem;
  align-items: start;
}

.video-publish-shell input:focus,
.video-publish-shell input:focus-visible,
.video-publish-shell textarea:focus,
.video-publish-shell textarea:focus-visible {
  box-shadow: none !important;
}

.video-sidebar {
  display: flex;
  flex-direction: column;
  gap: 1rem;
}

@media (min-width: 1280px) {
  .video-publish-shell {
    grid-template-columns: minmax(0, 1fr) 360px;
  }

  .video-sidebar {
    position: sticky;
    top: 1rem;
  }
}
</style>
