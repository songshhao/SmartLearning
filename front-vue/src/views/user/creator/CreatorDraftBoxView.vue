<script setup>
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { getMyContentList } from '../../../shared/api/content'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppStateBlock from '../../../shared/components/AppStateBlock.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'
import { normalizeMediaAssetUrl } from '../../../utils/mediaAssets'

const loading = ref(true)
const loadFailed = ref(false)
const drafts = ref([])

const normalizeContentType = (item = {}) => {
  const explicitType = String(item.contentType || '').trim().toLowerCase()
  if (explicitType === 'video') {
    return 'video'
  }
  if (explicitType === 'article') {
    return 'article'
  }

  const mediaType = String(item.mediaType || '').trim().toLowerCase()
  return mediaType === 'video' ? 'video' : 'article'
}

const normalizeDraftItem = (item = {}) => {
  const contentType = normalizeContentType(item)

  return {
    id: item.id ?? null,
    title: String(item.title || '').trim() || (contentType === 'video' ? '未命名视频草稿' : '未命名文章草稿'),
    excerpt: String(item.excerpt || item.summaryAi || item.content || '').trim(),
    coverUrl: normalizeMediaAssetUrl(item.coverUrl || item.cover || ''),
    mediaUrl: normalizeMediaAssetUrl(item.mediaUrl || item.videoUrl || ''),
    contentType,
    publishStatus: String(item.publishStatus || '').trim() || 'draft',
    timeLabel: String(item.updateTimeLabel || item.timeLabel || item.createTimeLabel || '').trim(),
    tags: Array.isArray(item.tags) ? item.tags.filter(Boolean).slice(0, 4) : []
  }
}

const articleDrafts = computed(() => drafts.value.filter((item) => item.contentType === 'article'))
const videoDrafts = computed(() => drafts.value.filter((item) => item.contentType === 'video'))

const statusLabelMap = {
  draft: '草稿',
  pending_review: '待审核',
  rejected: '已驳回'
}

const resolveStatusLabel = (status = '') => statusLabelMap[String(status || '').trim()] || '未发布'

const buildEditLink = (item) => {
  if (item.contentType === 'video') {
    return {
      path: '/creator/video',
      query: { articleId: item.id }
    }
  }

  return {
    path: '/creator/article',
    query: { articleId: item.id }
  }
}

const loadDrafts = async () => {
  loading.value = true
  loadFailed.value = false

  try {
    const payload = await getMyContentList(1, 60, 'draft')
    const records = Array.isArray(payload?.records) ? payload.records : []
    drafts.value = records.map((item) => normalizeDraftItem(item))
  } catch {
    drafts.value = []
    loadFailed.value = true
  } finally {
    loading.value = false
  }
}

onMounted(loadDrafts)
</script>

