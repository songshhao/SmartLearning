<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { getWhoAMI, login, registerWithCode, sendEmailCode } from '../../../api/auth'
import { getPublicSystemSettings } from '../../../api/system'
import { useToast } from '../../../composables/useToast'
import { persistAuthSession } from '../shared/session'

const router = useRouter()
const { success, warning, error: toastError, info } = useToast()

const mode = ref('login')
const loading = ref(false)
const codeSending = ref(false)
const countdown = ref(0)
const showPassword = ref(false)
const brandSettings = ref({
  siteName: '智学 AI 社区',
  siteSlogan: '让学习、创作与协作在同一条工作流里完成闭环。'
})

const form = ref({
  account: '',
  password: '',
  code: '',
  nickname: ''
})

let timerId = null

const isLoginMode = computed(() => mode.value === 'login')
const brandSiteName = computed(() => brandSettings.value.siteName || '智学 AI 社区')
const brandSiteSlogan = computed(() => brandSettings.value.siteSlogan || '让学习、创作与协作在同一条工作流里完成闭环。')

const clearCountdown = () => {
  if (timerId) {
    window.clearInterval(timerId)
    timerId = null
  }
}

const startCountdown = () => {
  clearCountdown()
  countdown.value = 60
  timerId = window.setInterval(() => {
    countdown.value -= 1
    if (countdown.value <= 0) {
      clearCountdown()
      countdown.value = 0
    }
  }, 1000)
}

const loadPublicBrand = async () => {
  try {
    const payload = await getPublicSystemSettings()
    brandSettings.value = {
      siteName: String(payload?.siteName || brandSettings.value.siteName || '智学 AI 社区').trim() || '智学 AI 社区',
      siteSlogan: String(payload?.siteSlogan || brandSettings.value.siteSlogan || '让学习、创作与协作在同一条工作流里完成闭环。').trim() || '让学习、创作与协作在同一条工作流里完成闭环。'
    }
  } catch {
    // 保持默认站点文案作为回退。
  }
}

const syncUserProfile = async (token, fallbackNickname) => {
  try {
    const profile = await getWhoAMI()
    persistAuthSession({ token, user: profile, fallbackNickname })
  } catch {
    persistAuthSession({
      token,
      user: {
        nickname: fallbackNickname,
        headline: '已进入智学 AI 社区，开始构建你的学习与创作节奏。'
      },
      fallbackNickname
    })
  }
}

const finalizeLogin = async (payload, fallbackNickname) => {
  if (!payload?.token) {
    info('已完成登录流程，正在进入社区首页')
    router.push('/')
    return
  }

  await syncUserProfile(payload.token, fallbackNickname)
  success('欢迎回来，开始今天的学习创作吧')
  router.push('/')
}

const handleSendCode = async () => {
  if (!form.value.account.trim()) {
    warning('请输入注册邮箱')
    return
  }

  if (!form.value.account.includes('@')) {
    warning('当前注册页仅支持邮箱验证码')
    return
  }

  codeSending.value = true

  try {
    await sendEmailCode(form.value.account.trim())
    success('验证码已发送，请留意邮箱')
    startCountdown()
  } catch (error) {
    toastError(error.message || '验证码发送失败')
  } finally {
    codeSending.value = false
  }
}

