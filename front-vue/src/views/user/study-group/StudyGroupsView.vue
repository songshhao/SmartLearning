<script setup>
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { useToast } from '../../../composables/useToast'
import { getStudyGroupList, joinStudyGroup } from '../../../shared/api/studyGroup'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppStateBlock from '../../../shared/components/AppStateBlock.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'

const { success, info } = useToast()

const groups = ref([])
const loading = ref(true)
const joiningId = ref(null)
const ACTIVE_GROUP_WINDOW = 24 * 60 * 60 * 1000

const resolveAccentClass = (accent, joined = false) => {
  const key = String(accent || '').trim().toLowerCase()
  if (key.includes('from-')) {
    return accent
  }

  const classMap = {
    blue: 'from-blue-600 via-blue-500 to-cyan-500',
    cyan: 'from-cyan-500 via-sky-500 to-blue-500',
    orange: 'from-orange-500 via-amber-500 to-pink-500',
    slate: 'from-slate-700 via-slate-800 to-slate-900',
    purple: 'from-violet-600 via-purple-500 to-fuchsia-500'
  }

  return classMap[key] || (joined ? classMap.blue : classMap.slate)
}

const resolveTimeValue = (value) => {
  if (!value) {
    return 0
  }

  const timestamp = new Date(value).getTime()
  return Number.isFinite(timestamp) ? timestamp : 0
}

const normalizeGroup = (item = {}, index = 0) => {
  const nextGroupId = item.groupId || item.id || `group-${index + 1}`
  const joined = item.joined === true
  const memberCount = Number(item.memberCount || 0)
  const onlineCount = Number(item.onlineCount ?? Math.min(memberCount, 12))

  return {
    ...item,
    groupId: nextGroupId,
    id: nextGroupId,
    name: item.name || '未命名小组',
    summary: item.summary || '暂无小组简介',
    notice: item.notice || '暂无公告',
    category: item.category || '学习社群',
    joined,
    memberCount,
    onlineCount,
    lastActivityAt: resolveTimeValue(item.lastMessageTime),
    memberCountLabel: item.memberCountLabel || `${memberCount} 位成员`,
    onlineCountLabel: item.onlineCountLabel || `${onlineCount} 位成员在线`,
    tags: Array.isArray(item.tags) ? item.tags : [],
    accent: resolveAccentClass(item.accent, joined),
    actionLabel: item.actionLabel || (joined ? '进入讨论' : '立即加入'),
    lastMessage: item.lastMessage || '欢迎进入新的学习小组讨论。',
    lastMessageTimeLabel: item.lastMessageTimeLabel || '暂无动态'
  }
}

const loadGroups = async () => {
  loading.value = true
  try {
    const payload = await getStudyGroupList()
    groups.value = Array.isArray(payload)
      ? payload
        .map((item, index) => normalizeGroup(item, index))
        .filter((item) => item.memberCount > 0)
      : []
  } catch (error) {
    groups.value = []
    info(error.message || '加载学习小组失败')
  } finally {
    loading.value = false
  }
}

const joinGroup = async (group) => {
  if (!group || group.joined) {
    return
  }

  joiningId.value = group.groupId
  try {
    const payload = await joinStudyGroup(group.groupId)
    const memberCount = Number(payload?.memberCount ?? group.memberCount + 1)
    Object.assign(group, {
      joined: true,
      memberCount,
      memberCountLabel: payload?.memberCountLabel || `${memberCount} 位成员`,
      actionLabel: payload?.actionLabel || '进入讨论'
    })
    success(`已加入「${group.name}」`)
  } catch (error) {
    info(error.message || '加入学习小组失败')
  } finally {
    joiningId.value = null
  }
}

const joinedGroups = computed(() => groups.value.filter((item) => item.joined))
const discoverGroups = computed(() => groups.value.filter((item) => !item.joined))
const activeGroupsCount = computed(() => groups.value.filter((item) => {
  if (!item.lastActivityAt) {
    return false
  }
  return Date.now() - item.lastActivityAt <= ACTIVE_GROUP_WINDOW
}).length)

