<script setup>
import { computed, ref, watch } from 'vue'

const FULLSCREEN_STORAGE_KEY = 'smartlearning:ai-tool-dialog:fullscreen'

const props = defineProps({
  open: {
    type: Boolean,
    default: false
  },
  eyebrow: {
    type: String,
    default: 'AI Tool'
  },
  title: {
    type: String,
    default: 'AI 工具'
  },
  subtitle: {
    type: String,
    default: ''
  },
  icon: {
    type: String,
    default: 'auto_awesome'
  },
  size: {
    type: String,
    default: 'xl'
  },
  loading: {
    type: Boolean,
    default: false
  },
  progressValue: {
    type: Number,
    default: 0
  }
})

const emit = defineEmits(['close'])

const fullscreen = ref(false)

const readStoredFullscreen = () => {
  try {
    return window.localStorage.getItem(FULLSCREEN_STORAGE_KEY) === '1'
  } catch {
    return false
  }
}

const persistFullscreen = () => {
  try {
    window.localStorage.setItem(FULLSCREEN_STORAGE_KEY, fullscreen.value ? '1' : '0')
  } catch {
    // ignore storage errors
  }
}

const dialogWidthClass = computed(() => {
  if (props.size === 'lg') {
    return 'max-w-[860px]'
  }

  if (props.size === '2xl') {
    return 'max-w-[1180px]'
  }

  return 'max-w-[1040px]'
})

const headerClass = computed(() => [
  'flex items-start justify-between gap-4 border-b border-slate-100',
  fullscreen.value ? 'sticky top-0 z-10 bg-white px-4 py-3 md:px-5' : 'px-6 py-5 md:px-8',
  fullscreen.value ? 'shadow-sm shadow-slate-900/5' : ''
])

const progressClass = computed(() => {
  return [
    'border-b border-slate-100 bg-slate-50/85',
    fullscreen.value ? 'sticky top-[88px] z-[9] px-4 py-2.5 md:px-5' : 'px-6 py-3 md:px-8'
  ]
})

const contentClass = computed(() => {
  return [
    'min-h-0 flex-1 overflow-y-auto',
    fullscreen.value ? 'px-4 py-4 md:px-5' : 'px-6 py-6 md:px-8'
  ]
})

const contentInnerClass = computed(() => {
  return fullscreen.value ? 'mx-auto w-full max-w-[1360px]' : ''
})

const toggleFullscreen = () => {
  fullscreen.value = !fullscreen.value
  persistFullscreen()
}

const progressPercent = computed(() => Math.max(0, Math.min(100, Number(props.progressValue || 0))))

watch(
  () => props.open,
  (isOpen) => {
    if (isOpen) {
      fullscreen.value = readStoredFullscreen()
    }
  }
)
</script>

<template>
  <Teleport to="body">
    <div
      v-if="open"
      class="fixed inset-0 z-[95] flex items-center justify-center bg-slate-950/40 px-4 py-6"
      @click="emit('close')"
    >
      <div
        class="flex w-full flex-col overflow-hidden bg-white shadow-2xl shadow-slate-900/20"
        :class="[
          fullscreen ? 'fixed inset-3 max-w-none rounded-[28px]' : dialogWidthClass,
          fullscreen ? 'h-[calc(100vh-24px)]' : 'max-h-[88vh] rounded-[32px]'
        ]"
        role="dialog"
        aria-modal="true"
        :aria-label="title"
        @click.stop
      >
        <div :class="headerClass">
          <div class="min-w-0 flex-1">
            <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">{{ eyebrow }}</p>
            <div class="mt-3 flex items-start gap-3">
              <span class="inline-flex h-12 w-12 shrink-0 items-center justify-center rounded-[18px] bg-blue-50 text-blue-600">
                <AppIcon :name="icon" class="text-[22px]" />
              </span>
              <div class="min-w-0">
                <h3 class="text-2xl font-black text-slate-900">{{ title }}</h3>
                <p v-if="subtitle" class="mt-1 text-sm leading-7 text-slate-500">{{ subtitle }}</p>
              </div>
            </div>
          </div>

          <div class="flex shrink-0 items-center gap-2">
            <button
              type="button"
              class="inline-flex h-11 w-11 items-center justify-center rounded-full bg-slate-100 text-slate-500 transition hover:bg-slate-200 hover:text-slate-900"
              @click="toggleFullscreen"
            >
              <AppIcon :name="fullscreen ? 'fullscreen_exit' : 'fullscreen'" class="text-[20px]" />
            </button>
            <button
              type="button"
              class="inline-flex h-11 w-11 items-center justify-center rounded-full bg-slate-100 text-slate-500 transition hover:bg-slate-200 hover:text-slate-900"
              @click="emit('close')"
            >
              <AppIcon name="close" class="text-[20px]" />
            </button>
          </div>
        </div>

        <div
          v-if="loading"
          :class="progressClass"
        >
          <div class="flex items-center justify-between gap-3 text-xs font-bold uppercase tracking-[0.24em] text-slate-500">
            <span>AI 正在生成内容</span>
            <span>{{ Math.round(progressPercent) }}%</span>
          </div>
          <div class="mt-2 h-2 overflow-hidden rounded-full bg-slate-200">
            <div
              class="h-full rounded-full bg-blue-600 transition-[width] duration-200 ease-out"
              :style="{ width: `${progressPercent}%` }"
            ></div>
          </div>
        </div>

        <div :class="contentClass">
          <div :class="contentInnerClass">
            <slot />
          </div>
        </div>
      </div>
    </div>
  </Teleport>
</template>
