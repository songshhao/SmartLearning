<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { getUserFollowers, getUserFollowing, updateNickname, updateProfile, updateUsername } from '../../../api/user'
import { useToast } from '../../../composables/useToast'
import { uploadAvatarImage } from '../../../shared/api/upload'
import AppUserAvatar from '../../../shared/components/AppUserAvatar.vue'
import { getProfileSettingsOverview } from '../../../shared/api/userExperience'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppStateBlock from '../../../shared/components/AppStateBlock.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'
import UserRelationDialog from './components/UserRelationDialog.vue'
import { getAvatarFallback, readStoredUser, storeUserProfile } from '../shared/session'

const { success, error: toastError } = useToast()
const route = useRoute()
const router = useRouter()

const createEmptySecurityPanel = () => ({
  title: '安全面板',
  status: '暂无数据',
  summary: '这里会展示账号安全相关的真实信息。',
  facts: [],
  note: ''
})

const createEmptyOverview = () => ({
  profile: {
    userId: null,
    username: '',
    nickname: '智学体验官',
    avatar: '',
    headline: '内容创作者',
    bio: '',
    gender: '保密',
    birthday: '',
    province: '',
    city: '',
    district: '',
    location: '',
    usernameNextEditableAt: '',
    nicknameNextEditableAt: '',
    stats: []
  },
  interestTags: [],
  securityCards: [],
  securityPanels: {
    email: createEmptySecurityPanel(),
    password: createEmptySecurityPanel(),
    devices: createEmptySecurityPanel()
  }
})

const formatLocationLabel = (province = '', city = '', district = '') =>
  [province, city, district].map((item) => String(item || '').trim()).filter(Boolean).join(' ')

const saving = ref(false)
const loading = ref(true)
const loadFailed = ref(false)
const overview = ref(createEmptyOverview())
const regionTree = ref([])
const form = ref({
  avatar: '',
  username: '',
  nickname: '',
  headline: '',
  gender: '保密',
  birthday: '',
  province: '',
  city: '',
  district: '',
  bio: ''
})
const lastSaved = ref({
  avatar: '',
  username: '',
  nickname: '',
  headline: '',
  gender: '保密',
  birthday: '',
  province: '',
  city: '',
  district: '',
  bio: ''
})

const avatarFallback = ref('智')
const validSecurityPanels = ['email', 'password', 'devices']
const activeSecurityPanel = ref('email')
const relationDialogOpen = ref(false)
const relationDialogType = ref('following')
const relationDialogItems = ref([])
const relationDialogLoading = ref(false)
const relationDialogLoadingMore = ref(false)
const relationDialogError = ref('')
const relationDialogPage = ref(1)
const relationDialogHasMore = ref(false)

const normalizeSecurityPanel = (panel) => {
  const nextPanel = String(panel || '').trim()
  return validSecurityPanels.includes(nextPanel) ? nextPanel : 'email'
}

const resolveSecurityPanel = (item) => {
  const nextKey = String(item?.key || '').trim()
  return validSecurityPanels.includes(nextKey) ? nextKey : 'email'
}

const buildSecurityPanelLink = (panel) => ({
  path: route.path,
  query: {
    ...route.query,
    panel: normalizeSecurityPanel(panel)
  }
})

