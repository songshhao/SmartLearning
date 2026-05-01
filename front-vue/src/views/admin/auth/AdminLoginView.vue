<script setup>
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { getWhoAMI, login } from '../../../api/auth'
import { useToast } from '../../../composables/useToast'
import { clearAuthSession, persistAuthSession } from '../../user/shared/session'

const router = useRouter()
const { success, warning, error: toastError } = useToast()

const loading = ref(false)
const showPassword = ref(false)
const keepSignedIn = ref(true)
const captchaInput = ref('')
const captchaSeed = ref('A7K9')
const form = ref({
  account: '',
  password: ''
})

const generatedCaptcha = computed(() => captchaSeed.value)

const refreshCaptcha = () => {
  const pool = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'
  captchaSeed.value = Array.from({ length: 4 }, () => pool[Math.floor(Math.random() * pool.length)]).join('')
}

const syncAdminProfile = async (token, fallbackAccount) => {
  try {
    const profile = await getWhoAMI()
    const role = String(profile?.role || profile?.userRole || '').toUpperCase()
    if (role && role !== 'ADMIN') {
      throw new Error('当前账号不是管理员，无法进入管理后台')
    }

    persistAuthSession({
      token,
      user: {
        ...profile,
        role: 'ADMIN',
        badge: profile?.badge || '社区管理者',
        headline: profile?.headline || '负责内容审核、数据看板与系统治理。'
      },
      fallbackNickname: fallbackAccount
    })
  } catch (error) {
    if (String(error?.message || '').includes('不是管理员')) {
      throw error
    }

    persistAuthSession({
      token,
      user: {
        nickname: fallbackAccount,
        role: 'ADMIN',
        badge: '社区管理者',
        headline: '负责内容审核、数据看板与系统治理。'
      },
      fallbackNickname: fallbackAccount
    })
  }
}

