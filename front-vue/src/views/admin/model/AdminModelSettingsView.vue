<script setup>
import { computed, onMounted, ref } from 'vue'
import { getAdminAiConfig, testAdminAiConfig, updateAdminAiConfig } from '../../../api/admin'
import { useToast } from '../../../composables/useToast'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'

const { success, info, warning } = useToast()

const createEmptyConfigForm = () => ({
  providerName: 'OpenAI Compatible',
  modelName: '',
  modelCode: '',
  websiteUrl: '',
  endpoint: '',
  apiKey: '',
  apiKeyMasked: '',
  temperature: 0.4,
  maxTokens: 1200,
  requestTimeoutSeconds: 120,
  maxRetryCount: 2,
  enabled: true,
  defaultModel: true,
  description: ''
})

const loading = ref(true)
const saving = ref(false)
const testing = ref(false)
const form = ref(createEmptyConfigForm())
const currentConfig = ref(null)
const testResult = ref(null)

const normalizeModel = (item = {}, index = 0) => ({
  ...item,
  id: Number(item.id || index + 1),
  providerName: item.providerName || 'OpenAI Compatible',
  modelName: item.modelName || '未命名模型',
  modelCode: item.modelCode || '',
  websiteUrl: item.websiteUrl || '',
  endpoint: item.endpoint || '',
  apiKeyMasked: item.apiKeyMasked || '',
  temperature: Number(item.temperature ?? 0.4),
  maxTokens: Number(item.maxTokens ?? 1200),
  requestTimeoutSeconds: Number(item.requestTimeoutSeconds ?? 120),
  maxRetryCount: Number(item.maxRetryCount ?? 2),
  enabled: item.enabled === undefined ? true : item.enabled === true || item.enabled === 1 || item.enabled === '1',
  defaultModel: item.defaultModel === undefined ? true : item.defaultModel === true || item.defaultModel === 1 || item.defaultModel === '1',
  description: item.description || '',
  updatedAt: item.updatedAt || ''
})

const applyForm = (model) => {
  if (!model) {
    currentConfig.value = null
    form.value = createEmptyConfigForm()
    return
  }

  currentConfig.value = model
  form.value = {
    providerName: model.providerName,
    modelName: model.modelName,
    modelCode: model.modelCode,
    websiteUrl: model.websiteUrl,
    endpoint: model.endpoint,
    apiKey: '',
    apiKeyMasked: model.apiKeyMasked,
    temperature: model.temperature,
    maxTokens: model.maxTokens,
    requestTimeoutSeconds: model.requestTimeoutSeconds,
    maxRetryCount: model.maxRetryCount,
    enabled: model.enabled,
    defaultModel: true,
    description: model.description
  }
}

const currentModelLabel = computed(() => form.value.modelName || '未配置模型')
const currentProviderLabel = computed(() => form.value.providerName || 'OpenAI Compatible')
const currentUpdateLabel = computed(() => currentConfig.value?.updatedAt || '尚未保存')

const loadConfig = async () => {
  loading.value = true
  try {
    const payload = await getAdminAiConfig()
    applyForm(payload ? normalizeModel(payload) : null)
  } catch (error) {
    applyForm(null)
    info(error.message || '加载全局 AI 配置失败')
  } finally {
    loading.value = false
  }
}

const saveConfig = async () => {
  if (!String(form.value.modelName || '').trim()) {
    warning('请先填写模型显示名称')
    return
  }

  const resolvedModelCode = String(form.value.modelCode || '').trim() || String(form.value.modelName || '').trim()
  if (!resolvedModelCode) {
    warning('请先填写模型名称')
    return
  }

  if (!String(form.value.endpoint || '').trim()) {
    warning('请先填写 API 请求地址')
    return
  }

  saving.value = true

  const nextPayload = {
    providerName: String(form.value.providerName || '').trim() || 'OpenAI Compatible',
    modelName: String(form.value.modelName || '').trim(),
    modelCode: resolvedModelCode,
    websiteUrl: String(form.value.websiteUrl || '').trim(),
    endpoint: String(form.value.endpoint || '').trim(),
    apiKey: String(form.value.apiKey || '').trim(),
    temperature: Number(form.value.temperature || 0.4),
    maxTokens: Number(form.value.maxTokens || 1200),
    requestTimeoutSeconds: Number(form.value.requestTimeoutSeconds || 120),
    maxRetryCount: Number(form.value.maxRetryCount || 2),
    enabled: Boolean(form.value.enabled),
    defaultModel: true,
    description: String(form.value.description || '').trim()
  }

  try {
    const savedPayload = await updateAdminAiConfig(nextPayload)
    const nextConfig = normalizeModel({
      ...currentConfig.value,
      ...savedPayload,
      ...nextPayload,
      apiKeyMasked: savedPayload?.apiKeyMasked || (nextPayload.apiKey ? '已更新，刷新后显示脱敏密钥' : form.value.apiKeyMasked)
    })
    applyForm(nextConfig)
    success('全局 AI 配置已保存')
  } catch (error) {
    info(error.message || '保存失败，请稍后重试')
  } finally {
    saving.value = false
  }
}

