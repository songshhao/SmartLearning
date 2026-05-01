<script setup>
import { KeepAlive, computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterView, useRoute } from 'vue-router'
import { getWhoAMI } from '../api/auth'
import UserBottomNav from '../views/user/shared/UserBottomNav.vue'
import UserSideNav from '../views/user/shared/UserSideNav.vue'
import UserTopNav from '../views/user/shared/UserTopNav.vue'
import { hasToken, readStoredUser, storeUserProfile } from '../views/user/shared/session'

const route = useRoute()
const authState = ref(hasToken())
const currentUser = ref(readStoredUser())

const hideChrome = computed(() => route.meta?.hideUserChrome === true)
const showSideNav = computed(() => !hideChrome.value && route.name !== 'UserShowcasePage')
const resolveRouteViewKey = (targetRoute) => targetRoute?.name || targetRoute?.path || targetRoute?.fullPath || 'user-route-view'

const syncSession = async () => {
  authState.value = hasToken()
  currentUser.value = readStoredUser()

  if (!authState.value) {
    return
  }

  try {
    const profile = await getWhoAMI()
    currentUser.value = storeUserProfile(profile || {})
  } catch {
    currentUser.value = readStoredUser()
  }
}

const handleStorage = () => {
  authState.value = hasToken()
  currentUser.value = readStoredUser()
}

watch(
  () => route.meta?.pageTitle,
  (title) => {
    document.title = title ? `智学AI社区 - ${title}` : '智学AI社区'
  },
  { immediate: true }
)

onMounted(() => {
  syncSession()
  window.addEventListener('storage', handleStorage)
  window.addEventListener('user-login', syncSession)
})

onBeforeUnmount(() => {
  window.removeEventListener('storage', handleStorage)
  window.removeEventListener('user-login', syncSession)
})
</script>

<template>
  <div class="sl-app-shell">
    <template v-if="hideChrome">
      <main class="sl-auth-shell">
        <RouterView v-slot="{ Component, route: currentRoute }">
          <KeepAlive>
            <component
              :is="Component"
              :key="resolveRouteViewKey(currentRoute)"
              v-if="currentRoute.meta?.keepAlive"
            />
          </KeepAlive>
          <component
            :is="Component"
            :key="resolveRouteViewKey(currentRoute)"
            v-if="!currentRoute.meta?.keepAlive"
          />
        </RouterView>
      </main>
    </template>

    <template v-else>
      <UserTopNav :user="currentUser" :is-authenticated="authState" />

      <div class="sl-app-body">
        <UserSideNav
          v-if="showSideNav"
          :user="currentUser"
          :is-authenticated="authState"
        />

        <main class="sl-app-main" :class="{ 'sl-app-main--with-side': showSideNav }">
          <RouterView v-slot="{ Component, route: currentRoute }">
            <KeepAlive>
              <component
                :is="Component"
                :key="resolveRouteViewKey(currentRoute)"
                v-if="currentRoute.meta?.keepAlive"
              />
            </KeepAlive>
            <component
              :is="Component"
              :key="resolveRouteViewKey(currentRoute)"
              v-if="!currentRoute.meta?.keepAlive"
            />
          </RouterView>
        </main>
      </div>

      <UserBottomNav :is-authenticated="authState" />
    </template>
  </div>
</template>
