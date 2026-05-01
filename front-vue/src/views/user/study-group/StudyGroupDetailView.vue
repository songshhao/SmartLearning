<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { useToast } from '../../../composables/useToast'
import { searchUsers } from '../../../api/user'
import { getStudyGroupDetail, inviteStudyGroupMember, joinStudyGroup, leaveStudyGroup, removeStudyGroupMember } from '../../../shared/api/studyGroup'
import AppUserAvatar from '../../../shared/components/AppUserAvatar.vue'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'
import { getAvatarFallback } from '../shared/session'

const router = useRouter()
const route = useRoute()
const { success, info } = useToast()

const detail = ref(null)
const loading = ref(true)
const joining = ref(false)
const leaving = ref(false)
const removeMemberLoadingId = ref(null)
const inviteKeyword = ref('')
const inviteSearching = ref(false)
const inviteLoadingUserId = ref(null)
const inviteCandidates = ref([])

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

const normalizeDetail = (payload = {}) => {
  const nextGroupId = Number(payload.groupId || payload.id || route.params.groupId || 0)
  const joined = payload.joined === true
  const memberCount = Number(payload.memberCount || 0)
  const onlineCount = Number(payload.onlineCount ?? Math.min(memberCount, 12))

  return {
    ...payload,
    groupId: nextGroupId,
    id: nextGroupId,
    ownerId: Number(payload.ownerId || 0),
    isOwner: payload.isOwner === true,
    name: payload.name || '学习小组',
    summary: payload.summary || '暂无小组简介',
    notice: payload.notice || '暂无群公告',
    category: payload.category || '学习社群',
    joined,
    memberCount,
    onlineCount,
    memberCountLabel: payload.memberCountLabel || `${memberCount} 位成员`,
    onlineCountLabel: payload.onlineCountLabel || `${onlineCount} 位成员在线`,
    tags: Array.isArray(payload.tags) ? payload.tags : [],
    memberHighlights:
      Array.isArray(payload.memberHighlights)
        ? payload.memberHighlights.map((member) => ({
          ...member,
          username: member.username || '',
          role: member.role || '学习伙伴'
        }))
        : [],
    actionLabel: payload.actionLabel || (joined ? '进入讨论' : '立即加入'),
    accent: resolveAccentClass(payload.accent, joined)
  }
}

const loadDetail = async () => {
  const groupId = Number(route.params.groupId || 0)
  loading.value = true

  try {
    const detailPayload = await getStudyGroupDetail(groupId)
    detail.value = normalizeDetail(detailPayload)
  } catch (error) {
    detail.value = null
    info(error.message || '加载学习小组详情失败')
  } finally {
    loading.value = false
  }
}

const joinCurrentGroup = async () => {
  if (!detail.value || detail.value.joined) {
    return
  }

  joining.value = true
  try {
    const payload = await joinStudyGroup(detail.value.groupId)
    detail.value = {
      ...detail.value,
      joined: true,
      memberCount: Number(payload?.memberCount ?? detail.value.memberCount + 1),
      memberCountLabel:
        payload?.memberCountLabel || `${Number(payload?.memberCount ?? detail.value.memberCount + 1)} 位成员`,
      actionLabel: payload?.actionLabel || '进入讨论'
    }
    success(`已加入「${detail.value.name}」`)
  } catch (error) {
    info(error.message || '加入学习小组失败')
  } finally {
    joining.value = false
  }
}

const leaveCurrentGroup = async () => {
  if (!detail.value?.joined || detail.value?.isOwner) {
    return
  }

  leaving.value = true
  try {
    await leaveStudyGroup(detail.value.groupId)
    success(`已退出「${detail.value.name}」`)
    router.push('/groups')
  } catch (error) {
    info(error.message || '退出学习小组失败')
  } finally {
    leaving.value = false
  }
}

const removeGroupMember = async (member) => {
  if (!detail.value?.isOwner || !member?.userId || member.userId === detail.value.ownerId) {
    return
  }

  removeMemberLoadingId.value = member.userId
  try {
    const payload = await removeStudyGroupMember(detail.value.groupId, member.userId)
    detail.value = {
      ...detail.value,
      memberCount: Number(payload?.memberCount ?? detail.value.memberCount),
      memberCountLabel: payload?.memberCountLabel || detail.value.memberCountLabel,
      memberHighlights: detail.value.memberHighlights.filter((item) => item.userId !== member.userId)
    }
    success(`已将 ${member.nickname || member.username || '该成员'} 移出小组`)
  } catch (error) {
    info(error.message || '移出成员失败')
  } finally {
    removeMemberLoadingId.value = null
  }
}

