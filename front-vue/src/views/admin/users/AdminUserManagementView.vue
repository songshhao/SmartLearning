<script setup>
import { computed, onMounted, ref } from 'vue'
import {
  banAdminUser,
  batchUpdateAdminUserStatus,
  getAdminUserDetail,
  getAdminUserList,
  resetAdminUserPassword,
  unbanAdminUser,
  updateAdminUser
} from '../../../api/admin'
import { useToast } from '../../../composables/useToast'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'

const { success, warning, info } = useToast()

const loading = ref(true)
const detailLoading = ref(false)
const actionLoading = ref(false)
const saving = ref(false)
const keyword = ref('')
const filterStatus = ref('all')
const page = ref(1)
const size = ref(10)
const total = ref(0)
const users = ref([])
const selectedIds = ref([])
const activeUserId = ref(null)
const userDetail = ref(null)
const editing = ref(false)
const form = ref({
  nickname: '',
  email: '',
  phone: '',
  bio: '',
  occupation: '',
  school: '',
  status: 'active'
})

const normalizeUser = (item = {}) => ({
  id: item.id,
  account: item.account || item.username || 'unknown',
  nickname: item.nickname || '未命名用户',
  email: item.email || '',
  phone: item.phone || '',
  role: item.role || 'USER',
  status: item.status || 'active',
  registerDate: item.registerDate || item.createTime || ''
})

const normalizeUserDetail = (item = {}) => ({
  id: item.id,
  username: item.username || item.account || '',
  nickname: item.nickname || '未命名用户',
  email: item.email || '',
  phone: item.phone || '',
  avatar: item.avatar || '',
  bio: item.bio || '',
  gender: item.gender || '',
  birthday: item.birthday || '',
  country: item.country || '',
  province: item.province || '',
  city: item.city || '',
  district: item.district || '',
  occupation: item.occupation || '',
  school: item.school || '',
  followCount: Number(item.followCount || 0),
  followerCount: Number(item.followerCount || 0),
  likedCollectCount: Number(item.likedCollectCount || 0),
  role: item.role || 'USER',
  status: item.status || 'active',
  statusCode: item.statusCode ?? (item.status === 'blocked' ? 0 : 1),
  createTime: item.createTime || item.registerDate || '',
  updateTime: item.updateTime || ''
})

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / size.value)))
const allChecked = computed(() => users.value.length > 0 && users.value.every((item) => selectedIds.value.includes(item.id)))
const activeCount = computed(() => users.value.filter((item) => item.status === 'active').length)
const blockedCount = computed(() => users.value.filter((item) => item.status === 'blocked').length)

const statusLabel = (status) => (status === 'blocked' ? '禁用中' : '正常')
const statusClass = (status) => (status === 'blocked' ? 'bg-rose-50 text-rose-600' : 'bg-emerald-50 text-emerald-600')

const fillForm = (detail) => {
  form.value = {
    nickname: detail?.nickname || '',
    email: detail?.email || '',
    phone: detail?.phone || '',
    bio: detail?.bio || '',
    occupation: detail?.occupation || '',
    school: detail?.school || '',
    status: detail?.status || 'active'
  }
}

const loadUsers = async () => {
  loading.value = true
  try {
    const payload = await getAdminUserList({
      page: page.value,
      size: size.value,
      status: filterStatus.value,
      keyword: keyword.value.trim() || undefined
    })
    users.value = Array.isArray(payload?.records)
      ? payload.records.map(normalizeUser)
      : []
    total.value = Number(payload?.total || users.value.length)
    page.value = Number(payload?.current || page.value)
    size.value = Number(payload?.size || size.value)
  } catch (error) {
    users.value = []
    total.value = 0
    info(error.message || '加载用户列表失败')
  } finally {
    loading.value = false
  }

  const nextUser = users.value.find((item) => item.id === activeUserId.value) || users.value[0] || null
  selectedIds.value = selectedIds.value.filter((id) => users.value.some((item) => item.id === id))
  if (nextUser) {
    await openUser(nextUser.id)
  } else {
    userDetail.value = null
    activeUserId.value = null
  }
}

