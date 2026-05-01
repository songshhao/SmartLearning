<script setup>
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { getBlockedUsers, unblockUser } from '../../../api/user'
import { useToast } from '../../../composables/useToast'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppStateBlock from '../../../shared/components/AppStateBlock.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'
import AppUserAvatar from '../../../shared/components/AppUserAvatar.vue'

const { success, error: toastError } = useToast()

const loading = ref(true)
const loadingMore = ref(false)
const loadFailed = ref(false)
const errorMessage = ref('')
const blockItems = ref([])
const blockPage = ref(1)
const blockHasMore = ref(false)
const blockTotal = ref(0)
const unblockingId = ref(null)

const summaryText = computed(() => {
  if (!blockTotal.value) {
    return '当前黑名单为空，解除拉黑后对方即可恢复私聊与互动。'
  }

  return `当前共有 ${blockTotal.value} 位用户处于黑名单中，解除后会立即恢复正常私聊。`
})

const normalizeBlockItem = (item = {}) => ({
  id: item.id ?? null,
  avatar: String(item.avatar || ''),
  nickname: String(item.nickname || item.username || '智学用户'),
  username: String(item.username || ''),
  bio: String(item.bio || ''),
  followerCount: Number(item.followerCount || 0),
  followCount: Number(item.followCount || 0)
})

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

const loadBlocklist = async ({ reset = false } = {}) => {
  if (reset) {
    loading.value = true
    loadFailed.value = false
    errorMessage.value = ''
    blockItems.value = []
    blockPage.value = 1
    blockHasMore.value = false
  } else {
    if (loadingMore.value || !blockHasMore.value) {
      return
    }
    loadingMore.value = true
  }

  try {
    const payload = await getBlockedUsers(blockPage.value, 20)
    const nextItems = Array.isArray(payload?.list)
      ? payload.list.map((item) => normalizeBlockItem(item))
      : []

    blockItems.value = reset ? nextItems : [...blockItems.value, ...nextItems]
    blockTotal.value = Number(payload?.total || 0)
    blockHasMore.value = Boolean(payload?.hasMore)
    blockPage.value = Number(payload?.page || blockPage.value) + 1
  } catch (error) {
    loadFailed.value = true
    errorMessage.value = error.message || '黑名单加载失败'
    if (reset) {
      blockItems.value = []
      blockTotal.value = 0
    }
  } finally {
    loading.value = false
    loadingMore.value = false
  }
}

const handleUnblock = async (item) => {
  const targetId = Number(item?.id)
  if (!Number.isInteger(targetId) || targetId <= 0 || unblockingId.value === targetId) {
    return
  }

  unblockingId.value = targetId
  try {
    await unblockUser(item.id)
    blockItems.value = blockItems.value.filter((current) => Number(current.id) !== targetId)
    blockTotal.value = Math.max(0, blockTotal.value - 1)
    success('已解除拉黑，对方私聊权限已恢复')
  } catch (error) {
    toastError(error.message || '解除拉黑失败')
  } finally {
    unblockingId.value = null
  }
}

onMounted(() => {
  loadBlocklist({ reset: true })
})
</script>

