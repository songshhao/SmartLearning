<script setup>
defineProps({
  eyebrow: {
    type: String,
    default: ''
  },
  title: {
    type: String,
    default: ''
  },
  description: {
    type: String,
    default: ''
  }
})
</script>

<template>
  <div class="flex flex-col gap-2 md:flex-row md:items-end md:justify-between">
    <div class="space-y-1.5">
      <p
        v-if="eyebrow"
        class="text-[11px] font-black uppercase tracking-[0.32em] text-slate-400"
      >
        {{ eyebrow }}
      </p>
      <h2 class="text-[1.7rem] font-black tracking-tight text-slate-900 md:text-[1.9rem]">
        {{ title }}
      </h2>
      <p
        v-if="description"
        class="max-w-2xl text-[13px] leading-6 text-slate-500 md:text-sm"
      >
        {{ description }}
      </p>
    </div>

    <div v-if="$slots.actions" class="flex flex-wrap items-center gap-2">
      <slot name="actions" />
    </div>
  </div>
</template>
