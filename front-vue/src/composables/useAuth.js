/**
 * 文件说明：认证组合式函数，封装登录态读取、用户信息缓存与权限辅助逻辑。
 */

import { useRouter } from 'vue-router'
import { addToast } from './useToast'

// 聚合登录态判定、提示和登出跳转逻辑，供页面快速复用。
export function useAuth() {
    const router = useRouter()

    // 通过本地 token 是否存在来判断当前浏览器会话是否已登录。
    const isAuthenticated = () => {
        return !!localStorage.getItem('token')
    }

    // 在执行需要登录的交互前做前置拦截，并给出统一提示。
    const checkAuth = (message = '请先登录') => {
        if (!isAuthenticated()) {
            addToast(message, 'warning')
            return false
        }
        return true
    }

    // 统一需要登录的交互提示文案和样式，避免不同页面各自维护导致提示不一致。
    const requireAuthForAction = (actionLabel = '继续操作') => {
        return checkAuth(`请先登录后再${actionLabel}。`)
    }

    // 某些页面本地还残留 token，但服务端已判定 401 时，统一回落为未登录提示。
    const handleAuthError = (error, actionLabel = '继续操作') => {
        const message = String(error?.message || '').trim()
        if (message && (message.includes('登录状态已过期') || message.includes('请先登录') || message.includes('401'))) {
            addToast(`请先登录后再${actionLabel}。`, 'warning')
            return true
        }
        return false
    }

    // 清理本地登录态并跳回登录页。
    const logout = () => {
        localStorage.removeItem('token')
        localStorage.removeItem('user')
        router.push('/login')
    }

    return {
        isAuthenticated,
        checkAuth,
        requireAuthForAction,
        handleAuthError,
        logout
    }
}