const openUser = async (userId) => {
  activeUserId.value = userId
  detailLoading.value = true
  editing.value = false
  try {
    const payload = await getAdminUserDetail(userId)
    userDetail.value = payload?.id ? normalizeUserDetail(payload) : null
  } catch (error) {
    userDetail.value = null
    info(error.message || '加载用户详情失败')
  } finally {
    detailLoading.value = false
  }
  fillForm(userDetail.value)
}

const toggleAll = (checked) => {
  selectedIds.value = checked ? users.value.map((item) => item.id) : []
}

const toggleOne = (id, checked) => {
  if (checked) {
    if (!selectedIds.value.includes(id)) {
      selectedIds.value = [...selectedIds.value, id]
    }
    return
  }
  selectedIds.value = selectedIds.value.filter((item) => item !== id)
}

const updateLocalStatus = (ids, status) => {
  users.value = users.value.map((item) => (ids.includes(item.id) ? { ...item, status } : item))
  if (userDetail.value && ids.includes(userDetail.value.id)) {
    userDetail.value = {
      ...userDetail.value,
      status,
      statusCode: status === 'active' ? 1 : 0
    }
    fillForm(userDetail.value)
  }
}

const toggleCurrentStatus = async () => {
  if (!userDetail.value) {
    warning('请先选择一个用户')
    return
  }

  const nextBlocked = userDetail.value.status !== 'blocked'
  actionLoading.value = true
  try {
    if (nextBlocked) {
      await banAdminUser(userDetail.value.id, '后台人工处理')
      success('用户已禁用')
    } else {
      await unbanAdminUser(userDetail.value.id, '后台恢复')
      success('用户已恢复')
    }
    await loadUsers()
  } catch (error) {
    updateLocalStatus([userDetail.value.id], nextBlocked ? 'blocked' : 'active')
    info(error.message || '用户状态更新失败，已先在当前列表回显状态变化')
  } finally {
    actionLoading.value = false
  }
}

const resetCurrentUserPassword = async () => {
  if (!userDetail.value) {
    warning('请先选择一个用户')
    return
  }

  actionLoading.value = true
  try {
    await resetAdminUserPassword(userDetail.value.id)
    success('密码已重置为 Aa123456!')
  } catch (error) {
    info(error.message || '重置密码失败')
  } finally {
    actionLoading.value = false
  }
}

const batchSetStatus = async (status) => {
  if (!selectedIds.value.length) {
    warning('请先勾选用户')
    return
  }

  actionLoading.value = true
  try {
    await batchUpdateAdminUserStatus(selectedIds.value, status === 'active' ? 1 : 0, '后台批量处理')
    success(status === 'active' ? '批量恢复成功' : '批量禁用成功')
    await loadUsers()
  } catch (error) {
    updateLocalStatus(selectedIds.value, status)
    info(error.message || '批量状态更新失败，已先在当前列表回显状态变化')
  } finally {
    actionLoading.value = false
  }
}

const saveUser = async () => {
  if (!userDetail.value) {
    warning('请先选择一个用户')
    return
  }

  saving.value = true
  try {
    const payload = await updateAdminUser(userDetail.value.id, {
      nickname: form.value.nickname,
      email: form.value.email,
      phone: form.value.phone,
      bio: form.value.bio,
      occupation: form.value.occupation,
      school: form.value.school,
      status: form.value.status === 'active' ? 1 : 0
    })
    userDetail.value = payload?.id ? normalizeUserDetail(payload) : {
      ...userDetail.value,
      ...form.value,
      status: form.value.status,
      statusCode: form.value.status === 'active' ? 1 : 0
    }
    users.value = users.value.map((item) => (item.id === userDetail.value.id
      ? {
          ...item,
          nickname: form.value.nickname,
          email: form.value.email,
          phone: form.value.phone,
          status: form.value.status
        }
      : item))
    editing.value = false
    success('用户资料已更新')
  } catch (error) {
    userDetail.value = {
      ...userDetail.value,
      ...form.value,
      status: form.value.status,
      statusCode: form.value.status === 'active' ? 1 : 0
    }
    users.value = users.value.map((item) => (item.id === userDetail.value.id
      ? {
          ...item,
          nickname: form.value.nickname,
          email: form.value.email,
          phone: form.value.phone,
          status: form.value.status
        }
      : item))
    editing.value = false
    info(error.message || '保存用户资料失败，已先在当前页面回显修改结果')
  } finally {
    saving.value = false
  }
}