const featuredGroup = computed(() => {
  if (!groups.value.length) {
    return null
  }

  return [...groups.value].sort((left, right) => {
    if (left.joined !== right.joined) {
      return Number(left.joined) - Number(right.joined)
    }
    if (left.lastActivityAt !== right.lastActivityAt) {
      return right.lastActivityAt - left.lastActivityAt
    }
    return (right.memberCount || 0) - (left.memberCount || 0)
  })[0]
})

const featuredGroupBadge = computed(() => (discoverGroups.value.length ? '推荐小组' : '活跃小组'))
const featuredGroupAccent = computed(() => resolveAccentClass('blue', true))

const quickStats = computed(() => ([
  {
    label: '已加入小组',
    value: joinedGroups.value.length,
    hint: '已参与的讨论空间',
    to: joinedGroups.value.length ? '/messages?tab=group' : '/groups'
  },
  {
    label: '24h 活跃',
    value: activeGroupsCount.value,
    hint: '最近 24 小时内有新发言',
    to: '/messages?tab=group'
  }
]))

const resolveQuickStatLink = (stat) => stat?.to || '/groups'

const primaryActionTo = (group) => (
  group?.joined
    ? `/messages?kind=group&id=${group.groupId}`
    : `/groups/${group?.groupId}`
)

const primaryActionLabel = (group) => (group?.joined ? '进入讨论' : '查看详情')
const resolveFeaturedDetailLink = (group) => `/groups/${group?.groupId || ''}`

onMounted(loadGroups)
</script>