const activeSecurityCard = computed(
  () => overview.value.securityPanels[activeSecurityPanel.value] || createEmptySecurityPanel()
)
const provinceOptions = computed(() => regionTree.value)
const cityOptions = computed(() => {
  const selectedProvince = regionTree.value.find((item) => item.name === form.value.province)
  return Array.isArray(selectedProvince?.children) ? selectedProvince.children : []
})
const districtOptions = computed(() => {
  const selectedCity = cityOptions.value.find((item) => item.name === form.value.city)
  return Array.isArray(selectedCity?.children) ? selectedCity.children : []
})
const profileStats = computed(() => overview.value.profile.stats || [])
const formatEditableDateLabel = (value) => {
  const raw = String(value || '').trim()
  if (!raw) {
    return ''
  }

  const datePart = raw.includes('T') ? raw.slice(0, 10) : raw
  const match = datePart.match(/^(\d{4})-(\d{2})-(\d{2})$/)
  if (!match) {
    return raw
  }

  return `${match[1]}年${match[2]}月${match[3]}日`
}
const normalizeDateOnly = (value) => {
  const raw = String(value || '').trim()
  if (!raw) {
    return ''
  }

  const datePart = raw.includes('T') ? raw.slice(0, 10) : raw.slice(0, 10)
  const match = datePart.match(/^(\d{4})-(\d{2})-(\d{2})$/)
  if (!match) {
    return ''
  }

  return `${match[1]}-${match[2]}-${match[3]}`
}
const isEditableNow = (nextEditableAt) => {
  const normalizedNextEditableAt = normalizeDateOnly(nextEditableAt)
  if (!normalizedNextEditableAt) {
    return true
  }

  const today = new Date()
  const todayLabel = [
    today.getFullYear(),
    String(today.getMonth() + 1).padStart(2, '0'),
    String(today.getDate()).padStart(2, '0')
  ].join('-')

  return normalizedNextEditableAt <= todayLabel
}
const canEditNickname = computed(() => isEditableNow(overview.value.profile.nicknameNextEditableAt))
const canEditUsername = computed(() => isEditableNow(overview.value.profile.usernameNextEditableAt))
const nicknameEditableHint = computed(() =>
  `昵称下次可修改时间：${formatEditableDateLabel(overview.value.profile.nicknameNextEditableAt) || '今日'}`
)
const usernameEditableHint = computed(() =>
  `用户名下次可修改时间：${formatEditableDateLabel(overview.value.profile.usernameNextEditableAt) || '今日'}`
)
const relationDialogTitle = computed(() =>
  relationDialogType.value === 'followers' ? '粉丝列表' : '关注列表'
)
const blocklistEntry = computed(() => ({
  to: '/settings/blocks',
  title: '黑名单管理',
  description: '查看和解除已拉黑用户，恢复私聊与互动权限。',
  actionLabel: '前往管理'
}))
const avatarUploading = ref(false)
const avatarInput = ref(null)

const normalizeProfilePayload = (profile = {}) => {
  const province = String(profile.province || '')
  const city = String(profile.city || '')
  const district = String(profile.district || '')

  return {
    userId: profile.userId ?? null,
    username: String(profile.username || readStoredUser().username || ''),
    nickname: String(profile.nickname || readStoredUser().nickname || '智学体验官'),
    avatar: String(profile.avatar || readStoredUser().avatar || ''),
    headline: String(profile.headline || profile.occupation || '内容创作者'),
    bio: String(profile.bio || ''),
    gender: String(profile.gender || '保密'),
    birthday: String(profile.birthday || ''),
    province,
    city,
    district,
    location: String(profile.location || formatLocationLabel(province, city, district)),
    usernameNextEditableAt: String(profile.usernameNextEditableAt || ''),
    nicknameNextEditableAt: String(profile.nicknameNextEditableAt || ''),
    stats: Array.isArray(profile.stats) ? profile.stats : []
  }
}

const normalizeOverviewPayload = (payload = {}) => ({
  profile: normalizeProfilePayload(payload.profile),
  interestTags: Array.isArray(payload.interestTags) ? payload.interestTags : [],
  securityCards: Array.isArray(payload.securityCards) ? payload.securityCards : [],
  securityPanels: {
    email: payload?.securityPanels?.email || createEmptySecurityPanel(),
    password: payload?.securityPanels?.password || createEmptySecurityPanel(),
    devices: payload?.securityPanels?.devices || createEmptySecurityPanel()
  }
})