const searchInviteCandidates = async () => {
  const keyword = String(inviteKeyword.value || '').trim()
  if (!detail.value?.isOwner || !keyword) {
    inviteCandidates.value = []
    return
  }

  inviteSearching.value = true
  try {
    const result = await searchUsers(keyword)
    const currentMemberIds = new Set((detail.value?.memberHighlights || []).map((item) => Number(item.userId || 0)))
    inviteCandidates.value = Array.isArray(result)
      ? result.filter((item) => {
        const userId = Number(item.id || 0)
        return userId > 0 && !currentMemberIds.has(userId)
      })
      : []
  } catch (error) {
    inviteCandidates.value = []
    info(error.message || '搜索用户失败')
  } finally {
    inviteSearching.value = false
  }
}

const inviteMemberToGroup = async (candidate) => {
  if (!detail.value?.isOwner || !candidate?.id) {
    return
  }

  inviteLoadingUserId.value = candidate.id
  try {
    const payload = await inviteStudyGroupMember(detail.value.groupId, candidate.id)
    const nextMember = payload?.member
      ? {
        ...candidate,
        ...payload.member
      }
      : {
        userId: candidate.id,
        nickname: candidate.nickname || candidate.username || '学习伙伴',
        username: candidate.username || '',
        avatar: candidate.avatar || null,
        role: '学习伙伴'
      }

    detail.value = {
      ...detail.value,
      memberCount: Number(payload?.memberCount ?? detail.value.memberCount + 1),
      memberCountLabel: payload?.memberCountLabel || `${Number(payload?.memberCount ?? detail.value.memberCount + 1)} 位成员`,
      memberHighlights: [nextMember, ...(detail.value.memberHighlights || [])].slice(0, 8)
    }
    inviteCandidates.value = inviteCandidates.value.filter((item) => item.id !== candidate.id)
    success(`已邀请 ${candidate.nickname || candidate.username || '该用户'} 加入小组`)
  } catch (error) {
    info(error.message || '邀请成员失败')
  } finally {
    inviteLoadingUserId.value = null
  }
}

const quickFacts = computed(() => {
  if (!detail.value) {
    return []
  }

  return [
    {
      label: '成员规模',
      value: detail.value.memberCountLabel
    },
    {
      label: '当前在线',
      value: detail.value.onlineCountLabel
    },
    {
      label: '最近状态',
      value: detail.value.actionLabel
    }
  ]
})

const resolveMemberLink = (member) => (
  member?.userId ? `/users/${member.userId}` : '/groups'
)

watch(
  () => route.params.groupId,
  () => {
    inviteKeyword.value = ''
    inviteCandidates.value = []
    loadDetail()
  }
)

onMounted(loadDetail)
</script>

