<script setup>
import { computed, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import AppSurfaceCard from '../../../../shared/components/AppSurfaceCard.vue'
import AppIcon from '../../../../shared/components/AppIcon.vue'
import AppUserAvatar from '../../../../shared/components/AppUserAvatar.vue'
import { normalizeMediaAssetUrl } from '../../../../utils/mediaAssets'

const props = defineProps({
  item: {
    type: Object,
    default: () => ({})
  },
  articleLink: {
    type: [String, Object],
    required: true
  },
  commentLink: {
    type: [String, Object],
    required: true
  },
  likePending: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits(['toggle-like'])

const normalizeCount = (value) => {
  const raw = String(value ?? '').trim().toLowerCase()
  if (!raw) {
    return 0
  }

  const numericValue = Number(raw)
  if (Number.isFinite(numericValue)) {
    return numericValue
  }

  const compactMatch = raw.match(/^(\d+(?:\.\d+)?)([wk])$/)
  if (!compactMatch) {
    return 0
  }

  const compactValue = Number(compactMatch[1])
  const multiplier = compactMatch[2] === 'w' ? 10000 : 1000
  return Math.round(compactValue * multiplier)
}

const formatCompactCount = (value) => {
  const nextValue = normalizeCount(value)
  if (nextValue >= 10000) {
    return `${(nextValue / 10000).toFixed(1)}w`
  }
  if (nextValue >= 1000) {
    return `${(nextValue / 1000).toFixed(1)}k`
  }
  return String(nextValue)
}

const accentClass = (accent) => {
  const accentMap = {
    primary: 'sl-chip sl-chip--primary',
    orange: 'sl-chip sl-chip--orange',
    cyan: 'sl-chip sl-chip--cyan'
  }

  return accentMap[String(accent || '').trim()] || accentMap.primary
}

const emptyCoverClass = (accent) => {
  const accentMap = {
    primary: 'bg-[linear-gradient(135deg,#0f172a,#1557ff_48%,#12d8ff)]',
    orange: 'bg-[linear-gradient(135deg,#7c2d12,#f97316_42%,#fdba74)]',
    cyan: 'bg-[linear-gradient(135deg,#164e63,#0891b2_42%,#67e8f9)]'
  }

  return accentMap[String(accent || '').trim()] || accentMap.primary
}

const coverUrl = computed(() => normalizeMediaAssetUrl(props.item?.coverUrl || props.item?.cover || ''))
const mediaUrl = computed(() => normalizeMediaAssetUrl(props.item?.mediaUrl || props.item?.videoUrl || ''))
const authorName = computed(() => String(props.item?.authorName || props.item?.author || '').trim() || '社区作者')
const authorAvatar = computed(() => normalizeMediaAssetUrl(props.item?.authorAvatar || props.item?.avatar || ''))
const timeLabel = computed(() => String(props.item?.timeLabel || props.item?.time || '').trim() || '刚刚更新')
const badge = computed(() => String(props.item?.badge || props.item?.category || '社区推荐').trim())
const accent = computed(() => String(props.item?.accent || props.item?.tone || 'primary').trim() || 'primary')
const reviewStatusLabel = computed(() => String(props.item?.reviewStatusLabel || '').trim())
const reviewStatusTone = computed(() => String(props.item?.reviewStatusTone || 'slate').trim() || 'slate')
const isVideoContent = computed(() => {
  const rawType = String(props.item?.contentType || props.item?.mediaType || '').trim().toLowerCase()
  return rawType === 'video' || Boolean(mediaUrl.value)
})
const mediaMetaLabel = computed(() => isVideoContent.value ? '视频动态' : '图文内容')
const primaryActionLabel = computed(() => isVideoContent.value ? '观看内容' : '进入详情')
const likesLabel = computed(() => {
  const explicit = String(props.item?.likes ?? '').trim()
  return explicit || formatCompactCount(props.item?.likeCount)
})
const commentCount = computed(() => normalizeCount(props.item?.commentCount ?? props.item?.comments))
const coverLoaded = ref(false)
const coverFailed = ref(false)

watch(coverUrl, () => {
  coverLoaded.value = false
  coverFailed.value = false
}, { immediate: true })

const handleCoverLoad = () => {
  coverLoaded.value = true
}

const handleCoverError = () => {
  coverFailed.value = true
}

const reviewStatusClass = (tone) => {
  const toneMap = {
    emerald: 'rounded-full border border-emerald-100 bg-emerald-50 px-2.5 py-1 text-[11px] font-black text-emerald-600',
    amber: 'rounded-full border border-amber-100 bg-amber-50 px-2.5 py-1 text-[11px] font-black text-amber-600',
    rose: 'rounded-full border border-rose-100 bg-rose-50 px-2.5 py-1 text-[11px] font-black text-rose-600',
    slate: 'rounded-full border border-slate-200 bg-slate-100 px-2.5 py-1 text-[11px] font-black text-slate-500'
  }

  return toneMap[String(tone || '').trim()] || toneMap.slate
}
</script>

<template>
  <AppSurfaceCard
    variant="strong"
    padding="md"
    hoverable
    class="flex flex-col gap-4"
  >
    <RouterLink
      :to="articleLink"
      class="group block overflow-hidden rounded-[20px] border border-white/70 hover:-translate-y-0.5"
    >
      <div
        v-if="coverUrl && !coverFailed"
        class="relative aspect-[16/9] overflow-hidden"
        :class="emptyCoverClass(accent)"
      >
        <div
          class="absolute inset-0 transition duration-300"
          :class="coverLoaded ? 'opacity-0' : 'opacity-100'"
        >
          <div class="absolute inset-0 bg-[radial-gradient(circle_at_top_right,rgba(255,255,255,0.26),transparent_38%)]"></div>
          <div class="absolute -right-10 -top-10 h-28 w-28 rounded-full bg-white/20 blur-2xl"></div>
          <div class="absolute -bottom-8 left-6 h-20 w-20 rounded-full bg-white/15 blur-2xl"></div>
          <div class="absolute inset-x-0 bottom-0 h-20 bg-[linear-gradient(180deg,transparent,rgba(15,23,42,0.24))]"></div>
        </div>
        <img
          :src="coverUrl"
          :alt="item.title"
          loading="lazy"
          decoding="async"
          class="block h-full w-full object-cover transition duration-500 ease-out group-hover:scale-[1.02]"
          :class="coverLoaded ? 'opacity-100 scale-100' : 'opacity-0 scale-[1.03]'"
          @load="handleCoverLoad"
          @error="handleCoverError"
        >
        <div class="absolute inset-0 bg-[linear-gradient(180deg,rgba(15,23,42,0.06),rgba(15,23,42,0.5))]"></div>
        <div class="absolute left-4 top-4 flex flex-wrap items-center gap-2">
          <span class="inline-flex items-center gap-1.5 rounded-full border border-white/20 bg-slate-950/45 px-3 py-1 text-[11px] font-black uppercase tracking-[0.22em] text-white">
            <AppIcon
              v-if="isVideoContent"
              name="play_circle"
              class="text-[15px]"
            />
            <AppIcon
              v-else
              name="auto_stories"
              class="text-[15px]"
            />
            <span>{{ badge }}</span>
          </span>
        </div>
        <div class="absolute bottom-4 left-4">
          <span class="inline-flex items-center gap-1.5 rounded-full bg-white/92 px-3 py-1 text-[11px] font-black text-slate-900 shadow-sm">
            <AppIcon
              v-if="isVideoContent"
              name="play_circle"
              class="text-[15px] text-orange-500"
            />
            <AppIcon
              v-else
              name="auto_stories"
              class="text-[15px] text-blue-600"
            />
            <span>{{ mediaMetaLabel }}</span>
          </span>
        </div>
      </div>
      <div
        v-else
        class="relative aspect-[16/9] overflow-hidden"
        :class="emptyCoverClass(accent)"
      >
        <div class="absolute inset-0 bg-[radial-gradient(circle_at_top_right,rgba(255,255,255,0.26),transparent_38%)]"></div>
        <div class="absolute -right-10 -top-10 h-28 w-28 rounded-full bg-white/20 blur-2xl"></div>
        <div class="absolute -bottom-8 left-6 h-20 w-20 rounded-full bg-white/15 blur-2xl"></div>
        <div class="relative flex h-full flex-col justify-between p-5 text-white">
          <span class="inline-flex w-fit items-center gap-1.5 rounded-full border border-white/18 bg-white/10 px-3 py-1 text-[11px] font-black uppercase tracking-[0.22em] text-white/80">
            <AppIcon
              v-if="isVideoContent"
              name="play_circle"
              class="text-[15px]"
            />
            <AppIcon
              v-else
              name="auto_stories"
              class="text-[15px]"
            />
            <span>{{ badge }}</span>
          </span>
          <div class="space-y-3">
            <p class="max-w-[15rem] text-xl font-black leading-tight text-white">
              {{ item.title }}
            </p>
            <p
              v-if="isVideoContent"
              class="text-xs font-medium leading-5 text-white/72"
            >
              暂未设置视频封面，进入详情页查看内容与评论。
            </p>
            <p
              v-else
              class="text-xs font-medium leading-5 text-white/72"
            >
              暂未设置封面，进入详情页查看正文与评论。
            </p>
          </div>
        </div>
      </div>
    </RouterLink>

    <div class="space-y-2.5">
      <div class="flex items-center justify-between gap-3">
        <div class="flex min-w-0 items-center gap-3">
          <AppUserAvatar
            :src="authorAvatar"
            :alt="authorName"
            :fallback="authorName"
            class="h-11 w-11 shrink-0 rounded-[16px] text-sm shadow-lg shadow-slate-900/5"
          />
          <div class="min-w-0">
            <p class="truncate text-[13px] font-black text-slate-900">{{ authorName }}</p>
            <div class="mt-1 flex flex-wrap items-center gap-2 text-xs text-slate-400">
              <span>{{ timeLabel }}</span>
              <span class="text-slate-300">·</span>
              <span class="inline-flex items-center gap-1">
                <AppIcon
                  v-if="isVideoContent"
                  name="play_circle"
                  class="text-[14px] text-orange-500"
                />
                <AppIcon
                  v-else
                  name="auto_stories"
                  class="text-[14px] text-blue-600"
                />
                <span>{{ mediaMetaLabel }}</span>
              </span>
            </div>
          </div>
        </div>
        <div class="flex shrink-0 flex-wrap items-center justify-end gap-2">
          <span :class="accentClass(accent)" class="shrink-0">{{ badge }}</span>
          <span
            v-if="reviewStatusLabel"
            :class="reviewStatusClass(reviewStatusTone)"
            class="shrink-0"
          >
            {{ reviewStatusLabel }}
          </span>
        </div>
      </div>

      <RouterLink
        :to="articleLink"
        class="block text-lg font-black tracking-tight text-slate-900 hover:text-blue-600"
      >
        {{ item.title }}
      </RouterLink>

      <p class="text-sm leading-6 text-slate-500">
        {{ item.summary }}
      </p>
    </div>

    <div class="mt-auto flex flex-wrap items-center justify-between gap-3 text-xs font-semibold text-slate-400">
      <div class="flex flex-wrap items-center gap-2.5">
        <button
          type="button"
          class="inline-flex items-center gap-1.5 rounded-full px-3 py-1.5 transition ring-1"
          :class="item.isLiked
            ? 'bg-rose-50 text-rose-600 ring-rose-100'
            : 'bg-white text-slate-500 ring-slate-200 hover:bg-slate-50'"
          :disabled="likePending"
          @click.stop="emit('toggle-like', item)"
        >
          <AppIcon name="favorite" class="text-[16px]" />
          <span>{{ item.isLiked ? '已点赞' : '点赞' }} · {{ likesLabel }}</span>
        </button>
        <RouterLink
          :to="commentLink"
          class="inline-flex items-center gap-1.5 rounded-full bg-white px-3 py-1.5 text-slate-500 ring-1 ring-slate-200 transition hover:bg-slate-50"
        >
          <AppIcon name="chat_bubble" class="text-[16px]" />
          <span>去详情评论 · {{ commentCount }}</span>
        </RouterLink>
      </div>
      <RouterLink
        :to="articleLink"
        class="inline-flex items-center gap-1.5 rounded-full bg-blue-50 px-3 py-1.5 text-[12px] font-bold text-blue-600 hover:-translate-y-0.5"
      >
        <span>{{ primaryActionLabel }}</span>
        <AppIcon name="arrow_outward" class="text-[15px]" />
      </RouterLink>
    </div>
  </AppSurfaceCard>
</template>
