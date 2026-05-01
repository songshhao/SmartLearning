<script setup>
const props = defineProps({
  visible: {
    type: Boolean,
    default: false
  },
  title: {
    type: String,
    default: 'AI 正在生成内容'
  },
  description: {
    type: String,
    default: '请稍等片刻，生成完成后会自动展示结果。'
  }
})
</script>

<template>
  <Teleport to="body">
    <div
      v-if="visible"
      class="fixed inset-0 z-[120] flex items-center justify-center bg-slate-950/48 backdrop-blur-[2px]"
    >
      <div class="mx-4 flex w-full max-w-[360px] flex-col items-center rounded-[28px] bg-white px-7 py-8 text-center shadow-2xl shadow-slate-950/20">
        <div class="relative flex h-16 w-16 items-center justify-center">
          <span class="absolute inset-0 rounded-full border-4 border-blue-100"></span>
          <span class="absolute inset-0 rounded-full border-4 border-transparent border-t-blue-600 border-r-cyan-400 animate-spin"></span>
          <AppIcon name="auto_awesome" class="text-[22px] text-blue-600" />
        </div>
        <p class="mt-5 text-lg font-black text-slate-900">{{ title }}</p>
        <p class="mt-2 text-sm leading-7 text-slate-500">{{ description }}</p>
      </div>
    </div>
  </Teleport>
</template>
