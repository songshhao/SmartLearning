<script setup>
import { computed } from 'vue'
import { normalizeMediaAssetUrl } from '../../utils/mediaAssets'

const props = defineProps({
  src: {
    type: String,
    default: ''
  },
  alt: {
    type: String,
    default: ''
  },
  fallback: {
    type: String,
    default: '智'
  }
})

const resolvedSrc = computed(() => normalizeMediaAssetUrl(props.src))
const resolvedFallback = computed(() => {
  const value = String(props.fallback || props.alt || '智').trim()
  return value ? value.slice(0, 1).toUpperCase() : '智'
})
</script>

<template>
  <div class="sl-avatar overflow-hidden bg-slate-100 text-slate-600">
    <img
      v-if="resolvedSrc"
      :src="resolvedSrc"
      :alt="alt || resolvedFallback"
      class="h-full w-full object-cover"
    >
    <span v-else>{{ resolvedFallback }}</span>
  </div>
</template>
