/**
 * 文件说明：Toast 组合式函数，统一管理全局消息提示的新增与移除。
 */

import { ref } from 'vue'

const toasts = ref([])

export const addToast = (message, type = 'info', duration = 2000) => {
    const id = Date.now()
    toasts.value.push({ id, message, type })

    setTimeout(() => {
        removeToast(id)
    }, duration)
}

export const removeToast = (id) => {
    toasts.value = toasts.value.filter(t => t.id !== id)
}

export function useToast() {
    return {
        toasts,
        addToast,
        removeToast,
        success: (msg) => addToast(msg, 'success'),
        error: (msg) => addToast(msg, 'error'),
        info: (msg) => addToast(msg, 'info'),
        warning: (msg) => addToast(msg, 'warning')
    }
}