const resolveRegionPath = ({ province = '', city = '', district = '' } = {}) => {
  const normalizedProvince = String(province || '').trim()
  const normalizedCity = String(city || '').trim()
  const normalizedDistrict = String(district || '').trim()
  const provinces = Array.isArray(regionTree.value) ? regionTree.value : []

  if (!provinces.length || (!normalizedProvince && !normalizedCity && !normalizedDistrict)) {
    return {
      province: normalizedProvince,
      city: normalizedCity,
      district: normalizedDistrict
    }
  }

  const findWithinProvince = (provinceItem) => {
    const cities = Array.isArray(provinceItem?.children) ? provinceItem.children : []

    if (!normalizedCity && !normalizedDistrict) {
      return {
        province: provinceItem.name,
        city: '',
        district: ''
      }
    }

    for (const cityItem of cities) {
      if (normalizedCity && cityItem.name !== normalizedCity) {
        continue
      }

      const districts = Array.isArray(cityItem?.children) ? cityItem.children : []
      if (!normalizedDistrict) {
        return {
          province: provinceItem.name,
          city: cityItem.name,
          district: ''
        }
      }

      const districtItem = districts.find((item) => item.name === normalizedDistrict)
      if (districtItem) {
        return {
          province: provinceItem.name,
          city: cityItem.name,
          district: districtItem.name
        }
      }
    }

    return null
  }

  if (normalizedProvince) {
    const matchedProvince = provinces.find((item) => item.name === normalizedProvince)
    if (matchedProvince) {
      return findWithinProvince(matchedProvince) || {
        province: matchedProvince.name,
        city: '',
        district: ''
      }
    }
  }

  if (normalizedCity || normalizedDistrict) {
    for (const provinceItem of provinces) {
      const matched = findWithinProvince(provinceItem)
      if (matched) {
        return matched
      }
    }
  }

  return {
    province: normalizedProvince,
    city: normalizedCity,
    district: normalizedDistrict
  }
}

const syncRegionSelection = (source = {}) => {
  const nextRegion = resolveRegionPath(source)
  form.value.province = nextRegion.province
  form.value.city = nextRegion.city
  form.value.district = nextRegion.district
}

const applyOverview = (payload = {}) => {
  const normalized = normalizeOverviewPayload(payload)
  overview.value = normalized

  form.value.username = normalized.profile.username
  form.value.nickname = normalized.profile.nickname
  form.value.avatar = normalized.profile.avatar
  form.value.headline = normalized.profile.headline
  form.value.bio = normalized.profile.bio
  form.value.gender = normalized.profile.gender
  form.value.birthday = normalized.profile.birthday
  form.value.province = normalized.profile.province
  form.value.city = normalized.profile.city
  form.value.district = normalized.profile.district
  if (regionTree.value.length) {
    syncRegionSelection(form.value)
  }
  avatarFallback.value = getAvatarFallback({ nickname: normalized.profile.nickname })
  lastSaved.value = { ...form.value }
}

const normalizeGenderForSubmit = (value) => {
  const raw = String(value || '').trim()
  if (raw === '男') return 'male'
  if (raw === '女') return 'female'
  return 'unknown'
}

const resolveRelationType = (item) => {
  const nextLabel = String(item?.label || '').trim()
  if (nextLabel === '关注') {
    return 'following'
  }
  if (nextLabel === '粉丝') {
    return 'followers'
  }
  return ''
}

const normalizeRelationItem = (item = {}) => ({
  id: item.id ?? null,
  avatar: String(item.avatar || ''),
  nickname: String(item.nickname || item.username || '智学用户'),
  username: String(item.username || '')
})

const closeRelationDialog = () => {
  relationDialogOpen.value = false
}