<template>
  <section class="mx-auto max-w-[1360px] space-y-5">
    <AppSectionHeading
      eyebrow="Study Groups"
      title="学习小组"
      description="按 new-front 的社群氛围重构为真实用户端页面：先看已加入小组，再挑适合自己的方向加入讨论。"
    >
      <template #actions>
        <RouterLink
          to="/messages"
          class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600 hover:-translate-y-0.5"
        >
          <AppIcon name="chat_bubble" class="text-[18px]" />
          <span>消息中心</span>
        </RouterLink>
      </template>
    </AppSectionHeading>

    <div v-if="loading" class="grid items-start gap-5 xl:grid-cols-[minmax(0,1.45fr)_320px]">
      <div class="h-[236px] animate-pulse rounded-[24px] bg-slate-100"></div>
      <div class="h-[236px] animate-pulse rounded-[24px] bg-slate-100"></div>
    </div>

    <template v-else-if="groups.length">
      <div class="grid items-start gap-5 xl:grid-cols-[minmax(0,1.45fr)_320px]">
        <div class="space-y-3">
          <div
            v-if="featuredGroup"
            class="self-start overflow-hidden rounded-[24px] border border-slate-200 bg-white"
          >
          <div
            class="space-y-4 bg-gradient-to-br px-5 py-3 md:px-6 md:py-4"
            :class="featuredGroupAccent"
          >
            <div class="flex items-start justify-between gap-3">
              <div class="space-y-2.5">
                <div class="flex flex-wrap items-center gap-2">
                  <span class="rounded-full border border-white/16 bg-black/18 px-3 py-1 text-[10px] font-black uppercase tracking-[0.16em] text-white">
                      {{ featuredGroupBadge }}
                  </span>
                    <span class="rounded-full border border-white/16 bg-white/12 px-3 py-1 text-[11px] font-semibold text-white/84">
                      {{ featuredGroup.category }}
                    </span>
                  </div>

                  <div class="space-y-1.5">
                    <h3 class="text-[24px] font-black tracking-tight text-white md:text-[26px]">
                      <RouterLink
                        :to="resolveFeaturedDetailLink(featuredGroup)"
                        class="transition hover:text-white/80"
                      >
                        {{ featuredGroup.name }}
                      </RouterLink>
                    </h3>
                    <p class="max-w-3xl overflow-hidden text-[13px] leading-5 text-white/80 [display:-webkit-box] [-webkit-box-orient:vertical] [-webkit-line-clamp:2] md:text-sm">
                      {{ featuredGroup.summary }}
                    </p>
                  </div>
                </div>

                <div
                  class="hidden h-10 w-10 shrink-0 items-center justify-center rounded-[14px] border border-white/14 bg-black/16 text-white md:flex"
                >
                  <AppIcon name="groups" class="text-[20px]" />
                </div>
              </div>

              <div v-if="featuredGroup.tags.length" class="flex flex-wrap gap-2">
                <span
                  v-for="tag in featuredGroup.tags.slice(0, 3)"
                  :key="tag"
                  class="rounded-full border border-white/14 bg-white/12 px-3 py-1 text-[11px] font-semibold text-white/82"
                >
                  {{ tag }}
                </span>
              </div>

              <div class="grid gap-2.5 md:grid-cols-[136px_136px_minmax(0,1fr)]">
                <div class="rounded-[16px] border border-white/12 bg-black/12 px-3.5 py-2">
                  <p class="text-[10px] font-black uppercase tracking-[0.16em] text-white/56">成员规模</p>
                  <p class="mt-1 text-[13px] font-black text-white md:text-sm">{{ featuredGroup.memberCountLabel }}</p>
                </div>
                <div class="rounded-[16px] border border-white/12 bg-black/12 px-3.5 py-2">
                  <p class="text-[10px] font-black uppercase tracking-[0.16em] text-white/56">在线状态</p>
                  <p class="mt-1 text-[13px] font-black text-white md:text-sm">{{ featuredGroup.onlineCountLabel }}</p>
                </div>
                <div class="rounded-[16px] border border-white/12 bg-black/12 px-3.5 py-2">
                  <div class="flex items-center justify-between gap-3">
                    <p class="text-[10px] font-black uppercase tracking-[0.16em] text-white/56">最新动态</p>
                    <span class="text-[11px] font-semibold text-white/60">
                      {{ featuredGroup.lastMessageTimeLabel }}
                    </span>
                  </div>
                  <p class="mt-1 truncate text-[13px] text-white/82 md:text-sm">
                    {{ featuredGroup.lastMessage }}
                  </p>
                </div>
              </div>

              <div class="flex flex-wrap gap-2.5">
                <RouterLink
                  :to="primaryActionTo(featuredGroup)"
                  class="inline-flex items-center gap-2 rounded-full bg-white px-4 py-2 text-sm font-black text-slate-900 hover:-translate-y-0.5"
                >
                  <AppIcon name="forum" class="text-[18px]" />
                  <span>{{ primaryActionLabel(featuredGroup) }}</span>
                </RouterLink>
                <button
                  v-if="!featuredGroup.joined"
                  type="button"
                  class="inline-flex items-center gap-2 rounded-full border border-white/18 bg-white/10 px-4 py-2 text-sm font-black text-white hover:-translate-y-0.5 hover:bg-white/14"
                  :disabled="joiningId === featuredGroup.groupId"
                  @click="joinGroup(featuredGroup)"
                >
                  <AppIcon name="group_add" class="text-[18px]" />
                  <span>{{ joiningId === featuredGroup.groupId ? '加入中...' : '立即加入' }}</span>
                </button>
              </div>
            </div>
          </div>

          <div class="space-y-4" v-if="joinedGroups.length">
            <div class="flex items-center justify-between">
              <div>
                <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Joined</p>
                <h3 class="mt-2 text-2xl font-black text-slate-900">我已加入的小组</h3>
              </div>
              <span class="rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-500">
                {{ joinedGroups.length }} 个进行中
              </span>
            </div>

            <div class="grid gap-4 xl:grid-cols-2">
              <AppSurfaceCard
                v-for="group in joinedGroups"
                :key="group.groupId"
                as="article"
                variant="strong"
                padding="lg"
                hoverable
                class="space-y-4"
              >
                <div class="flex items-start gap-4">
                  <div
                    class="flex h-14 w-14 shrink-0 items-center justify-center rounded-[18px] bg-gradient-to-br text-white"
                    :class="group.accent"
                  >
                    <AppIcon name="groups" class="text-[22px]" />
                  </div>

                  <div class="min-w-0 flex-1">
                    <div class="flex flex-wrap items-center gap-2">
                      <p class="text-[11px] font-black uppercase tracking-[0.24em] text-slate-400">{{ group.category }}</p>
                      <span class="rounded-full bg-blue-50 px-3 py-1 text-xs font-black text-blue-600">已加入</span>
                    </div>
                    <h4 class="mt-2 truncate text-xl font-black text-slate-900">{{ group.name }}</h4>
                    <p class="mt-2 text-sm leading-6 text-slate-500">{{ group.summary }}</p>
                  </div>
                </div>

                <div v-if="group.tags.length" class="flex flex-wrap gap-2">
                  <span
                    v-for="tag in group.tags.slice(0, 4)"
                    :key="tag"
                    class="rounded-full bg-slate-100 px-3 py-1 text-xs font-semibold text-slate-500"
                  >
                    {{ tag }}
                  </span>
                </div>

                <div class="grid gap-3 sm:grid-cols-2">
                  <div class="rounded-[20px] bg-slate-50 px-4 py-3">
                    <p class="text-xs font-semibold text-slate-400">成员规模</p>
                    <p class="mt-2 text-sm font-black text-slate-900">{{ group.memberCountLabel }}</p>
                  </div>
                  <div class="rounded-[20px] bg-slate-50 px-4 py-3">
                    <p class="text-xs font-semibold text-slate-400">最新动态</p>
                    <p class="mt-2 text-sm font-black text-slate-900">{{ group.lastMessageTimeLabel }}</p>
                  </div>
                </div>

                <div class="flex flex-wrap gap-3">
                  <RouterLink
                    :to="`/messages?kind=group&id=${group.groupId}`"
                    class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-4 py-2 text-sm font-black text-white hover:-translate-y-0.5"
                  >
                    <AppIcon name="forum" class="text-[18px]" />
                    <span>进入讨论</span>
                  </RouterLink>
                  <RouterLink
                    :to="`/groups/${group.groupId}`"
                    class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600 hover:-translate-y-0.5"
                  >
                    <AppIcon name="visibility" class="text-[18px]" />
                    <span>查看详情</span>
                  </RouterLink>
                </div>
              </AppSurfaceCard>
            </div>
          </div>
        </div>

        <div>
          <AppSurfaceCard variant="strong" padding="lg" class="flex flex-col space-y-2.5">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Quick Stats</p>
              <h3 class="mt-1 text-[17px] font-black text-slate-900">加入节奏总览</h3>
            </div>

            <div class="grid gap-2.5">
              <RouterLink
                v-for="stat in quickStats"
                :key="stat.label"
                :to="resolveQuickStatLink(stat)"
                class="rounded-[18px] border border-slate-100 bg-slate-50/90 px-4 py-2.5 transition hover:-translate-y-0.5 hover:border-slate-200"
              >
                <p class="text-[11px] font-black uppercase tracking-[0.18em] text-slate-400">{{ stat.label }}</p>
                <div class="mt-1 flex items-end justify-between gap-3">
                  <p class="text-[24px] font-black text-slate-900">{{ stat.value }}</p>
                  <AppIcon name="arrow_outward" class="text-[18px] text-slate-300" />
                </div>
                <p class="mt-0.5 text-[12px] text-slate-500">{{ stat.hint }}</p>
              </RouterLink>
            </div>

            <div class="mt-auto rounded-[16px] bg-slate-50 px-4 py-2.5 text-[13px] leading-5 text-slate-500">
              这里现在只保留真实有意义的 2 个指标：已加入数量，以及最近 24 小时内仍在发言的小组数量。
            </div>
          </AppSurfaceCard>
        </div>
      </div>
    </template>

    <AppSurfaceCard v-else variant="strong" padding="xl">
      <AppStateBlock
        icon="groups"
        title="暂时没有可展示的学习小组"
        message="当前学习小组列表还没有返回数据，可以稍后刷新或先去消息中心看看。"
        action-label="打开消息中心"
        @action="$router.push('/messages')"
      />
    </AppSurfaceCard>
  </section>
</template>
