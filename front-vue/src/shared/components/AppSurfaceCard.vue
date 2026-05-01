<script setup>
import { computed } from 'vue'

const props = defineProps({
  as: {
    type: String,
    default: 'section'
  },
  variant: {
    type: String,
    default: 'default'
  },
  padding: {
    type: String,
    default: 'lg'
  },
  hoverable: {
    type: Boolean,
    default: false
  }
})

const variantClass = computed(() => {
  const variants = {
    default: '',
    strong: 'sl-card--strong',
    muted: 'sl-card--muted',
    tint: 'sl-card--tint',
    ghost: 'sl-card--ghost'
  }

  return variants[props.variant] || variants.default
})

const paddingClass = computed(() => {
  const paddings = {
    sm: 'sl-card--pad-sm',
    md: 'sl-card--pad-md',
    lg: 'sl-card--pad-lg',
    xl: 'sl-card--pad-xl'
  }

  return paddings[props.padding] || paddings.lg
})
</script>

<template>
  <component
    :is="as"
    class="sl-card"
    :class="[variantClass, paddingClass, hoverable ? 'sl-card--hover' : '']"
  >
    <slot />
  </component>
</template>