const loadRelationDialogPage = async ({ reset = false } = {}) => {
  const userId = overview.value.profile.userId
  if (!userId) {
    return
  }

  if (reset) {
    relationDialogLoading.value = true
    relationDialogError.value = ''
    relationDialogItems.value = []
    relationDialogPage.value = 1
    relationDialogHasMore.value = false
  } else {
    if (relationDialogLoadingMore.value || !relationDialogHasMore.value) {
      return
    }
    relationDialogLoadingMore.value = true
  }

  try {
    const fetcher = relationDialogType.value === 'followers' ? getUserFollowers : getUserFollowing
    const payload = await fetcher(userId, relationDialogPage.value, 20)
    const nextItems = Array.isArray(payload?.list) ? payload.list.map((item) => normalizeRelationItem(item)) : []

    relationDialogItems.value = reset
      ? nextItems
      : [...relationDialogItems.value, ...nextItems]
    relationDialogHasMore.value = Boolean(payload?.hasMore)
    relationDialogPage.value = Number(payload?.page || relationDialogPage.value) + 1
  } catch (error) {
    relationDialogError.value = error.message || `${relationDialogTitle.value}加载失败`
    if (reset) {
      relationDialogItems.value = []
    }
  } finally {
    relationDialogLoading.value = false
    relationDialogLoadingMore.value = false
  }
}

const openRelationDialog = async (type) => {
  if (type !== 'following' && type !== 'followers') {
    return
  }

  relationDialogType.value = type
  relationDialogOpen.value = true
  await loadRelationDialogPage({ reset: true })
}

const loadRegionTree = async () => {
  try {
    const response = await fetch('/pca-code.json')
    if (!response.ok) {
      throw new Error('地区数据加载失败')
    }

    const payload = await response.json()
    regionTree.value = Array.isArray(payload) ? payload : []
    syncRegionSelection(form.value)
  } catch (error) {
    toastError(error.message || '地区数据加载失败')
  }
}

const loadOverview = async () => {
  loading.value = true
  loadFailed.value = false

  try {
    const payload = await getProfileSettingsOverview()
    applyOverview(payload)
  } catch (error) {
    overview.value = createEmptyOverview()
    loadFailed.value = true
    toastError(error.message || '资料设置页加载失败')

    const fallbackUser = readStoredUser()
    form.value.username = fallbackUser.username || ''
    form.value.nickname = fallbackUser.nickname || '智学体验官'
    form.value.avatar = fallbackUser.avatar || ''
    form.value.headline = fallbackUser.headline || '内容创作者'
    form.value.bio = ''
    form.value.gender = '保密'
    form.value.birthday = ''
    form.value.province = ''
    form.value.city = ''
    form.value.district = ''
    avatarFallback.value = getAvatarFallback(fallbackUser)
    lastSaved.value = { ...form.value }
  } finally {
    loading.value = false
  }
}

const saveProfile = async () => {
  saving.value = true

  const normalizedAvatar = form.value.avatar.trim()
  const normalizedUsername = form.value.username.trim()
  const normalizedNickname = form.value.nickname.trim()
  const normalizedHeadline = form.value.headline.trim()
  const normalizedBio = form.value.bio.trim()
  const normalizedLocation = formatLocationLabel(form.value.province, form.value.city, form.value.district)
  const nextUsername = canEditUsername.value
    ? (normalizedUsername || lastSaved.value.username)
    : lastSaved.value.username
  const nextNickname = canEditNickname.value
    ? (normalizedNickname || lastSaved.value.nickname)
    : lastSaved.value.nickname

  try {
    if (canEditUsername.value && normalizedUsername !== lastSaved.value.username) {
      if (!normalizedUsername) {
        throw new Error('请输入用户名后再保存。')
      }
      await updateUsername(normalizedUsername)
    }

    if (canEditNickname.value && normalizedNickname && normalizedNickname !== lastSaved.value.nickname) {
      await updateNickname(normalizedNickname)
    }

    await updateProfile({
      avatar: normalizedAvatar,
      bio: normalizedBio,
      gender: normalizeGenderForSubmit(form.value.gender),
      birthday: form.value.birthday || '',
      province: form.value.province,
      city: form.value.city,
      district: form.value.district,
      occupation: normalizedHeadline
    })

    storeUserProfile({
      avatar: normalizedAvatar,
      username: nextUsername,
      nickname: nextNickname,
      headline: normalizedHeadline || normalizedBio,
      bio: normalizedBio,
      gender: form.value.gender,
      birthday: form.value.birthday,
      location: normalizedLocation
    })

    form.value.username = nextUsername
    form.value.nickname = nextNickname
    lastSaved.value = { ...form.value }
    success('资料已保存，新导航信息已同步')
    await loadOverview()
  } catch (error) {
    toastError(error.message || '资料保存失败')
  } finally {
    saving.value = false
  }
}