const handleSubmit = async () => {
  if (!form.value.account.trim()) {
    warning(isLoginMode.value ? '请输入登录账号' : '请输入注册邮箱')
    return
  }

  loading.value = true

  try {
    if (isLoginMode.value) {
      if (!form.value.password.trim()) {
        warning('请输入登录密码')
        return
      }

      const payload = await login({
        account: form.value.account.trim(),
        password: form.value.password
      })

      await finalizeLogin(payload, form.value.nickname || '智学体验官')
      return
    }

    if (!form.value.code.trim() || !form.value.nickname.trim() || !form.value.password.trim()) {
      warning('请完整填写注册信息')
      return
    }

    await registerWithCode({
      account: form.value.account.trim(),
      code: form.value.code.trim(),
      nickname: form.value.nickname.trim(),
      password: form.value.password
    })

    success('注册成功，正在为你自动登录')

    const payload = await login({
      account: form.value.account.trim(),
      password: form.value.password
    })

    await finalizeLogin(payload, form.value.nickname.trim())
  } catch (error) {
    toastError(error.message || '认证失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

onBeforeUnmount(() => {
  clearCountdown()
})

onMounted(() => {
  loadPublicBrand()
})
</script>

<template>
  <section class="mx-auto flex min-h-[calc(100vh-2rem)] max-w-6xl items-center justify-center">
    <div class="grid w-full overflow-hidden rounded-[32px] border border-white/70 bg-white/72 shadow-[0_32px_80px_rgba(21,87,255,0.12)] backdrop-blur-xl md:grid-cols-[1.06fr_0.94fr]">
      <div class="sl-mesh-banner relative hidden min-h-[680px] overflow-hidden p-12 text-white md:flex md:flex-col md:justify-between">
        <div class="relative z-10 space-y-8">
          <div class="flex items-center gap-3">
            <span class="inline-flex h-12 w-12 items-center justify-center rounded-2xl bg-white/16 text-white shadow-lg shadow-black/10">
              <AppIcon name="smart_toy" class="text-[24px]" />
            </span>
            <div>
              <p class="text-xl font-black tracking-tight">{{ brandSiteName }}</p>
              <p class="text-[11px] font-semibold uppercase tracking-[0.32em] text-white/72">
                Learn · Create · Share
              </p>
            </div>
          </div>

          <div class="space-y-5">
            <p class="text-[11px] font-black uppercase tracking-[0.4em] text-white/75">New Creator Flow</p>
            <h1 class="max-w-md text-5xl font-black leading-tight tracking-tight">
              开启你的
              <span class="text-cyan-100">智能学习</span>
              与创作之旅
            </h1>
            <p class="max-w-md text-base leading-7 text-white/82">
              {{ brandSiteSlogan }}
            </p>
          </div>
        </div>

        <div class="relative z-10 space-y-5">
          <div class="flex -space-x-3">
            <span class="sl-avatar h-11 w-11 border border-white/35 text-sm">创</span>
            <span class="sl-avatar h-11 w-11 border border-white/35 text-sm">学</span>
            <span class="sl-avatar h-11 w-11 border border-white/35 text-sm">组</span>
            <span class="inline-flex h-11 min-w-11 items-center justify-center rounded-full border border-white/35 bg-white/16 px-3 text-xs font-black">10k+</span>
          </div>
          <div class="grid gap-3 sm:grid-cols-3">
            <div class="rounded-2xl border border-white/15 bg-white/10 p-4">
              <p class="text-2xl font-black">20k+</p>
              <p class="mt-1 text-xs text-white/72">活跃创作者</p>
            </div>
            <div class="rounded-2xl border border-white/15 bg-white/10 p-4">
              <p class="text-2xl font-black">128</p>
              <p class="mt-1 text-xs text-white/72">学习小组</p>
            </div>
            <div class="rounded-2xl border border-white/15 bg-white/10 p-4">
              <p class="text-2xl font-black">3.6k</p>
              <p class="mt-1 text-xs text-white/72">周新增内容</p>
            </div>
          </div>
        </div>
      </div>

      <div class="flex flex-col justify-center bg-white/74 p-8 sm:p-12 lg:p-16">
        <div class="mb-10 space-y-2 text-center md:text-left">
          <p class="text-[11px] font-black uppercase tracking-[0.34em] text-slate-400">Auth Portal</p>
          <h2 class="text-3xl font-black tracking-tight text-slate-900 md:text-4xl">
            {{ isLoginMode ? '欢迎回来' : '创建你的创作者身份' }}
          </h2>
          <p class="text-sm leading-6 text-slate-500">
            {{ isLoginMode ? '使用账号密码继续你的学习与创作流程。' : '注册后即可进入视频发布、AI 写作与学习小组协作。' }}
          </p>
        </div>

        <div class="mb-8 grid grid-cols-2 gap-2 rounded-full bg-slate-100/90 p-1">
          <button
            type="button"
            class="rounded-full px-4 py-3 text-sm font-bold"
            :class="isLoginMode ? 'bg-white text-blue-600 shadow-sm' : 'text-slate-500 hover:text-slate-900'"
            @click="mode = 'login'"
          >
            邮箱登录
          </button>
          <button
            type="button"
            class="rounded-full px-4 py-3 text-sm font-bold"
            :class="!isLoginMode ? 'bg-white text-blue-600 shadow-sm' : 'text-slate-500 hover:text-slate-900'"
            @click="mode = 'register'"
          >
            邮箱注册
          </button>
        </div>

        <form class="space-y-5" @submit.prevent="handleSubmit">
          <div class="space-y-2">
            <label class="ml-1 text-xs font-black uppercase tracking-[0.24em] text-slate-400">
              {{ isLoginMode ? '登录账号' : '注册邮箱' }}
            </label>
            <div class="flex items-center gap-3 rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 shadow-sm">
              <AppIcon name="mail" class="text-slate-400" />
              <input
                v-model="form.account"
                type="text"
                class="w-full bg-transparent text-sm font-medium text-slate-700 outline-none placeholder:text-slate-400"
                :placeholder="isLoginMode ? '手机号 / 邮箱 / 智学账号' : 'example@zhixue.ai'"
              >
            </div>
          </div>

          <div v-if="!isLoginMode" class="space-y-2">
            <label class="ml-1 text-xs font-black uppercase tracking-[0.24em] text-slate-400">验证码</label>
            <div class="flex gap-3">
              <div class="flex flex-1 items-center gap-3 rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 shadow-sm">
                <AppIcon name="shield" class="text-slate-400" />
                <input
                  v-model="form.code"
                  type="text"
                  class="w-full bg-transparent text-sm font-medium text-slate-700 outline-none placeholder:text-slate-400"
                  placeholder="请输入邮箱验证码"
                >
              </div>
              <button
                type="button"
                class="shrink-0 rounded-[22px] border border-blue-100 bg-blue-50 px-4 py-3 text-sm font-bold text-blue-600 hover:-translate-y-0.5 disabled:cursor-not-allowed disabled:opacity-55"
                :disabled="codeSending || countdown > 0"
                @click="handleSendCode"
              >
                {{ countdown > 0 ? `${countdown}s` : '获取验证码' }}
              </button>
            </div>
          </div>

          <div v-if="!isLoginMode" class="space-y-2">
            <label class="ml-1 text-xs font-black uppercase tracking-[0.24em] text-slate-400">社区昵称</label>
            <div class="flex items-center gap-3 rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 shadow-sm">
              <AppIcon name="badge" class="text-slate-400" />
              <input
                v-model="form.nickname"
                type="text"
                class="w-full bg-transparent text-sm font-medium text-slate-700 outline-none placeholder:text-slate-400"
                placeholder="给自己起个有记忆点的名字"
              >
            </div>
          </div>

          <div class="space-y-2">
            <div class="ml-1 flex items-center justify-between">
              <label class="text-xs font-black uppercase tracking-[0.24em] text-slate-400">登录密码</label>
              <button
                v-if="isLoginMode"
                type="button"
                class="text-xs font-bold text-blue-600 hover:text-blue-700"
              >
                忘记密码？
              </button>
            </div>

            <div class="flex items-center gap-3 rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 shadow-sm">
              <AppIcon name="lock" class="text-slate-400" />
              <input
                v-model="form.password"
                :type="showPassword ? 'text' : 'password'"
                class="w-full bg-transparent text-sm font-medium text-slate-700 outline-none placeholder:text-slate-400"
                :placeholder="isLoginMode ? '请输入你的密码' : '设置 8 位以上密码'"
              >
              <button
                type="button"
                class="inline-flex text-slate-400 hover:text-slate-700"
                @click="showPassword = !showPassword"
              >
                <AppIcon :name="showPassword ? 'visibility_off' : 'visibility'" />
              </button>
            </div>
          </div>

          <button
            type="submit"
            class="inline-flex w-full items-center justify-center gap-2 rounded-[24px] bg-slate-900 px-6 py-4 text-base font-bold text-white shadow-xl shadow-slate-900/12 hover:-translate-y-0.5 disabled:cursor-not-allowed disabled:opacity-65"
            :disabled="loading"
          >
            <AppIcon :name="isLoginMode ? 'login' : 'person_add'" class="text-[20px]" />
            <span>{{ loading ? '处理中...' : (isLoginMode ? '立即登录' : '注册并进入社区') }}</span>
          </button>
        </form>

        <div class="my-8 flex items-center gap-4">
          <span class="h-px flex-1 bg-slate-200"></span>
          <span class="text-[11px] font-black uppercase tracking-[0.32em] text-slate-400">Creator Ready</span>
          <span class="h-px flex-1 bg-slate-200"></span>
        </div>

        <div class="grid gap-3 sm:grid-cols-3">
          <div class="rounded-[22px] border border-white/70 bg-slate-50/80 p-4">
            <p class="text-sm font-black text-slate-900">AI 写作</p>
            <p class="mt-2 text-xs leading-5 text-slate-500">快速整理提纲、润色表达并沉淀内容模版。</p>
          </div>
          <div class="rounded-[22px] border border-white/70 bg-slate-50/80 p-4">
            <p class="text-sm font-black text-slate-900">视频发布</p>
            <p class="mt-2 text-xs leading-5 text-slate-500">围绕“发布视频”这条创作流快速完成封面与文案。</p>
          </div>
          <div class="rounded-[22px] border border-white/70 bg-slate-50/80 p-4">
            <p class="text-sm font-black text-slate-900">学习小组</p>
            <p class="mt-2 text-xs leading-5 text-slate-500">把学习目标拆成共创任务，持续获得同伴反馈。</p>
          </div>
        </div>

        <p class="mt-8 text-center text-xs leading-6 text-slate-400 md:text-left">
          点击继续即代表你已同意
          <span class="font-bold text-blue-600">《用户服务协议》</span>
          与
          <span class="font-bold text-blue-600">《隐私保护政策》</span>
        </p>
      </div>
    </div>
  </section>
</template>