<template>
  <section class="mx-auto max-w-[1360px] space-y-5">
    <AppSectionHeading
      eyebrow="Draft Box"
      title="草稿箱"
      description="这里集中收纳还未正式发布的文章和视频，点开后会直接进入对应编辑页继续完善。"
    >
      <template #actions>
        <RouterLink
          to="/creator/article"
          class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600 hover:-translate-y-0.5"
        >
          <AppIcon name="edit_note" class="text-[18px]" />
          <span>写文章</span>
        </RouterLink>
        <RouterLink
          to="/creator/video"
          class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600 hover:-translate-y-0.5"
        >
          <AppIcon name="movie" class="text-[18px]" />
          <span>发视频</span>
        </RouterLink>
      </template>
    </AppSectionHeading>

    <div class="flex flex-wrap gap-3 text-xs font-semibold text-slate-500">
      <span class="rounded-full border border-slate-200 bg-white px-3 py-1.5">文章草稿 {{ articleDrafts.length }}</span>
      <span class="rounded-full border border-slate-200 bg-white px-3 py-1.5">视频草稿 {{ videoDrafts.length }}</span>
      <span class="rounded-full border border-slate-200 bg-white px-3 py-1.5">
        {{ loading ? '真实草稿同步中...' : '真实草稿已接入' }}
      </span>
    </div>

    <div v-if="loading" class="grid gap-5 xl:grid-cols-2">
      <div class="h-[420px] animate-pulse rounded-[30px] bg-slate-100"></div>
      <div class="h-[420px] animate-pulse rounded-[30px] bg-slate-100"></div>
    </div>

    <AppStateBlock
      v-else-if="loadFailed"
      icon="save"
      title="草稿箱加载失败"
      message="未发布内容暂时没有成功同步下来，可以稍后重新进入页面。"
      action-label="重新加载"
      @action="loadDrafts"
    />

    <AppStateBlock
      v-else-if="!drafts.length"
      icon="save"
      title="还没有未发布内容"
      message="先保存一篇文章草稿或一个视频草稿，这里就会出现对应的继续编辑入口。"
      action-label="去写文章"
      @action="$router.push('/creator/article')"
    />

    <div v-else class="grid gap-5 xl:grid-cols-2">
      <AppSurfaceCard variant="strong" padding="lg" class="space-y-4">
        <div>
          <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Article Drafts</p>
          <h3 class="mt-2 text-xl font-black text-slate-900">文章草稿</h3>
        </div>

        <div v-if="articleDrafts.length" class="space-y-3">
          <RouterLink
            v-for="item in articleDrafts"
            :key="`article-${item.id}`"
            :to="buildEditLink(item)"
            class="block rounded-[24px] border border-slate-100 bg-slate-50/75 p-4 transition hover:-translate-y-0.5 hover:border-blue-100 hover:bg-white"
          >
            <div class="flex gap-4">
              <div class="hidden h-[88px] w-[132px] shrink-0 overflow-hidden rounded-[20px] border border-white/80 bg-[linear-gradient(135deg,rgba(21,87,255,0.14),rgba(255,255,255,0.92))] sm:block">
                <img
                  v-if="item.coverUrl"
                  :src="item.coverUrl"
                  :alt="item.title"
                  class="h-full w-full object-cover"
                >
              </div>
              <div class="min-w-0 flex-1 space-y-2">
                <div class="flex flex-wrap items-center gap-2">
                  <span class="rounded-full bg-slate-900 px-2.5 py-1 text-[11px] font-black text-white">
                    {{ resolveStatusLabel(item.publishStatus) }}
                  </span>
                  <span v-if="item.timeLabel" class="text-xs font-semibold text-slate-400">{{ item.timeLabel }}</span>
                </div>
                <p class="truncate text-lg font-black text-slate-900">{{ item.title }}</p>
                <p class="line-clamp-2 text-sm leading-6 text-slate-500">
                  {{ item.excerpt || '点击后继续补充正文、封面、标签和摘要。' }}
                </p>
                <div class="flex flex-wrap items-center gap-2">
                  <span
                    v-for="tag in item.tags"
                    :key="tag"
                    class="rounded-full border border-blue-100 bg-blue-50 px-2.5 py-1 text-[11px] font-bold text-blue-600"
                  >
                    {{ tag }}
                  </span>
                  <span class="text-xs font-bold text-blue-600">继续编辑</span>
                </div>
              </div>
            </div>
          </RouterLink>
        </div>

        <p
          v-else
          class="rounded-[22px] border border-dashed border-slate-200 bg-slate-50/80 px-4 py-4 text-sm leading-6 text-slate-500"
        >
          当前还没有文章草稿。
        </p>
      </AppSurfaceCard>

      <AppSurfaceCard variant="strong" padding="lg" class="space-y-4">
        <div>
          <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Video Drafts</p>
          <h3 class="mt-2 text-xl font-black text-slate-900">视频草稿</h3>
        </div>

        <div v-if="videoDrafts.length" class="space-y-3">
          <RouterLink
            v-for="item in videoDrafts"
            :key="`video-${item.id}`"
            :to="buildEditLink(item)"
            class="block rounded-[24px] border border-slate-100 bg-slate-50/75 p-4 transition hover:-translate-y-0.5 hover:border-blue-100 hover:bg-white"
          >
            <div class="flex gap-4">
              <div class="hidden h-[88px] w-[132px] shrink-0 overflow-hidden rounded-[20px] border border-white/80 bg-[linear-gradient(135deg,rgba(14,116,144,0.18),rgba(255,255,255,0.94))] sm:flex sm:items-center sm:justify-center">
                <img
                  v-if="item.coverUrl"
                  :src="item.coverUrl"
                  :alt="item.title"
                  class="h-full w-full object-cover"
                >
                <AppIcon v-else name="play_circle" class="text-[30px] text-slate-500" />
              </div>
              <div class="min-w-0 flex-1 space-y-2">
                <div class="flex flex-wrap items-center gap-2">
                  <span class="rounded-full bg-slate-900 px-2.5 py-1 text-[11px] font-black text-white">
                    {{ resolveStatusLabel(item.publishStatus) }}
                  </span>
                  <span v-if="item.timeLabel" class="text-xs font-semibold text-slate-400">{{ item.timeLabel }}</span>
                </div>
                <p class="truncate text-lg font-black text-slate-900">{{ item.title }}</p>
                <p class="line-clamp-2 text-sm leading-6 text-slate-500">
                  {{ item.excerpt || '点击后继续补充本地视频、封面、简介和发布范围。' }}
                </p>
                <div class="flex flex-wrap items-center gap-2">
                  <span
                    v-for="tag in item.tags"
                    :key="tag"
                    class="rounded-full border border-cyan-100 bg-cyan-50 px-2.5 py-1 text-[11px] font-bold text-cyan-700"
                  >
                    {{ tag }}
                  </span>
                  <span class="text-xs font-bold text-blue-600">继续编辑</span>
                </div>
              </div>
            </div>
          </RouterLink>
        </div>

        <p
          v-else
          class="rounded-[22px] border border-dashed border-slate-200 bg-slate-50/80 px-4 py-4 text-sm leading-6 text-slate-500"
        >
          当前还没有视频草稿。
        </p>
      </AppSurfaceCard>
    </div>
  </section>
</template>