<template>
  <section class="mx-auto max-w-[1440px] space-y-6">
    <AppSectionHeading
      eyebrow="Study Group Detail"
      :title="detail?.name || '学习小组详情'"
      :description="detail?.summary || '对照 new-front 的三栏社群原型，把群公告与成员协作整理成单独详情页。'"
    >
      <template #actions>
        <RouterLink
          to="/groups"
          class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600 hover:-translate-y-0.5"
        >
          <AppIcon name="arrow_back" class="text-[18px]" />
          <span>返回列表</span>
        </RouterLink>
        <RouterLink
          v-if="detail?.joined"
          :to="`/messages?kind=group&id=${detail.groupId}`"
          class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-4 py-2 text-sm font-black text-white hover:-translate-y-0.5"
        >
          <AppIcon name="forum" class="text-[18px]" />
          <span>进入讨论</span>
        </RouterLink>
        <button
          v-if="detail?.joined && !detail?.isOwner"
          type="button"
          class="inline-flex items-center gap-2 rounded-full border border-rose-200 bg-rose-50 px-4 py-2 text-sm font-black text-rose-600 hover:-translate-y-0.5"
          :disabled="leaving"
          @click="leaveCurrentGroup"
        >
          <AppIcon name="logout" class="text-[18px]" />
          <span>{{ leaving ? '退出中...' : '退出群聊' }}</span>
        </button>
        <button
          v-if="!detail?.joined"
          type="button"
          class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-4 py-2 text-sm font-black text-white hover:-translate-y-0.5"
          :disabled="joining"
          @click="joinCurrentGroup"
        >
          <AppIcon name="group_add" class="text-[18px]" />
          <span>{{ joining ? '加入中...' : '立即加入' }}</span>
        </button>
      </template>
    </AppSectionHeading>

    <div v-if="loading" class="grid gap-6 xl:grid-cols-[minmax(0,1fr)_320px]">
      <div class="h-[520px] animate-pulse rounded-[32px] bg-slate-100"></div>
      <div class="h-[520px] animate-pulse rounded-[32px] bg-slate-100"></div>
    </div>

    <template v-else-if="detail">
      <div class="grid gap-6 xl:grid-cols-[minmax(0,1fr)_320px]">
        <div class="space-y-6">
          <AppSurfaceCard variant="strong" padding="xl" class="space-y-6 overflow-hidden">
            <div class="rounded-[28px] bg-gradient-to-br p-7 text-white" :class="detail.accent">
              <div class="space-y-5">
                <div class="flex flex-wrap items-center gap-3 text-xs font-black uppercase tracking-[0.28em] text-white/70">
                  <span>{{ detail.category }}</span>
                  <span>{{ detail.memberCountLabel }}</span>
                  <span>{{ detail.onlineCountLabel }}</span>
                </div>

                <div class="space-y-3">
                  <h3 class="text-3xl font-black tracking-tight">{{ detail.name }}</h3>
                  <p class="max-w-3xl text-sm leading-7 text-white/82">{{ detail.summary }}</p>
                </div>

                <div class="flex flex-wrap gap-2">
                  <span
                    v-for="tag in detail.tags"
                    :key="tag"
                    class="rounded-full border border-white/18 bg-white/12 px-3 py-1 text-xs font-semibold text-white"
                  >
                    {{ tag }}
                  </span>
                </div>
              </div>
            </div>

            <div class="grid gap-4 md:grid-cols-3">
              <div
                v-for="fact in quickFacts"
                :key="fact.label"
                class="rounded-[24px] border border-slate-100 bg-slate-50/80 p-4"
              >
                <p class="text-xs font-semibold text-slate-400">{{ fact.label }}</p>
                <p class="mt-2 text-lg font-black text-slate-900">{{ fact.value }}</p>
              </div>
            </div>
          </AppSurfaceCard>

        </div>

        <div class="space-y-6">
          <AppSurfaceCard variant="strong" padding="lg" class="space-y-4">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Notice</p>
              <h3 class="mt-2 text-xl font-black text-slate-900">群公告</h3>
            </div>
            <div class="rounded-[24px] bg-orange-50/80 p-4 text-sm leading-7 text-slate-600">
              {{ detail.notice }}
            </div>
          </AppSurfaceCard>

          <AppSurfaceCard variant="strong" padding="lg" class="space-y-4">
            <div class="flex items-center justify-between">
              <div>
                <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Members</p>
                <h3 class="mt-2 text-xl font-black text-slate-900">{{ detail.isOwner ? '成员管理' : '核心成员' }}</h3>
              </div>
              <span class="rounded-full bg-slate-100 px-3 py-1 text-xs font-black text-slate-500">
                {{ detail.memberCount }} 人
              </span>
            </div>

            <div v-if="detail?.isOwner" class="space-y-3 rounded-[24px] border border-slate-100 bg-slate-50/70 p-4">
              <div class="flex flex-col gap-3 md:flex-row">
                <input
                  v-model="inviteKeyword"
                  type="text"
                  class="min-w-0 flex-1 rounded-[18px] border border-slate-200 bg-white px-4 py-2.5 text-sm font-medium text-slate-700 outline-none"
                  placeholder="搜索用户名或昵称，拉人进组"
                  @keydown.enter.prevent="searchInviteCandidates"
                >
                <button
                  type="button"
                  class="inline-flex items-center justify-center gap-2 rounded-full bg-slate-900 px-4 py-2.5 text-sm font-black text-white disabled:cursor-not-allowed disabled:opacity-60"
                  :disabled="inviteSearching || !String(inviteKeyword || '').trim()"
                  @click="searchInviteCandidates"
                >
                  <AppIcon name="search" class="text-[16px]" />
                  <span>{{ inviteSearching ? '搜索中...' : '搜索成员' }}</span>
                </button>
              </div>

              <div v-if="inviteCandidates.length" class="space-y-2">
                <div
                  v-for="candidate in inviteCandidates"
                  :key="candidate.id"
                  class="flex items-center gap-3 rounded-[18px] bg-white px-3 py-2.5"
                >
                  <AppUserAvatar
                    :src="candidate.avatar"
                    :alt="candidate.nickname || candidate.username || '用户头像'"
                    :fallback="getAvatarFallback({ nickname: candidate.nickname || candidate.username || '用户' })"
                    class="h-10 w-10 shrink-0 text-sm font-black"
                  />
                  <div class="min-w-0 flex-1">
                    <p class="truncate text-sm font-black text-slate-900">{{ candidate.nickname || '未命名用户' }}</p>
                    <p class="truncate text-xs text-slate-500">@{{ candidate.username || 'unknown' }}</p>
                  </div>
                  <button
                    type="button"
                    class="inline-flex items-center gap-1.5 rounded-full border border-blue-200 bg-blue-50 px-3 py-1.5 text-xs font-bold text-blue-600"
                    :disabled="inviteLoadingUserId === candidate.id"
                    @click="inviteMemberToGroup(candidate)"
                  >
                    <AppIcon name="group_add" class="text-[14px]" />
                    <span>{{ inviteLoadingUserId === candidate.id ? '邀请中...' : '拉进小组' }}</span>
                  </button>
                </div>
              </div>

              <p v-else-if="inviteKeyword && !inviteSearching" class="text-xs leading-6 text-slate-500">
                暂时没有可邀请的搜索结果，可能对方已经在组内，或者关键字还不够准确。
              </p>
            </div>

            <div class="space-y-3">
              <div
                v-for="member in detail.memberHighlights"
                :key="member.userId"
                class="flex items-center gap-3 rounded-[22px] border border-slate-100 bg-white p-3 transition hover:-translate-y-0.5 hover:border-slate-200"
              >
                <RouterLink
                  :to="resolveMemberLink(member)"
                  class="flex min-w-0 flex-1 items-center gap-3"
                >
                  <AppUserAvatar
                    :src="member.avatar"
                    :alt="member.nickname || member.username || '成员头像'"
                    :fallback="getAvatarFallback({ nickname: member.nickname || member.username || '成员' })"
                    class="h-11 w-11 shrink-0 text-sm font-black"
                  />
                  <div class="min-w-0">
                    <p class="truncate text-sm font-black text-slate-900">{{ member.nickname }}</p>
                    <p class="truncate text-xs text-slate-500">
                      {{ member.role || '学习伙伴' }}<span v-if="member.username"> · @{{ member.username }}</span>
                    </p>
                  </div>
                </RouterLink>
                <button
                  v-if="detail?.isOwner && member.userId !== detail.ownerId"
                  type="button"
                  class="inline-flex items-center gap-1.5 rounded-full border border-rose-200 bg-rose-50 px-3 py-1.5 text-xs font-bold text-rose-600"
                  :disabled="removeMemberLoadingId === member.userId"
                  @click.prevent="removeGroupMember(member)"
                >
                  <AppIcon name="close" class="text-[14px]" />
                  <span>{{ removeMemberLoadingId === member.userId ? '移出中...' : '移出小组' }}</span>
                </button>
                <div
                  v-else
                  class="inline-flex items-center gap-1 rounded-full bg-slate-100 px-3 py-1 text-[11px] font-bold text-slate-500"
                >
                  <span>{{ member.role || '学习伙伴' }}</span>
                </div>
              </div>
            </div>
          </AppSurfaceCard>

          <AppSurfaceCard variant="ghost" padding="lg" class="space-y-4">
            <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Action</p>
            <p class="text-sm leading-7 text-slate-500">
              如果你已经加入，可以直接进入消息中心继续互动；如果还没加入，先完成入组再在消息页持续跟进讨论。
            </p>
            <RouterLink
              :to="detail.joined ? `/messages?kind=group&id=${detail.groupId}` : `/groups`"
              class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-4 py-2 text-sm font-black text-white hover:-translate-y-0.5"
            >
              <AppIcon :name="detail.joined ? 'forum' : 'groups'" class="text-[18px]" />
              <span>{{ detail.joined ? '打开消息中心' : '继续浏览小组' }}</span>
            </RouterLink>
          </AppSurfaceCard>
        </div>
      </div>
    </template>

    <AppSurfaceCard v-else variant="ghost" padding="xl" class="text-center">
      <p class="text-lg font-black text-slate-900">暂时没有找到这个学习小组</p>
      <p class="mt-3 text-sm text-slate-500">可以先返回列表重新选择，或者稍后再试。</p>
    </AppSurfaceCard>
  </section>
</template>
