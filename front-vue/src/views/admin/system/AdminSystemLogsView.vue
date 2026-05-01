<script setup>
import { computed, onMounted, ref } from 'vue'
import { getAdminSystemLogs } from '../../../api/admin'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppStateBlock from '../../../shared/components/AppStateBlock.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'

const keyword = ref('')
const level = ref('all')
const logs = ref([])
const loading = ref(false)

const normalizeLog = (item = {}, index = 0) => ({
  id: Number(item.id || index + 1),
  level: item.level || 'info',
  title: item.title || '未命名日志',
  source: item.source || 'runtime.monitor',
  detail: item.detail || '暂无日志详情',
  createdAt: item.createdAt || '-',
  status: item.status || '已记录'
})

const latestSource = computed(() => logs.value[0]?.source || 'runtime.monitor')
const currentMode = computed(() => '真实接口 + 手动刷新')

const filteredLogs = computed(() => {
  const query = keyword.value.trim().toLowerCase()

  return logs.value.filter((item) => {
    if (level.value !== 'all' && item.level !== level.value) {
      return false
    }

    if (!query) {
      return true
    }

    return [item.title, item.source, item.detail, item.status]
      .some((field) => String(field || '').toLowerCase().includes(query))
  })
})

const loadLogs = async () => {
  loading.value = true
  try {
    const payload = await getAdminSystemLogs()
    logs.value = Array.isArray(payload) ? payload.map(normalizeLog) : []
  } catch {
    logs.value = Array.isArray(logs.value) ? logs.value : []
  } finally {
    loading.value = false
  }
}

const refreshLogs = () => loadLogs()

const levelClass = (value) => ({
  info: 'bg-blue-50 text-blue-600',
  success: 'bg-emerald-50 text-emerald-600',
  warning: 'bg-amber-50 text-amber-600',
  error: 'bg-rose-50 text-rose-600'
}[value] || 'bg-slate-100 text-slate-500')

const levelLabel = (value) => ({
  info: '信息',
  success: '成功',
  warning: '警告',
  error: '异常'
}[value] || '未知')

onMounted(loadLogs)
</script>

<template>
  <section class="space-y-6">
    <AppSectionHeading
      eyebrow="System Logs"
      title="系统日志"
      description="把 admin 的旧系统日志入口切成新页面，承接运行事件与管理动作日志。"
    >
      <template #actions>
        <button
          type="button"
          class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600"
          @click="refreshLogs"
        >
          <AppIcon name="refresh" class="text-[18px]" />
          <span>刷新日志</span>
        </button>
      </template>
    </AppSectionHeading>

    <div class="grid gap-4 md:grid-cols-4">
      <AppSurfaceCard variant="strong" padding="lg" class="space-y-3">
        <p class="text-sm font-semibold text-slate-500">日志总数</p>
        <p class="text-3xl font-black text-slate-900">{{ logs.length }}</p>
      </AppSurfaceCard>
      <AppSurfaceCard variant="strong" padding="lg" class="space-y-3">
        <p class="text-sm font-semibold text-slate-500">警告 / 异常</p>
        <p class="text-3xl font-black text-slate-900">{{ logs.filter((item) => ['warning', 'error'].includes(item.level)).length }}</p>
      </AppSurfaceCard>
      <AppSurfaceCard variant="strong" padding="lg" class="space-y-3">
        <p class="text-sm font-semibold text-slate-500">最近来源</p>
        <p class="text-lg font-black text-slate-900">{{ latestSource }}</p>
      </AppSurfaceCard>
      <AppSurfaceCard variant="strong" padding="lg" class="space-y-3">
        <p class="text-sm font-semibold text-slate-500">当前模式</p>
        <p class="text-lg font-black text-slate-900">{{ currentMode }}</p>
      </AppSurfaceCard>
    </div>

    <AppSurfaceCard variant="strong" padding="xl" class="space-y-5">
      <div class="flex flex-wrap items-center gap-3">
        <div class="min-w-[260px] flex-1">
          <input
            v-model="keyword"
            type="text"
            placeholder="搜索来源、标题或详情"
            class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none"
          >
        </div>
        <select
          v-model="level"
          class="rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none"
        >
          <option value="all">全部级别</option>
          <option value="info">信息</option>
          <option value="success">成功</option>
          <option value="warning">警告</option>
          <option value="error">异常</option>
        </select>
      </div>

      <div v-if="loading" class="space-y-3">
        <div v-for="index in 4" :key="index" class="h-24 animate-pulse rounded-[24px] bg-slate-100"></div>
      </div>

      <div v-else-if="filteredLogs.length" class="space-y-4">
        <div
          v-for="item in filteredLogs"
          :key="item.id"
          class="rounded-[24px] border border-slate-100 bg-white p-5"
        >
          <div class="flex flex-col gap-4 md:flex-row md:items-start md:justify-between">
            <div class="min-w-0">
              <div class="flex flex-wrap items-center gap-3">
                <span class="rounded-full px-3 py-1 text-xs font-black" :class="levelClass(item.level)">
                  {{ levelLabel(item.level) }}
                </span>
                <span class="text-xs font-semibold text-slate-400">{{ item.source }}</span>
              </div>
              <p class="mt-3 text-lg font-black text-slate-900">{{ item.title }}</p>
              <p class="mt-3 text-sm leading-7 text-slate-500">{{ item.detail }}</p>
            </div>

            <div class="text-right text-xs text-slate-400">
              <p>{{ item.createdAt }}</p>
              <p class="mt-2 font-semibold text-slate-500">{{ item.status }}</p>
            </div>
          </div>
        </div>
      </div>

      <AppStateBlock
        v-else
        icon="history_toggle_off"
        title="当前没有匹配的日志"
        message="可以切换日志级别，或者调整搜索词查看不同来源的运行事件。"
      />
    </AppSurfaceCard>
  </section>
</template>