onMounted(loadUsers)
</script>

<template>
  <section class="space-y-6">
    <AppSectionHeading
      eyebrow="User Management"
      title="用户管理"
      description="按 new-front 的左表右抽屉结构重构后台用户页，支持搜索、封禁/恢复和资料编辑。"
    >
      <template #actions>
        <button type="button" class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600" @click="loadUsers">
          <AppIcon name="refresh" class="text-[18px]" />
          <span>刷新列表</span>
        </button>
      </template>
    </AppSectionHeading>

    <div class="grid gap-4 md:grid-cols-3 xl:grid-cols-4">
      <AppSurfaceCard variant="strong" padding="lg" class="space-y-3">
        <p class="text-sm font-semibold text-slate-500">当前页用户</p>
        <p class="text-3xl font-black text-slate-900">{{ users.length }}</p>
      </AppSurfaceCard>
      <AppSurfaceCard variant="strong" padding="lg" class="space-y-3">
        <p class="text-sm font-semibold text-slate-500">正常状态</p>
        <p class="text-3xl font-black text-slate-900">{{ activeCount }}</p>
      </AppSurfaceCard>
      <AppSurfaceCard variant="strong" padding="lg" class="space-y-3">
        <p class="text-sm font-semibold text-slate-500">禁用状态</p>
        <p class="text-3xl font-black text-slate-900">{{ blockedCount }}</p>
      </AppSurfaceCard>
      <AppSurfaceCard variant="strong" padding="lg" class="space-y-3">
        <p class="text-sm font-semibold text-slate-500">总记录</p>
        <p class="text-3xl font-black text-slate-900">{{ total }}</p>
      </AppSurfaceCard>
    </div>

    <div class="grid gap-6 xl:grid-cols-[minmax(0,1fr)_360px]">
      <AppSurfaceCard variant="strong" padding="lg" class="space-y-5">
        <div class="flex flex-wrap items-center gap-3">
          <div class="min-w-[240px] flex-1">
            <input v-model="keyword" type="text" class="w-full rounded-2xl border-none bg-slate-100 px-4 py-3 text-sm text-slate-700 outline-none ring-0" placeholder="搜索用户账号或昵称">
          </div>
          <select v-model="filterStatus" class="rounded-2xl border-none bg-slate-100 px-4 py-3 text-sm text-slate-700 outline-none ring-0">
            <option value="all">全部状态</option>
            <option value="active">正常</option>
            <option value="blocked">禁用</option>
          </select>
          <button type="button" class="rounded-2xl bg-slate-900 px-5 py-3 text-sm font-black text-white" @click="page = 1; loadUsers()">应用筛选</button>
        </div>

        <div class="flex flex-wrap items-center justify-between gap-3 rounded-[24px] bg-slate-50/80 p-4 text-sm">
          <span class="font-semibold text-slate-500">已选 {{ selectedIds.length }} 位用户</span>
          <div class="flex flex-wrap gap-2">
            <button type="button" class="rounded-full bg-rose-50 px-4 py-2 font-black text-rose-600" :disabled="actionLoading" @click="batchSetStatus('blocked')">批量禁用</button>
            <button type="button" class="rounded-full bg-emerald-50 px-4 py-2 font-black text-emerald-600" :disabled="actionLoading" @click="batchSetStatus('active')">批量恢复</button>
          </div>
        </div>

        <div class="overflow-hidden rounded-[28px] border border-slate-100">
          <table class="min-w-full divide-y divide-slate-100 text-left text-sm">
            <thead class="bg-slate-50/90 text-slate-500">
              <tr>
                <th class="px-4 py-4">
                  <input type="checkbox" class="h-4 w-4 rounded border-slate-300 text-blue-600 focus:ring-blue-500/30" :checked="allChecked" @change="toggleAll($event.target.checked)">
                </th>
                <th class="px-4 py-4 font-black">用户</th>
                <th class="px-4 py-4 font-black">账号</th>
                <th class="px-4 py-4 font-black">联系方式</th>
                <th class="px-4 py-4 font-black">状态</th>
                <th class="px-4 py-4 font-black">注册时间</th>
              </tr>
            </thead>
            <tbody class="divide-y divide-slate-100 bg-white">
              <tr v-if="loading">
                <td colspan="6" class="px-4 py-8 text-center text-slate-500">加载中...</td>
              </tr>
              <tr v-for="user in users" :key="user.id" class="cursor-pointer transition hover:bg-slate-50/80" :class="activeUserId === user.id ? 'bg-blue-50/40' : ''" @click="openUser(user.id)">
                <td class="px-4 py-4" @click.stop>
                  <input type="checkbox" class="h-4 w-4 rounded border-slate-300 text-blue-600 focus:ring-blue-500/30" :checked="selectedIds.includes(user.id)" @change="toggleOne(user.id, $event.target.checked)">
                </td>
                <td class="px-4 py-4">
                  <p class="font-black text-slate-900">{{ user.nickname }}</p>
                  <p class="mt-1 text-xs text-slate-500">{{ user.role }}</p>
                </td>
                <td class="px-4 py-4 text-slate-600">{{ user.account }}</td>
                <td class="px-4 py-4 text-slate-600">{{ user.email || user.phone || '暂无' }}</td>
                <td class="px-4 py-4">
                  <span class="inline-flex rounded-full px-3 py-1 text-xs font-black" :class="statusClass(user.status)">{{ statusLabel(user.status) }}</span>
                </td>
                <td class="px-4 py-4 text-slate-500">{{ user.registerDate }}</td>
              </tr>
              <tr v-if="!loading && users.length === 0">
                <td colspan="6" class="px-4 py-8 text-center text-slate-500">暂无符合条件的用户</td>
              </tr>
            </tbody>
          </table>
        </div>

        <div class="flex items-center justify-between gap-4 text-sm text-slate-500">
          <span>第 {{ page }} / {{ totalPages }} 页，共 {{ total }} 条</span>
          <div class="flex gap-2">
            <button type="button" class="rounded-full border border-slate-200 bg-white px-4 py-2 font-semibold disabled:opacity-50" :disabled="page <= 1" @click="page -= 1; loadUsers()">上一页</button>
            <button type="button" class="rounded-full border border-slate-200 bg-white px-4 py-2 font-semibold disabled:opacity-50" :disabled="page >= totalPages" @click="page += 1; loadUsers()">下一页</button>
          </div>
        </div>
      </AppSurfaceCard>

      <AppSurfaceCard variant="strong" padding="lg" class="space-y-5">
        <div>
          <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Detail</p>
          <h3 class="mt-2 text-xl font-black text-slate-900">用户详情</h3>
        </div>

        <div v-if="detailLoading" class="h-72 animate-pulse rounded-[24px] bg-slate-100"></div>
        <template v-else-if="userDetail">
          <div class="space-y-5">
            <div class="flex items-center gap-4">
              <div class="flex h-16 w-16 items-center justify-center rounded-[20px] bg-blue-600 text-xl font-black text-white">
                {{ String(userDetail.nickname || '智').slice(0, 1) }}
              </div>
              <div>
                <p class="text-xl font-black text-slate-900">{{ userDetail.nickname }}</p>
                <p class="mt-1 text-sm text-slate-500">{{ userDetail.username }}</p>
              </div>
            </div>

            <div v-if="!editing" class="space-y-4">
              <div class="rounded-[24px] bg-slate-50/80 p-4 text-sm leading-7 text-slate-600">{{ userDetail.bio || '暂无用户简介。' }}</div>
              <div class="grid grid-cols-2 gap-3 text-sm">
                <div class="rounded-[20px] bg-slate-50/80 p-4">
                  <p class="text-xs font-semibold text-slate-400">关注</p>
                  <p class="mt-2 text-xl font-black text-slate-900">{{ userDetail.followCount }}</p>
                </div>
                <div class="rounded-[20px] bg-slate-50/80 p-4">
                  <p class="text-xs font-semibold text-slate-400">粉丝</p>
                  <p class="mt-2 text-xl font-black text-slate-900">{{ userDetail.followerCount }}</p>
                </div>
              </div>
              <div class="space-y-2 text-sm text-slate-500">
                <p>邮箱：<span class="font-semibold text-slate-900">{{ userDetail.email || '暂无' }}</span></p>
                <p>电话：<span class="font-semibold text-slate-900">{{ userDetail.phone || '暂无' }}</span></p>
                <p>职业：<span class="font-semibold text-slate-900">{{ userDetail.occupation || '暂无' }}</span></p>
                <p>学校：<span class="font-semibold text-slate-900">{{ userDetail.school || '暂无' }}</span></p>
                <p>地区：<span class="font-semibold text-slate-900">{{ [userDetail.province, userDetail.city, userDetail.district].filter(Boolean).join(' / ') || '暂无' }}</span></p>
              </div>
            </div>

            <div v-else class="space-y-3">
              <input v-model="form.nickname" type="text" class="w-full rounded-2xl border-none bg-slate-100 px-4 py-3 text-sm text-slate-700 outline-none ring-0" placeholder="昵称">
              <input v-model="form.email" type="text" class="w-full rounded-2xl border-none bg-slate-100 px-4 py-3 text-sm text-slate-700 outline-none ring-0" placeholder="邮箱">
              <input v-model="form.phone" type="text" class="w-full rounded-2xl border-none bg-slate-100 px-4 py-3 text-sm text-slate-700 outline-none ring-0" placeholder="电话">
              <input v-model="form.occupation" type="text" class="w-full rounded-2xl border-none bg-slate-100 px-4 py-3 text-sm text-slate-700 outline-none ring-0" placeholder="职业">
              <input v-model="form.school" type="text" class="w-full rounded-2xl border-none bg-slate-100 px-4 py-3 text-sm text-slate-700 outline-none ring-0" placeholder="学校">
              <select v-model="form.status" class="w-full rounded-2xl border-none bg-slate-100 px-4 py-3 text-sm text-slate-700 outline-none ring-0">
                <option value="active">正常</option>
                <option value="blocked">禁用</option>
              </select>
              <textarea v-model="form.bio" rows="4" class="w-full rounded-[24px] border-none bg-slate-100 px-4 py-3 text-sm text-slate-700 outline-none ring-0" placeholder="简介"></textarea>
            </div>

            <div class="grid grid-cols-1 gap-3">
              <button v-if="!editing" type="button" class="rounded-2xl bg-slate-900 px-4 py-3 text-sm font-black text-white" @click="editing = true">编辑资料</button>
              <template v-else>
                <button type="button" class="rounded-2xl bg-blue-600 px-4 py-3 text-sm font-black text-white" :disabled="saving" @click="saveUser">{{ saving ? '保存中...' : '保存修改' }}</button>
                <button type="button" class="rounded-2xl border border-slate-200 bg-white px-4 py-3 text-sm font-semibold text-slate-600" @click="editing = false; fillForm(userDetail)">取消编辑</button>
              </template>
              <button type="button" class="rounded-2xl bg-amber-500 px-4 py-3 text-sm font-black text-white disabled:opacity-60" :disabled="actionLoading" @click="resetCurrentUserPassword">
                重置密码为 Aa123456!
              </button>
              <button type="button" class="rounded-2xl px-4 py-3 text-sm font-black text-white" :class="userDetail.status === 'blocked' ? 'bg-emerald-500' : 'bg-rose-500'" :disabled="actionLoading" @click="toggleCurrentStatus">
                {{ userDetail.status === 'blocked' ? '恢复用户' : '执行禁用' }}
              </button>
            </div>
          </div>
        </template>
        <div v-else class="rounded-[24px] bg-slate-50/80 p-6 text-sm leading-7 text-slate-500">请选择左侧用户查看详情。</div>
      </AppSurfaceCard>
    </div>
  </section>
</template>
