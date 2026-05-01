<script setup>
defineProps({
  icon: {
    type: String,
    default: 'auto_awesome'
  },
  title: {
    type: String,
    default: ''
  },
  message: {
    type: String,
    default: ''
  },
  actionLabel: {
    type: String,
    default: ''
  }
})

defineEmits(['action'])
</script>

<template>
  <div class="sl-state-block">
    <span class="sl-state-block__icon">
      <AppIcon :name="icon" class="text-[28px]" />
    </span>

    <div class="space-y-2">
      <h3 class="text-lg font-black text-slate-900">
        {{ title }}
      </h3>
      <p class="max-w-xl text-sm leading-6 text-slate-500">
        {{ message }}
      </p>
    </div>

    <button
      v-if="actionLabel"
      type="button"
      class="inline-flex items-center gap-2 rounded-full bg-slate-900 px-4 py-2 text-sm font-semibold text-white hover:-translate-y-0.5"
      @click="$emit('action')"
    >
      <span>{{ actionLabel }}</span>
      <AppIcon name="arrow_forward" class="text-[18px]" />
    </button>
  </div>
</template>
