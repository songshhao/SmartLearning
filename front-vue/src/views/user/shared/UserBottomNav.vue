<script setup>
import { computed } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { isRouteActive, mobileNavItems, resolveNavigationItems } from './navigation'

const props = defineProps({
  isAuthenticated: {
    type: Boolean,
    default: false
  }
})

const route = useRoute()
const navItems = computed(() => resolveNavigationItems(mobileNavItems, props.isAuthenticated))
</script>

<template>
  <nav class="fixed inset-x-0 bottom-0 z-50 border-t border-slate-200/80 bg-white/95 shadow-[0_-14px_28px_rgba(21,87,255,0.06)] md:hidden">
    <div class="mx-auto grid max-w-xl grid-cols-4 gap-1 px-2 py-1.5">
      <RouterLink
        v-for="item in navItems"
        :key="item.label"
        :to="item.to"
        class="flex min-h-[54px] flex-col items-center justify-center gap-0.5 rounded-2xl px-1 text-[10px] font-bold leading-tight"
        :class="isRouteActive(route, item)
          ? 'bg-blue-50 text-blue-600'
          : 'text-slate-400 hover:bg-slate-100 hover:text-slate-700'"
      >
        <AppIcon :name="item.icon" class="text-[20px]" />
        <span>{{ item.label }}</span>
      </RouterLink>
    </div>
  </nav>
</template>
