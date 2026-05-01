<script setup>
// 文件说明：App 对应的源码或配置文件。
import { CheckCircle2, X, AlertTriangle, Info } from 'lucide-vue-next'
import { useToast } from './composables/useToast'

const { toasts, removeToast } = useToast()

const toastTypeClass = (type) => {
  const classes = {
    success: 'app-toast-success',
    error: 'app-toast-error',
    warning: 'app-toast-warning',
    info: 'app-toast-info'
  }
  return classes[type] || classes.info
}
</script>

<template>
  <router-view></router-view>

  <div v-if="toasts.length" class="app-toast-wrap">
    <transition-group name="list" tag="div" class="w-full flex flex-col items-center gap-3">
      <div
        v-for="toast in toasts"
        :key="toast.id"
        class="app-toast-item"
        :class="toastTypeClass(toast.type)"
      >
        <div class="shrink-0">
          <CheckCircle2 v-if="toast.type === 'success'" size="18" />
          <X v-else-if="toast.type === 'error'" size="18" />
          <AlertTriangle v-else-if="toast.type === 'warning'" size="18" />
          <Info v-else size="18" />
        </div>
        <p class="text-sm font-bold truncate flex-1">{{ toast.message }}</p>
        <button @click="removeToast(toast.id)" class="opacity-60 hover:opacity-100 transition-opacity">关闭</button>
      </div>
    </transition-group>
  </div>
</template>

<style>
.app-toast-wrap {
  position: fixed;
  top: 5rem;
  left: 50%;
  transform: translateX(-50%);
  z-index: 200;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.75rem;
  width: 100%;
  max-width: 24rem;
  pointer-events: none;
  padding: 0 1rem;
}

.app-toast-item {
  pointer-events: auto;
  display: flex;
  align-items: center;
  gap: 0.75rem;
  padding: 0.75rem 1rem;
  border-radius: 0.75rem;
  box-shadow: 0 10px 25px rgba(15, 23, 42, 0.25);
  border: 1px solid transparent;
  backdrop-filter: blur(8px);
  min-width: 280px;
  max-width: 100%;
  color: #fff;
}

.app-toast-success {
  background: rgba(16, 185, 129, 0.9);
  border-color: rgba(52, 211, 153, 0.3);
}

.app-toast-error {
  background: rgba(244, 63, 94, 0.9);
  border-color: rgba(251, 113, 133, 0.3);
}

.app-toast-warning {
  background: rgba(245, 158, 11, 0.9);
  border-color: rgba(252, 211, 77, 0.3);
}

.app-toast-info {
  background: rgba(30, 41, 59, 0.9);
  border-color: rgba(71, 85, 105, 0.3);
}
</style>