<template>
  <section class="mx-auto max-w-[1180px] space-y-6">
    <AppSectionHeading
      eyebrow="Privacy Guard"
      title="黑名单管理"
      description="这里展示你已经拉黑的用户。解除拉黑后，对方会恢复私聊与互动权限。"
    />

    <AppSurfaceCard variant="strong" padding="lg">
      <div class="flex flex-col gap-4 md:flex-row md:items-center md:justify-between">
        <div>
          <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Block List</p>
          <h2 class="mt-2 text-2xl font-black text-slate-900">管理你的社交边界</h2>
          <p class="mt-2 text-sm leading-7 text-slate-500">{{ summaryText }}</p>
        </div>
        <RouterLink
          to="/settings/profile"
          class="inline-flex items-center justify-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2.5 text-sm font-bold text-slate-700 transition hover:-translate-y-0.5"
        >
          <AppIcon name="arrow_back" class="text-[18px]" />
          <span>返回资料设置</span>
        </RouterLink>
      </div>
    </AppSurfaceCard>

    <AppSurfaceCard variant="ghost" padding="lg">
      <div v-if="loading" class="space-y-3">
        <div
          v-for="index in 5"
          :key="`block-loading-${index}`"
          class="h-[100px] animate-pulse rounded-[24px] bg-slate-100"
        ></div>
      </div>

      <AppStateBlock
        v-else-if="loadFailed"
        icon="info"
        title="黑名单加载失败"
        :message="errorMessage || '当前无法读取黑名单列表，请稍后重试。'"
      />

      <AppStateBlock
        v-else-if="!blockItems.length"
        icon="shield"
        title="黑名单当前为空"
        message="你还没有拉黑任何用户，当前社交互动均处于正常状态。"
      />

      <div v-else class="space-y-3">
        <article
          v-for="item in blockItems"
          :key="item.id"
          class="flex flex-col gap-4 rounded-[24px] border border-slate-200 bg-white px-5 py-4 md:flex-row md:items-center md:justify-between"
        >
          <div class="flex min-w-0 items-center gap-4">
            <RouterLink
              v-if="resolveProfileLink(item)"
              :to="resolveProfileLink(item)"
              class="shrink-0"
            >
              <AppUserAvatar
                :src="item.avatar"
                :alt="item.nickname"
                :fallback="item.nickname || item.username || '用户'"
                class="h-14 w-14 rounded-[18px] text-base shadow-sm shadow-slate-900/5"
              />
            </RouterLink>
            <AppUserAvatar
              v-else
              :src="item.avatar"
              :alt="item.nickname"
              :fallback="item.nickname || item.username || '用户'"
              class="h-14 w-14 rounded-[18px] text-base shadow-sm shadow-slate-900/5"
            />

            <div class="min-w-0 flex-1">
              <RouterLink
                v-if="resolveProfileLink(item)"
                :to="resolveProfileLink(item)"
                class="truncate text-base font-black text-slate-900 transition hover:text-blue-600"
              >
                {{ item.nickname || '未设置昵称' }}
              </RouterLink>
              <p v-else class="truncate text-base font-black text-slate-900">
                {{ item.nickname || '未设置昵称' }}
              </p>
              <p class="mt-1 truncate text-sm font-semibold text-slate-500">
                {{ item.username ? `@${item.username}` : '@未设置用户名' }}
              </p>
              <p class="mt-2 text-sm leading-6 text-slate-500">
                {{ item.bio || '这个用户暂未填写个人简介。' }}
              </p>
              <div class="mt-2 flex flex-wrap gap-3 text-xs font-semibold text-slate-400">
                <span>关注 {{ item.followCount }}</span>
                <span>粉丝 {{ item.followerCount }}</span>
              </div>
            </div>
          </div>

          <button
            type="button"
            class="inline-flex items-center justify-center gap-2 rounded-full border border-slate-200 bg-slate-900 px-4 py-2.5 text-sm font-bold text-white transition hover:-translate-y-0.5 disabled:cursor-not-allowed disabled:opacity-60"
            :disabled="unblockingId === item.id"
            @click="handleUnblock(item)"
          >
            <AppIcon name="shield" class="text-[18px]" />
            <span>{{ unblockingId === item.id ? '解除中...' : '解除拉黑' }}</span>
          </button>
        </article>

        <div v-if="blockHasMore" class="pt-2">
          <button
            type="button"
            class="inline-flex w-full items-center justify-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-3 text-sm font-bold text-slate-700 transition hover:-translate-y-0.5 disabled:cursor-not-allowed disabled:opacity-60"
            :disabled="loadingMore"
            @click="loadBlocklist()"
          >
            <AppIcon name="expand_more" class="text-[18px]" />
            <span>{{ loadingMore ? '加载中...' : '加载更多' }}</span>
          </button>
        </div>
      </div>
    </AppSurfaceCard>
  </section>
</template>