const testConfig = async () => {
  if (!String(form.value.modelName || '').trim()) {
    warning('请先填写模型显示名称')
    return
  }

  const resolvedModelCode = String(form.value.modelCode || '').trim() || String(form.value.modelName || '').trim()
  if (!resolvedModelCode) {
    warning('请先填写模型名称（接口 model）')
    return
  }

  if (!String(form.value.endpoint || '').trim()) {
    warning('请先填写 API 请求地址')
    return
  }

  if (!String(form.value.apiKey || '').trim() && !String(form.value.apiKeyMasked || '').trim()) {
    warning('请先填写 API Key')
    return
  }

  testing.value = true
  testResult.value = null

  const payload = {
    providerName: String(form.value.providerName || '').trim() || 'OpenAI Compatible',
    modelName: String(form.value.modelName || '').trim(),
    modelCode: resolvedModelCode,
    websiteUrl: String(form.value.websiteUrl || '').trim(),
    endpoint: String(form.value.endpoint || '').trim(),
    apiKey: String(form.value.apiKey || '').trim(),
    temperature: Number(form.value.temperature || 0.4),
    maxTokens: Number(form.value.maxTokens || 1200),
    requestTimeoutSeconds: Number(form.value.requestTimeoutSeconds || 120),
    maxRetryCount: Number(form.value.maxRetryCount || 2),
    enabled: Boolean(form.value.enabled),
    description: String(form.value.description || '').trim()
  }

  try {
    const result = await testAdminAiConfig(payload)
    testResult.value = result
    success(result?.message || '测试通过')
  } catch (error) {
    testResult.value = {
      ok: false,
      message: error.message || '测试失败，请稍后重试'
    }
    info(error.message || '测试失败，请稍后重试')
  } finally {
    testing.value = false
  }
}

onMounted(loadConfig)
</script>