const handleSubmit = async () => {
  if (!form.value.account.trim()) {
    warning('请输入管理员账号')
    return
  }

  if (!form.value.password.trim()) {
    warning('请输入密码')
    return
  }

  if (captchaInput.value.trim().toUpperCase() !== generatedCaptcha.value) {
    warning('图形验证码不正确')
    refreshCaptcha()
    return
  }

  loading.value = true

  try {
    const payload = await login({
      account: form.value.account.trim(),
      password: form.value.password
    })

    if (!payload?.token) {
      throw new Error('登录成功但未获取到有效 token')
    }

    await syncAdminProfile(payload.token, form.value.account.trim())

    if (!keepSignedIn.value) {
      window.sessionStorage.setItem('admin-login-once', '1')
    }

    success('欢迎进入智学管理系统')
    router.push('/')
  } catch (error) {
    clearAuthSession()
    refreshCaptcha()
    toastError(error.message || '登录失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

refreshCaptcha()
</script>

<template>
  <section class="relative flex min-h-screen flex-col overflow-hidden bg-slate-50 text-slate-900">
    <div class="pointer-events-none absolute inset-0">
      <div class="absolute inset-0 opacity-60" style="background-image: radial-gradient(circle at 1px 1px, rgba(0,80,203,0.08) 1px, transparent 0); background-size: 40px 40px;"></div>
      <div class="absolute right-[-8%] top-[-12%] h-[42rem] w-[42rem] rounded-full bg-blue-500/10 blur-[140px]"></div>
      <div class="absolute bottom-[-18%] left-[-10%] h-[36rem] w-[36rem] rounded-full bg-cyan-400/10 blur-[160px]"></div>
    </div>

    <main class="relative z-10 flex flex-1 items-center justify-center px-6 py-16">
      <div class="w-full max-w-[480px]">
        <div class="mb-10 text-center">
          <div class="mx-auto mb-6 inline-flex h-16 w-16 items-center justify-center rounded-2xl bg-blue-600 text-white shadow-[0_18px_40px_rgba(0,102,255,0.24)]">
            <AppIcon name="security" class="text-[34px]" />
          </div>
          <h1 class="text-3xl font-black tracking-tight text-slate-900">智学管理系统</h1>
          <p class="mt-2 text-sm tracking-wide text-slate-500">Intelligent Learning Management Center</p>
        </div>

        <div class="rounded-[28px] border border-white/60 bg-white/78 p-8 shadow-[0_32px_70px_-20px_rgba(0,80,203,0.14)] backdrop-blur-xl sm:p-10">
          <form class="space-y-6" @submit.prevent="handleSubmit">
            <div class="space-y-2">
              <label class="px-1 text-xs font-semibold uppercase tracking-[0.28em] text-slate-400">管理员账号</label>
              <div class="relative">
                <AppIcon name="person" class="absolute left-4 top-1/2 -translate-y-1/2 text-slate-400" />
                <input
                  v-model="form.account"
                  type="text"
                  class="w-full rounded-2xl border-none bg-slate-100/90 py-4 pl-12 pr-4 text-sm text-slate-700 outline-none ring-0 focus:bg-white focus:ring-4 focus:ring-blue-500/10"
                  placeholder="请输入用户名"
                >
              </div>
            </div>

            <div class="space-y-2">
              <label class="px-1 text-xs font-semibold uppercase tracking-[0.28em] text-slate-400">密码</label>
              <div class="relative">
                <AppIcon name="lock" class="absolute left-4 top-1/2 -translate-y-1/2 text-slate-400" />
                <input
                  v-model="form.password"
                  :type="showPassword ? 'text' : 'password'"
                  class="w-full rounded-2xl border-none bg-slate-100/90 py-4 pl-12 pr-12 text-sm text-slate-700 outline-none ring-0 focus:bg-white focus:ring-4 focus:ring-blue-500/10"
                  placeholder="请输入密码"
                >
                <button
                  type="button"
                  class="absolute right-4 top-1/2 -translate-y-1/2 text-slate-400 transition hover:text-slate-700"
                  @click="showPassword = !showPassword"
                >
                  <AppIcon :name="showPassword ? 'visibility_off' : 'visibility'" class="text-[20px]" />
                </button>
              </div>
            </div>

            <div class="space-y-2">
              <label class="px-1 text-xs font-semibold uppercase tracking-[0.28em] text-slate-400">图形验证码</label>
              <div class="flex gap-3">
                <div class="relative min-w-0 flex-1">
                  <AppIcon name="verified_user" class="absolute left-4 top-1/2 -translate-y-1/2 text-slate-400" />
                  <input
                    v-model="captchaInput"
                    type="text"
                    class="w-full rounded-2xl border-none bg-slate-100/90 py-4 pl-12 pr-4 text-sm uppercase tracking-[0.32em] text-slate-700 outline-none ring-0 focus:bg-white focus:ring-4 focus:ring-blue-500/10"
                    placeholder="验证码"
                  >
                </div>
                <button
                  type="button"
                  class="flex w-32 shrink-0 items-center justify-center rounded-2xl border border-slate-200 bg-white px-4 text-lg font-black tracking-[0.32em] text-blue-600 shadow-sm transition hover:-translate-y-0.5"
                  @click="refreshCaptcha"
                >
                  {{ generatedCaptcha }}
                </button>
              </div>
            </div>

            <div class="pt-2">
              <button
                type="submit"
                class="inline-flex w-full items-center justify-center gap-2 rounded-2xl bg-blue-600 px-5 py-4 text-sm font-black text-white shadow-[0_16px_32px_-12px_rgba(0,80,203,0.45)] transition hover:-translate-y-0.5"
                :disabled="loading"
              >
                <span>{{ loading ? '登录中...' : '进入系统' }}</span>
                <AppIcon name="login" class="text-[18px]" />
              </button>

              <div class="mt-6 flex items-center justify-between gap-4 text-xs">
                <label class="inline-flex cursor-pointer items-center gap-2 text-slate-500">
                  <input v-model="keepSignedIn" type="checkbox" class="h-4 w-4 rounded border-slate-300 text-blue-600 focus:ring-blue-500/30">
                  <span>保持登录状态</span>
                </label>
                <span class="font-medium text-blue-600">仅限管理员账号</span>
              </div>
            </div>
          </form>
        </div>
      </div>
    </main>

    <footer class="relative z-10 flex flex-col items-center justify-between gap-4 px-8 py-10 text-xs text-slate-400 md:flex-row">
      <div class="flex items-center gap-6">
        <div class="flex items-center gap-2">
          <span class="h-1.5 w-1.5 rounded-full bg-emerald-500"></span>
          <span>系统状态：正常运行</span>
        </div>
        <span class="hidden h-4 w-px bg-slate-200 md:block"></span>
        <span>智学管理系统 V2.0.4</span>
      </div>
      <span>© 2024 ZHIXUE AI TECHNOLOGY CO., LTD. ALL RIGHTS RESERVED.</span>
    </footer>

    <div class="absolute left-0 top-0 z-20 h-1.5 w-full bg-gradient-to-r from-blue-600 via-cyan-500 to-blue-400"></div>
  </section>
</template>