const triggerAvatarUpload = () => {
  avatarInput.value?.click()
}

const handleAvatarUpload = async (event) => {
  const file = event?.target?.files?.[0]
  if (!file) {
    return
  }

  avatarUploading.value = true
  try {
    const payload = await uploadAvatarImage(file)
    form.value.avatar = String(payload?.url || '').trim()
    avatarFallback.value = getAvatarFallback({ nickname: form.value.nickname })
    success('头像已上传，保存资料后即可同步到主页')
  } catch (error) {
    toastError(error.message || '头像上传失败')
  } finally {
    avatarUploading.value = false
    if (event?.target) {
      event.target.value = ''
    }
  }
}

onMounted(() => {
  loadRegionTree()
  loadOverview()
})

watch(
  () => route.query.panel,
  (panel) => {
    const nextPanel = normalizeSecurityPanel(panel)
    activeSecurityPanel.value = nextPanel

    if (String(panel || '') !== nextPanel) {
      router.replace(buildSecurityPanelLink(nextPanel))
    }
  },
  { immediate: true }
)

watch(
  () => form.value.nickname,
  (nickname) => {
    avatarFallback.value = getAvatarFallback({ nickname })
  }
)

watch(
  () => form.value.province,
  (province, previousProvince) => {
    if (province === previousProvince) {
      return
    }

    if (!cityOptions.value.some((item) => item.name === form.value.city)) {
      form.value.city = ''
    }
    if (!districtOptions.value.some((item) => item.name === form.value.district)) {
      form.value.district = ''
    }
  }
)

watch(
  () => form.value.city,
  (city, previousCity) => {
    if (city === previousCity) {
      return
    }

    if (!districtOptions.value.some((item) => item.name === form.value.district)) {
      form.value.district = ''
    }
  }
)
</script>

