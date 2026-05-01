<script setup>
import { onMounted, ref } from 'vue'
import { getAdminSystemSettings, updateAdminSystemSettings } from '../../../api/admin'
import { useToast } from '../../../composables/useToast'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'

const { success, info } = useToast()

const createEmptySettings = () => ({
  siteName: '',
  siteSlogan: '',
  registrationMode: 'open',
  aiDefaultProvider: '',
  autoReviewThreshold: 0,
  uploadLimitMb: 10,
  allowComment: false,
  emailNotify: false,
  messageNotify: false,
  maintenanceMode: false,
  auditKeywords: []
})

const toBoolean = (value, fallback = false) => {
  if (value === undefined || value === null) {
    return fallback
  }
  if (typeof value === 'string') {
    return ['1', 'true', 'yes', 'on', 'enabled'].includes(value.trim().toLowerCase())
  }
  return value === true || value === 1
}

const loading = ref(true)
const saving = ref(false)
const form = ref(createEmptySettings())

const normalizeSettings = (payload = {}) => {
  const fallback = createEmptySettings()
  return {
    ...fallback,
    ...payload,
    autoReviewThreshold: Number(payload.autoReviewThreshold ?? fallback.autoReviewThreshold),
    uploadLimitMb: Number(payload.uploadLimitMb ?? fallback.uploadLimitMb),
    allowComment: toBoolean(payload.allowComment, fallback.allowComment),
    emailNotify: toBoolean(payload.emailNotify, fallback.emailNotify),
    messageNotify: toBoolean(payload.messageNotify, fallback.messageNotify),
    maintenanceMode: toBoolean(payload.maintenanceMode, fallback.maintenanceMode),
    auditKeywords: Array.isArray(payload.auditKeywords)
      ? payload.auditKeywords
      : typeof payload.auditKeywords === 'string'
        ? payload.auditKeywords.split(/[\n,，]/).map((item) => item.trim()).filter(Boolean)
        : fallback.auditKeywords
  }
}

const loadSettings = async () => {
  loading.value = true
  try {
    const payload = await getAdminSystemSettings()
    form.value = normalizeSettings(payload)
  } catch (error) {
    form.value = createEmptySettings()
    info(error.message || '加载系统设置失败')
  } finally {
    loading.value = false
  }
}

const saveSettings = async () => {
  saving.value = true

  const nextPayload = {
    ...form.value,
    autoReviewThreshold: Number(form.value.autoReviewThreshold || 0),
    uploadLimitMb: Number(form.value.uploadLimitMb || 0),
    auditKeywords: String(form.value.auditKeywords || [])
      .split(/[\n,，]/)
      .map((item) => item.trim())
      .filter(Boolean)
  }

  try {
    await updateAdminSystemSettings(nextPayload)
    success('保存系统设置')
  } catch (error) {
    info(error.message || '保存失败，已先在当前页面回显修改结果')
  } finally {
    form.value = normalizeSettings(nextPayload)
    saving.value = false
  }
}

onMounted(loadSettings)
</script>