<template>
  <section class="space-y-6">
    <AppSectionHeading
      eyebrow="Global AI Config"
      title="全局 AI 配置"
      description="后台只维护一份全局 AI 模型配置，文章创作、摘要标题润色、AI 工具箱和情绪分析都统一使用这里的配置。"
    >
      <template #actions>
        <button
          type="button"
          class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600"
          @click="loadConfig"
        >
          <AppIcon name="refresh" class="text-[18px]" />
          <span>刷新配置</span>
        </button>
      </template>
    </AppSectionHeading>

    <div class="grid gap-4 md:grid-cols-3">
      <AppSurfaceCard variant="strong" padding="lg" class="space-y-3">
        <p class="text-sm font-semibold text-slate-500">当前模型</p>
        <p class="text-2xl font-black text-slate-900">{{ currentModelLabel }}</p>
      </AppSurfaceCard>
      <AppSurfaceCard variant="strong" padding="lg" class="space-y-3">
        <p class="text-sm font-semibold text-slate-500">服务商</p>
        <p class="text-2xl font-black text-slate-900">{{ currentProviderLabel }}</p>
      </AppSurfaceCard>
      <AppSurfaceCard variant="strong" padding="lg" class="space-y-3">
        <p class="text-sm font-semibold text-slate-500">最近更新</p>
        <p class="text-lg font-black text-slate-900">{{ currentUpdateLabel }}</p>
      </AppSurfaceCard>
    </div>

    <AppSurfaceCard v-if="loading" variant="strong" padding="xl">
      <div class="h-[560px] animate-pulse rounded-[32px] bg-slate-100"></div>
    </AppSurfaceCard>

    <AppSurfaceCard v-else variant="strong" padding="xl" class="space-y-6">
      <div class="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Global Runtime</p>
          <h3 class="mt-2 text-2xl font-black text-slate-900">统一模型运行时配置</h3>
          <p class="mt-3 max-w-3xl text-sm leading-7 text-slate-500">
            这里维护的是全站唯一生效的一份 AI 配置。保存后，文章创作主对话、摘要生成、标题优化、内容润色、AI 工具箱和情绪档案分析都会共用它。
          </p>
        </div>
        <span
          class="rounded-full px-4 py-2 text-sm font-semibold"
          :class="form.enabled ? 'bg-emerald-50 text-emerald-600' : 'bg-slate-100 text-slate-500'"
        >
          {{ form.enabled ? '当前已启用' : '当前已停用' }}
        </span>
      </div>

      <div class="grid gap-6 md:grid-cols-2">
        <label class="space-y-2">
          <span class="ml-1 text-sm font-bold text-slate-500">服务商</span>
          <input v-model="form.providerName" type="text" class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none" placeholder="例如：OpenAI Compatible">
        </label>
        <label class="space-y-2">
          <span class="ml-1 text-sm font-bold text-slate-500">模型显示名称</span>
          <input v-model="form.modelName" type="text" class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none" placeholder="例如：硅基流动主模型">
        </label>
      </div>

      <div class="grid gap-6 md:grid-cols-2">
        <label class="space-y-2">
          <span class="ml-1 text-sm font-bold text-slate-500">模型名称（接口 model）</span>
          <input v-model="form.modelCode" type="text" class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none" placeholder="例如：Pro/zai-org/GLM-4.7">
          <p class="ml-1 text-xs leading-6 text-slate-400">这里填写真正传给模型接口的 `model` 值。</p>
        </label>
        <label class="space-y-2">
          <span class="ml-1 text-sm font-bold text-slate-500">官网链接</span>
          <input v-model="form.websiteUrl" type="text" class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none" placeholder="https://www.siliconflow.cn">
        </label>
      </div>

      <label class="space-y-2">
        <span class="ml-1 text-sm font-bold text-slate-500">API 请求地址</span>
        <input v-model="form.endpoint" type="text" class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none" placeholder="https://api.siliconflow.cn/v1 或完整 chat/completions 地址">
      </label>

      <label class="space-y-2">
        <span class="ml-1 text-sm font-bold text-slate-500">API Key</span>
        <input v-model="form.apiKey" type="password" class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none" :placeholder="form.apiKeyMasked || '输入新的 API Key'" autocomplete="new-password">
        <p class="ml-1 text-xs leading-6 text-slate-400">
          当前密钥：{{ form.apiKeyMasked || '未配置' }}。留空表示保持当前密钥不变。
        </p>
      </label>

      <div class="grid gap-6 md:grid-cols-4">
        <label class="space-y-2">
          <span class="ml-1 text-sm font-bold text-slate-500">Temperature</span>
          <input v-model="form.temperature" type="number" min="0" max="2" step="0.05" class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none">
        </label>
        <label class="space-y-2">
          <span class="ml-1 text-sm font-bold text-slate-500">最大 Tokens</span>
          <input v-model="form.maxTokens" type="number" min="256" step="128" class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none">
        </label>
        <label class="space-y-2">
          <span class="ml-1 text-sm font-bold text-slate-500">超时秒数</span>
          <input v-model="form.requestTimeoutSeconds" type="number" min="30" max="240" step="1" class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none">
        </label>
        <label class="space-y-2">
          <span class="ml-1 text-sm font-bold text-slate-500">重试次数</span>
          <input v-model="form.maxRetryCount" type="number" min="0" max="3" step="1" class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none">
        </label>
      </div>

      <label class="space-y-2">
        <span class="ml-1 text-sm font-bold text-slate-500">配置说明</span>
        <textarea v-model="form.description" rows="4" class="w-full rounded-[26px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium leading-7 text-slate-700 outline-none" placeholder="例如：负责文章创作、标题建议、学习规划和情绪分析。"></textarea>
      </label>

      <div class="rounded-[24px] bg-slate-50/80 p-4">
        <label class="flex items-center justify-between text-sm font-semibold text-slate-600">
          <span>启用这份全局 AI 配置</span>
          <input v-model="form.enabled" type="checkbox" class="h-4 w-4 rounded border-slate-300 text-blue-600 focus:ring-blue-500/30">
        </label>
      </div>

      <div v-if="testResult" class="rounded-[24px] border px-4 py-3" :class="testResult.ok ? 'border-emerald-200 bg-emerald-50/80' : 'border-rose-200 bg-rose-50/80'">
        <p class="text-sm font-bold" :class="testResult.ok ? 'text-emerald-700' : 'text-rose-700'">
          {{ testResult.ok ? '配置测试成功' : '配置测试失败' }}
        </p>
        <p class="mt-1 text-sm leading-6" :class="testResult.ok ? 'text-emerald-700/90' : 'text-rose-700/90'">
          {{ testResult.message }}
        </p>
        <p v-if="testResult.replyPreview" class="mt-2 rounded-2xl bg-white/80 px-3 py-2 text-xs leading-6 text-slate-600">
          模型返回：{{ testResult.replyPreview }}
        </p>
      </div>

      <div class="flex flex-wrap justify-end gap-3">
        <button
          type="button"
          class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-5 py-3 text-sm font-bold text-slate-700 shadow-sm transition hover:-translate-y-0.5 disabled:cursor-not-allowed disabled:opacity-65"
          :disabled="saving || testing || loading"
          @click="testConfig"
        >
          <AppIcon name="psychology" class="text-[18px]" />
          <span>{{ testing ? '测试中...' : '测试配置' }}</span>
        </button>
        <button
          type="button"
          class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-5 py-3 text-sm font-bold text-white shadow-lg shadow-slate-900/10 hover:-translate-y-0.5 disabled:cursor-not-allowed disabled:opacity-65"
          :disabled="saving || testing || loading"
          @click="saveConfig"
        >
          <AppIcon name="save" class="text-[18px]" />
          <span>{{ saving ? '保存中...' : '保存全局配置' }}</span>
        </button>
      </div>
    </AppSurfaceCard>
  </section>
</template>