<template>
  <section class="mx-auto max-w-[1380px] space-y-8">
    <AppSectionHeading
      eyebrow="Profile Studio"
      title="个人资料管理"
      description="这一页直接承接新 front 的“个人资料管理”视觉稿，并通过真实聚合接口加载资料、统计与安全信息。"
    />

    <div v-if="loading" class="grid gap-6 xl:grid-cols-[320px_minmax(0,1fr)]">
      <div class="h-[520px] animate-pulse rounded-[28px] bg-slate-100"></div>
      <div class="h-[520px] animate-pulse rounded-[28px] bg-slate-100"></div>
    </div>

    <div v-else class="grid gap-6 xl:grid-cols-[320px_minmax(0,1fr)]">
      <aside class="space-y-6">
        <AppSurfaceCard variant="strong" padding="xl">
          <div class="flex flex-col items-center text-center">
            <AppUserAvatar
              :src="form.avatar"
              :alt="form.nickname"
              :fallback="avatarFallback"
              class="h-32 w-32 text-4xl shadow-xl shadow-blue-500/15"
            />
            <input
              ref="avatarInput"
              type="file"
              accept="image/png,image/jpeg,image/webp"
              class="hidden"
              @change="handleAvatarUpload"
            >
            <button
              type="button"
              class="mt-4 inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-bold text-slate-700 hover:-translate-y-0.5 disabled:opacity-60"
              :disabled="avatarUploading"
              @click="triggerAvatarUpload"
            >
              <AppIcon name="image" class="text-[18px]" />
              <span>{{ avatarUploading ? '上传中...' : '上传头像' }}</span>
            </button>
            <h2 class="mt-6 text-2xl font-black tracking-tight text-slate-900">
              {{ form.nickname || '智学体验官' }}
            </h2>
            <p class="mt-2 text-sm leading-6 text-slate-500">{{ form.headline }}</p>
            <div class="mt-6 sl-stat-grid w-full">
              <template v-for="item in profileStats" :key="item.label">
                <button
                  v-if="resolveRelationType(item)"
                  type="button"
                  class="rounded-[22px] bg-slate-50 p-4 text-left transition hover:-translate-y-0.5 hover:bg-slate-100"
                  @click="openRelationDialog(resolveRelationType(item))"
                >
                  <p class="text-xl font-black text-slate-900">{{ item.value }}</p>
                  <p class="mt-1 text-[11px] font-semibold uppercase tracking-[0.24em] text-slate-400">
                    {{ item.label }}
                  </p>
                  </button>
                <div
                  v-else
                  class="rounded-[22px] bg-slate-50 p-4"
                >
                  <p class="text-xl font-black text-slate-900">{{ item.value }}</p>
                  <p class="mt-1 text-[11px] font-semibold uppercase tracking-[0.24em] text-slate-400">
                    {{ item.label }}
                  </p>
                </div>
              </template>
            </div>
          </div>
        </AppSurfaceCard>

        <AppSurfaceCard variant="strong" padding="lg">
          <AppSectionHeading
            eyebrow="Interest Tags"
            title="推荐标签"
            description="这些标签由当前资料与内容聚合结果生成，用于驱动推荐与个人页展示。"
          />
          <div v-if="overview.interestTags.length" class="mt-5 flex flex-wrap gap-2">
            <span
              v-for="tag in overview.interestTags"
              :key="tag"
              class="rounded-full border border-blue-100 bg-blue-50 px-3 py-2 text-xs font-bold text-blue-600"
            >
              {{ tag }}
            </span>
          </div>
          <p v-else class="mt-5 rounded-[18px] bg-slate-50 p-3 text-sm leading-6 text-slate-500">
            继续完善资料和发布内容后，这里会逐步出现更准确的兴趣标签。
          </p>
        </AppSurfaceCard>
      </aside>

      <div class="space-y-6">
        <AppSurfaceCard variant="strong" padding="xl">
          <div class="flex flex-col gap-8">
            <AppSectionHeading
              eyebrow="Base Profile"
              title="基础信息管理"
              description="优先把昵称、身份标题、简介和基础资料同步到真实接口。"
            />

            <form class="space-y-6" @submit.prevent="saveProfile">
              <div class="grid gap-6 md:grid-cols-2">
                <label class="space-y-2">
                  <span class="ml-1 text-sm font-bold text-slate-500">昵称</span>
                  <input
                    v-model="form.nickname"
                    type="text"
                    class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none disabled:cursor-not-allowed disabled:bg-slate-100 disabled:text-slate-400"
                    :disabled="!canEditNickname"
                  >
                  <p class="ml-1 text-xs leading-5 text-slate-400">
                    {{ nicknameEditableHint }}
                  </p>
                </label>
                <label class="space-y-2">
                  <span class="ml-1 text-sm font-bold text-slate-500">用户名</span>
                  <input
                    v-model="form.username"
                    type="text"
                    class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none disabled:cursor-not-allowed disabled:bg-slate-100 disabled:text-slate-400"
                    :disabled="!canEditUsername"
                  >
                  <p class="ml-1 text-xs leading-5 text-slate-400">
                    {{ usernameEditableHint }}
                  </p>
                </label>
              </div>

              <div class="grid gap-6 md:grid-cols-2">
                <label class="space-y-2">
                  <span class="ml-1 text-sm font-bold text-slate-500">身份标题</span>
                  <input
                    v-model="form.headline"
                    type="text"
                    class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none"
                  >
                </label>
                <div class="rounded-[24px] border border-slate-100 bg-slate-50/80 px-4 py-3 text-sm leading-6 text-slate-500">
                  用户名需为 6-15 位字母、数字或下划线。用户名 1 年可修改一次，昵称 7 天可修改一次，未到时间会直接锁定输入框。
                </div>
              </div>

              <div class="grid gap-6 md:grid-cols-2">
                <label class="space-y-2">
                  <span class="ml-1 text-sm font-bold text-slate-500">性别</span>
                  <select
                    v-model="form.gender"
                    class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none"
                  >
                    <option>保密</option>
                    <option>男</option>
                    <option>女</option>
                  </select>
                </label>
                <label class="space-y-2">
                  <span class="ml-1 text-sm font-bold text-slate-500">生日</span>
                  <input
                    v-model="form.birthday"
                    type="date"
                    class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none"
                  >
                </label>
              </div>

              <label class="space-y-2">
                <span class="ml-1 text-sm font-bold text-slate-500">所在地</span>
                <div class="grid gap-4 md:grid-cols-3">
                  <select
                    v-model="form.province"
                    class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none disabled:cursor-not-allowed disabled:opacity-60"
                  >
                    <option value="">请选择省份</option>
                    <option
                      v-for="province in provinceOptions"
                      :key="province.code"
                      :value="province.name"
                    >
                      {{ province.name }}
                    </option>
                  </select>
                  <select
                    v-model="form.city"
                    class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none disabled:cursor-not-allowed disabled:opacity-60"
                    :disabled="!form.province"
                  >
                    <option value="">请选择城市</option>
                    <option
                      v-for="city in cityOptions"
                      :key="city.code"
                      :value="city.name"
                    >
                      {{ city.name }}
                    </option>
                  </select>
                  <select
                    v-model="form.district"
                    class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none disabled:cursor-not-allowed disabled:opacity-60"
                    :disabled="!form.city"
                  >
                    <option value="">请选择区县</option>
                    <option
                      v-for="district in districtOptions"
                      :key="district.code"
                      :value="district.name"
                    >
                      {{ district.name }}
                    </option>
                  </select>
                </div>
              </label>

              <label class="space-y-2">
                <span class="ml-1 text-sm font-bold text-slate-500">个人简介</span>
                <textarea
                  v-model="form.bio"
                  rows="5"
                  class="w-full rounded-[26px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium leading-7 text-slate-700 outline-none"
                ></textarea>
              </label>

              <div class="flex justify-end">
                <button
                  type="submit"
                  class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-5 py-3 text-sm font-bold text-white shadow-lg shadow-slate-900/10 hover:-translate-y-0.5 disabled:cursor-not-allowed disabled:opacity-65"
                  :disabled="saving"
                >
                  <AppIcon name="save" class="text-[18px]" />
                  <span>{{ saving ? '保存中...' : '保存基础资料' }}</span>
                </button>
              </div>
            </form>
          </div>
        </AppSurfaceCard>

        <AppSurfaceCard variant="strong" padding="xl">
          <AppSectionHeading
            eyebrow="Security"
            title="账号安全设置"
            description="这一块已经改为直接读取后端返回的安全概览，不再展示前端虚构信息。"
          />

          <div class="mt-6 space-y-4">
            <div
              v-for="item in overview.securityCards"
              :key="item.key || item.title"
              class="flex flex-col gap-4 rounded-[24px] p-5 transition md:flex-row md:items-center md:justify-between"
              :class="resolveSecurityPanel(item) === activeSecurityPanel
                ? 'border border-blue-100 bg-blue-50/80'
                : 'bg-slate-50'"
            >
              <div class="flex items-center gap-4">
                <span class="inline-flex h-11 w-11 items-center justify-center rounded-2xl bg-white text-blue-600 shadow-sm">
                  <AppIcon :name="item.icon" />
                </span>
                <div>
                  <p class="text-sm font-black text-slate-900">{{ item.title }}</p>
                  <p class="mt-1 text-xs leading-5 text-slate-500">{{ item.detail }}</p>
                </div>
              </div>
              <RouterLink
                :to="buildSecurityPanelLink(resolveSecurityPanel(item))"
                class="inline-flex items-center justify-center rounded-full border bg-white px-4 py-2.5 text-sm font-bold transition hover:-translate-y-0.5"
                :class="resolveSecurityPanel(item) === activeSecurityPanel
                  ? 'border-blue-200 text-blue-700'
                  : 'border-blue-100 text-blue-600'"
              >
                {{ item.actionLabel }}
              </RouterLink>
            </div>

            <RouterLink
              v-bind="blocklistEntry"
              class="flex items-center justify-between gap-4 rounded-[24px] border border-slate-200 bg-white px-5 py-4 transition hover:-translate-y-0.5 hover:border-slate-300"
                >
                  <div class="flex items-center gap-4">
                    <span class="inline-flex h-11 w-11 items-center justify-center rounded-2xl bg-slate-100 text-slate-700 shadow-sm">
                      <AppIcon name="shield" />
                    </span>
                    <div>
                      <p class="text-sm font-black text-slate-900">{{ blocklistEntry.title }}</p>
                      <p class="mt-1 text-xs leading-5 text-slate-500">{{ blocklistEntry.description }}</p>
                    </div>
                  </div>
                  <span class="inline-flex items-center gap-1 text-sm font-bold text-slate-700">
                    {{ blocklistEntry.actionLabel }}
                    <AppIcon name="arrow_forward" class="text-[16px]" />
                  </span>
                </RouterLink>
          </div>
        </AppSurfaceCard>

        <AppSurfaceCard variant="ghost" padding="xl" class="space-y-5">
          <div class="flex flex-col gap-4 md:flex-row md:items-start md:justify-between">
            <div>
              <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">当前安全面板</p>
              <h3 class="mt-2 text-2xl font-black text-slate-900">{{ activeSecurityCard.title }}</h3>
              <p class="mt-3 max-w-3xl text-sm leading-7 text-slate-500">{{ activeSecurityCard.summary }}</p>
            </div>
            <span class="rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-500">
              {{ activeSecurityCard.status }}
            </span>
          </div>

          <div class="grid gap-4 md:grid-cols-3">
            <div
              v-for="fact in activeSecurityCard.facts"
              :key="fact.label"
              class="rounded-[22px] border border-slate-100 bg-white p-4"
            >
              <p class="text-xs font-semibold text-slate-400">{{ fact.label }}</p>
              <p class="mt-2 text-sm font-black leading-6 text-slate-900">{{ fact.value }}</p>
            </div>
          </div>

          <div class="rounded-[24px] border border-dashed border-slate-200 bg-white/80 p-4 text-sm leading-7 text-slate-500">
            {{ activeSecurityCard.note }}
          </div>
        </AppSurfaceCard>

        <AppStateBlock
          v-if="loadFailed"
          icon="info"
          title="设置概览未完全加载"
          message="当前页已经不再读取前端 demo 数据；如果聚合接口暂时不可用，会显示真实空态并保留基础编辑能力。"
        />
      </div>
    </div>

    <UserRelationDialog
      :open="relationDialogOpen"
      :title="relationDialogTitle"
      :items="relationDialogItems"
      :loading="relationDialogLoading"
      :loading-more="relationDialogLoadingMore"
      :error-message="relationDialogError"
      :has-more="relationDialogHasMore"
      @close="closeRelationDialog"
      @load-more="loadRelationDialogPage()"
    />
  </section>
</template>
