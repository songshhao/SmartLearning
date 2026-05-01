<script setup>
import { computed } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { getAvatarFallback } from './session'
import { isRouteActive, resolveNavigationItems, sideNavSections } from './navigation'

const props = defineProps({
  user: {
    type: Object,
    default: () => ({})
  },
  isAuthenticated: {
    type: Boolean,
    default: false
  }
})

const route = useRoute()
const avatarFallback = computed(() => getAvatarFallback(props.user))
const navSections = computed(() => sideNavSections.map((section) => ({
  ...section,
  items: resolveNavigationItems(section.items, props.isAuthenticated)
})))
</script>

<template>
  <aside class="fixed left-0 top-[var(--sl-nav-height)] hidden h-[calc(100vh-var(--sl-nav-height))] w-[var(--sl-side-width)] flex-col border-r border-slate-200/80 bg-white/96 p-3.5 md:flex">
    <div class="px-2.5 pb-5 pt-2">
      <p class="text-[11px] font-black uppercase tracking-[0.32em] text-slate-400">个人空间</p>
      <div class="mt-3 rounded-[24px] bg-[linear-gradient(145deg,#0e49e6,#1f7dfd)] p-3.5 text-white shadow-xl shadow-blue-500/15">
        <div class="flex items-center gap-3">
          <div class="sl-avatar h-11 w-11 border border-white/25 text-sm">
            {{ avatarFallback }}
          </div>
          <div>
            <p class="text-sm font-bold">{{ user.nickname || '智学体验官' }}</p>
            <p class="text-[11px] text-white/75">{{ user.badge || '智学探索者' }}</p>
          </div>
        </div>
        <p class="mt-4 text-sm leading-6 text-white/82">
          {{ user.headline || '在学习、创作与协作之间形成自己的智能成长节奏。' }}
        </p>
      </div>
    </div>

    <nav class="flex-1 space-y-4 px-1 pb-2">
      <section
        v-for="section in navSections"
        :key="section.title"
        class="space-y-1.5"
      >
        <p class="px-3 text-[11px] font-black uppercase tracking-[0.22em] text-slate-400">
          {{ section.title }}
        </p>
        <RouterLink
          v-for="item in section.items"
          :key="item.label"
          :to="item.to"
          class="flex items-center gap-3 rounded-2xl px-3.5 py-2.5 text-[13px] font-semibold transition"
          :class="isRouteActive(route, item)
            ? 'bg-white text-blue-600 shadow-sm shadow-blue-500/10'
            : 'text-slate-500 hover:bg-white/80 hover:text-slate-900'"
        >
          <AppIcon :name="item.icon" class="text-[20px]" />
          <span>{{ item.label }}</span>
        </RouterLink>
      </section>
    </nav>
  </aside>
</template>