<template>
  <section class="space-y-6">
    <AppSectionHeading
      eyebrow="System Settings"
      title="系统设置"
      description="把后台系统设置从旧页切到新架构里，先承接站点信息、审核阈值、通知策略和维护状态。"
    >
      <template #actions>
        <button
          type="button"
          class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600"
          @click="loadSettings"
        >
          <AppIcon name="refresh" class="text-[18px]" />
          <span>刷新配置</span>
        </button>
      </template>
    </AppSectionHeading>

    <div v-if="loading" class="grid gap-6 xl:grid-cols-[minmax(0,1fr)_360px]">
      <div class="h-[560px] animate-pulse rounded-[32px] bg-slate-100"></div>
      <div class="h-[560px] animate-pulse rounded-[32px] bg-slate-100"></div>
    </div>

    <div v-else class="grid gap-6 xl:grid-cols-[minmax(0,1fr)_360px]">
      <AppSurfaceCard variant="strong" padding="xl" class="space-y-6">
        <div>
          <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Platform</p>
          <h3 class="mt-2 text-2xl font-black text-slate-900">站点与审核配置</h3>
        </div>

        <div class="grid gap-6 md:grid-cols-2">
          <label class="space-y-2">
            <span class="ml-1 text-sm font-bold text-slate-500">站点名称</span>
            <input v-model="form.siteName" type="text" class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none">
          </label>
          <label class="space-y-2">
            <span class="ml-1 text-sm font-bold text-slate-500">默认 AI 服务商</span>
            <input v-model="form.aiDefaultProvider" type="text" class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none">
          </label>
        </div>

        <label class="space-y-2">
          <span class="ml-1 text-sm font-bold text-slate-500">站点副标题</span>
          <textarea v-model="form.siteSlogan" rows="3" class="w-full rounded-[26px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium leading-7 text-slate-700 outline-none"></textarea>
        </label>

        <div class="grid gap-6 md:grid-cols-3">
          <label class="space-y-2">
            <span class="ml-1 text-sm font-bold text-slate-500">注册模式</span>
            <select v-model="form.registrationMode" class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none">
              <option value="open">开放注册</option>
              <option value="invite">邀请制</option>
              <option value="closed">关闭注册</option>
            </select>
          </label>
          <label class="space-y-2">
            <span class="ml-1 text-sm font-bold text-slate-500">自动审核阈值</span>
            <input v-model="form.autoReviewThreshold" type="number" min="0" max="100" class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none">
          </label>
          <label class="space-y-2">
            <span class="ml-1 text-sm font-bold text-slate-500">上传大小上限(MB)</span>
            <input v-model="form.uploadLimitMb" type="number" min="10" class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none">
          </label>
        </div>

        <label class="space-y-2">
          <span class="ml-1 text-sm font-bold text-slate-500">审核关键词</span>
          <textarea
            :value="Array.isArray(form.auditKeywords) ? form.auditKeywords.join('\n') : form.auditKeywords"
            rows="5"
            class="w-full rounded-[26px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium leading-7 text-slate-700 outline-none"
            @input="form.auditKeywords = $event.target.value"
          ></textarea>
        </label>

        <div class="grid gap-3 md:grid-cols-2">
          <label class="flex items-center justify-between rounded-[22px] bg-slate-50/80 px-4 py-3 text-sm font-semibold text-slate-600">
            <span>允许评论</span>
            <input v-model="form.allowComment" type="checkbox" class="h-4 w-4 rounded border-slate-300 text-blue-600 focus:ring-blue-500/30">
          </label>
          <label class="flex items-center justify-between rounded-[22px] bg-slate-50/80 px-4 py-3 text-sm font-semibold text-slate-600">
            <span>维护模式</span>
            <input v-model="form.maintenanceMode" type="checkbox" class="h-4 w-4 rounded border-slate-300 text-blue-600 focus:ring-blue-500/30">
          </label>
          <label class="flex items-center justify-between rounded-[22px] bg-slate-50/80 px-4 py-3 text-sm font-semibold text-slate-600">
            <span>邮件通知</span>
            <input v-model="form.emailNotify" type="checkbox" class="h-4 w-4 rounded border-slate-300 text-blue-600 focus:ring-blue-500/30">
          </label>
          <label class="flex items-center justify-between rounded-[22px] bg-slate-50/80 px-4 py-3 text-sm font-semibold text-slate-600">
            <span>站内消息通知</span>
            <input v-model="form.messageNotify" type="checkbox" class="h-4 w-4 rounded border-slate-300 text-blue-600 focus:ring-blue-500/30">
          </label>
        </div>

        <div class="flex justify-end">
          <button
            type="button"
            class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-5 py-3 text-sm font-bold text-white shadow-lg shadow-slate-900/10 hover:-translate-y-0.5 disabled:cursor-not-allowed disabled:opacity-65"
            :disabled="saving"
            @click="saveSettings"
          >
            <AppIcon name="save" class="text-[18px]" />
            <span>{{ saving ? '保存中...' : '保存系统设置' }}</span>
          </button>
        </div>
      </AppSurfaceCard>

      <div class="space-y-6">
        <AppSurfaceCard variant="strong" padding="lg" class="space-y-5">
          <div>
            <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Snapshot</p>
            <h3 class="mt-2 text-xl font-black text-slate-900">当前运行摘要</h3>
          </div>
          <div class="grid gap-3">
            <div class="rounded-[22px] bg-slate-50/80 p-4">
              <p class="text-xs font-semibold text-slate-400">站点名称</p>
              <p class="mt-2 text-lg font-black text-slate-900">{{ form.siteName }}</p>
            </div>
            <div class="rounded-[22px] bg-slate-50/80 p-4">
              <p class="text-xs font-semibold text-slate-400">注册模式</p>
              <p class="mt-2 text-lg font-black text-slate-900">{{ form.registrationMode }}</p>
            </div>
            <div class="rounded-[22px] bg-slate-50/80 p-4">
              <p class="text-xs font-semibold text-slate-400">默认 AI 服务商</p>
              <p class="mt-2 text-lg font-black text-slate-900">{{ form.aiDefaultProvider }}</p>
            </div>
          </div>
        </AppSurfaceCard>

        <AppSurfaceCard variant="ghost" padding="lg" class="space-y-4">
          <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Strategy</p>
          <div class="space-y-3 text-sm leading-7 text-slate-500">
            <p>自动审核分达到阈值会直接公开，低于阈值会进入待审核。</p>
            <p>维护模式适合在数据库迁移、模型切换或消息系统升级时临时开启。</p>
            <p>邮件通知与站内消息建议至少保留一种开启，避免关键治理通知漏发。</p>
          </div>
        </AppSurfaceCard>
      </div>
    </div>
  </section>
</template>
