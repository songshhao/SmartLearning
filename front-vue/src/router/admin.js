import { createRouter, createWebHistory } from 'vue-router'
import AdminLayout from '../layouts/AdminLayout.vue'
import AdminLoginView from '../views/admin/auth/AdminLoginView.vue'
import AdminAnalyticsView from '../views/admin/analytics/AdminAnalyticsView.vue'
import AdminContentReviewView from '../views/admin/content/AdminContentReviewView.vue'
import AdminDashboardView from '../views/admin/dashboard/AdminDashboardView.vue'
import AdminModelSettingsView from '../views/admin/model/AdminModelSettingsView.vue'
import AdminSystemSettingsView from '../views/admin/settings/AdminSystemSettingsView.vue'
import AdminSystemLogsView from '../views/admin/system/AdminSystemLogsView.vue'
import AdminTagManagementView from '../views/admin/tags/AdminTagManagementView.vue'
import AdminUserManagementView from '../views/admin/users/AdminUserManagementView.vue'

const routes = [
  {
    path: '/login',
    name: 'AdminLogin',
    component: AdminLoginView,
    meta: { pageTitle: '管理员登录' }
  },
  {
    path: '/',
    component: AdminLayout,
    meta: { requiresAuth: true, requiresAdmin: true },
    children: [
      {
        path: '',
        name: 'AdminHome',
        component: AdminDashboardView,
        meta: { pageTitle: '仪表盘', pageSubtitle: '实时监控社区运行状态与核心运营指标。' }
      },
      {
        path: 'analytics',
        name: 'AdminAnalytics',
        component: AdminAnalyticsView,
        meta: { pageTitle: '数据大屏', pageSubtitle: '观察新增用户、内容与评论趋势。' }
      },
      {
        path: 'content/review',
        name: 'AdminContentReview',
        component: AdminContentReviewView,
        meta: { pageTitle: '内容审核', pageSubtitle: '处理待审内容并查看审核详情。' }
      },
      {
        path: 'users',
        name: 'AdminUsers',
        component: AdminUserManagementView,
        meta: { pageTitle: '用户管理', pageSubtitle: '搜索、治理并编辑社区用户资料。' }
      },
      {
        path: 'ai/models',
        name: 'AdminAiModels',
        component: AdminModelSettingsView,
        meta: { pageTitle: 'AI 模型配置', pageSubtitle: '统一维护各业务场景使用的模型、参数和状态。' }
      },
      {
        path: 'system/settings',
        name: 'AdminSystemSettings',
        component: AdminSystemSettingsView,
        meta: { pageTitle: '系统设置', pageSubtitle: '管理站点信息、审核阈值、通知策略与维护状态。' }
      },
      {
        path: 'system/logs',
        name: 'AdminSystemLogs',
        component: AdminSystemLogsView,
        meta: { pageTitle: '系统日志', pageSubtitle: '统一查看系统事件、运行告警与最近管理动作。' }
      },
      {
        path: 'audit',
        name: 'AdminAuditLegacy',
        redirect: '/content/review'
      },
      {
        path: 'tags',
        name: 'AdminTags',
        component: AdminTagManagementView,
        meta: { pageTitle: '标签维护', pageSubtitle: '统一管理社区内容标签、使用频次与新增节奏。' }
      }
    ]
  },
  {
    path: '/home',
    redirect: '/'
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/'
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach((to, from, next) => {
  const token = localStorage.getItem('token')
  const rawUser = localStorage.getItem('user')
  const role = (() => {
    try {
      return String(JSON.parse(rawUser || '{}')?.role || '').toUpperCase()
    } catch {
      return ''
    }
  })()

  if (to.meta?.requiresAuth && !token) {
    next('/login')
    return
  }

  if (to.meta?.requiresAdmin && role && role !== 'ADMIN') {
    next('/login')
    return
  }

  next()
})

export default router
