<script setup>
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import AppStateBlock from '../../../../shared/components/AppStateBlock.vue'
import AppUserAvatar from '../../../../shared/components/AppUserAvatar.vue'

const props = defineProps({
  open: {
    type: Boolean,
    default: false
  },
  title: {
    type: String,
    default: '用户列表'
  },
  items: {
    type: Array,
    default: () => []
  },
  loading: {
    type: Boolean,
    default: false
  },
  loadingMore: {
    type: Boolean,
    default: false
  },
  errorMessage: {
    type: String,
    default: ''
  },
  hasMore: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits(['close', 'load-more'])

const emptyTitle = computed(() => `${props.title}暂时为空`)
const emptyMessage = computed(() => `当前还没有可展示的${props.title.replace('列表', '')}用户。`)

const resolveProfileLink = (item) => {
  const userId = Number(item?.id)
  if (!Number.isInteger(userId) || userId <= 0) {
    return null
  }

  return {
    name: 'UserShowcasePage',
    params: { userId: String(userId) }
  }
}
</script>

<template>
  <Teleport to="body">
    <div
      v-if="open"
      class="fixed inset-0 z-[90] flex items-center justify-center bg-slate-950/35 px-4 py-6"
      @click="emit('close')"
    >
      <div
        class="flex max-h-[82vh] w-full max-w-[680px] flex-col overflow-hidden rounded-[30px] bg-white shadow-2xl shadow-slate-900/15"
        role="dialog"
        aria-modal="true"
        :aria-label="title"
        @click.stop
      >
        <div class="flex items-center justify-between border-b border-slate-100 px-6 py-5">
          <div>
            <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Relation Dialog</p>
            <h3 class="mt-2 text-2xl font-black text-slate-900">{{ title }}</h3>
          </div>
          <button
            type="button"
            class="inline-flex h-11 w-11 items-center justify-center rounded-full bg-slate-100 text-slate-500 transition hover:bg-slate-200 hover:text-slate-900"
            @click="emit('close')"
          >
            <AppIcon name="close" class="text-[20px]" />
          </button>
        </div>

        <div class="min-h-[260px] flex-1 overflow-y-auto px-6 py-5">
          <div v-if="loading" class="space-y-3">
            <div
              v-for="index in 6"
              :key="`relation-loading-${index}`"
              class="h-[82px] animate-pulse rounded-[22px] bg-slate-100"
            ></div>
          </div>

          <AppStateBlock
            v-else-if="errorMessage"
            icon="error"
            title="列表加载失败"
            :message="errorMessage"
          />

          <AppStateBlock
            v-else-if="!items.length"
            icon="groups"
            :title="emptyTitle"
            :message="emptyMessage"
          />

          <div v-else class="space-y-3">
            <template
              v-for="item in items"
              :key="item.id || item.username || item.nickname"
            >
              <RouterLink
                v-if="resolveProfileLink(item)"
                :to="resolveProfileLink(item)"
                class="flex items-center gap-4 rounded-[24px] border border-slate-100 bg-slate-50/85 px-4 py-3.5 transition hover:-translate-y-0.5 hover:border-blue-100 hover:bg-blue-50/75"
                @click="emit('close')"
              >
                <AppUserAvatar
                  :src="item.avatar"
                  :alt="item.nickname"
                  :fallback="item.nickname || item.username || '用户'"
                  class="h-14 w-14 rounded-[18px] text-base shadow-sm shadow-slate-900/5"
                />
                <div class="min-w-0 flex-1">
                  <p class="truncate text-base font-black text-slate-900">{{ item.nickname || '未设置昵称' }}</p>
                  <p class="mt-1 truncate text-sm font-semibold text-slate-500">
                    {{ item.username ? `@${item.username}` : '@未设置用户名' }}
                  </p>
                </div>
              </RouterLink>
              <div
                v-else
                class="flex items-center gap-4 rounded-[24px] border border-slate-100 bg-slate-50/85 px-4 py-3.5"
              >
                <AppUserAvatar
                  :src="item.avatar"
                  :alt="item.nickname"
                  :fallback="item.nickname || item.username || '用户'"
                  class="h-14 w-14 rounded-[18px] text-base shadow-sm shadow-slate-900/5"
                />
                <div class="min-w-0 flex-1">
                  <p class="truncate text-base font-black text-slate-900">{{ item.nickname || '未设置昵称' }}</p>
                  <p class="mt-1 truncate text-sm font-semibold text-slate-500">
                    {{ item.username ? `@${item.username}` : '@未设置用户名' }}
                  </p>
                </div>
              </div>
            </template>

            <div class="pt-2">
              <button
                v-if="hasMore"
                type="button"
                class="inline-flex w-full items-center justify-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-3 text-sm font-bold text-slate-700 transition hover:-translate-y-0.5 disabled:cursor-not-allowed disabled:opacity-60"
                :disabled="loadingMore"
                @click="emit('load-more')"
              >
                <AppIcon name="expand_more" class="text-[18px]" />
                <span>{{ loadingMore ? '加载中...' : '加载更多' }}</span>
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>
  </Teleport>
</template>
