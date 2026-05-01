export const adminNavItems = [
  {
    label: '仪表盘',
    to: '/',
    icon: 'dashboard',
    names: ['AdminHome']
  },
  {
    label: '数据大屏',
    to: '/analytics',
    icon: 'analytics',
    names: ['AdminAnalytics']
  },
  {
    label: '内容审核',
    to: '/content/review',
    icon: 'fact_check',
    names: ['AdminContentReview']
  },
  {
    label: '用户管理',
    to: '/users',
    icon: 'group',
    names: ['AdminUsers']
  },
  {
    label: 'AI 模型配置',
    to: '/ai/models',
    icon: 'smart_toy',
    names: ['AdminAiModels']
  },
  {
    label: '系统设置',
    to: '/system/settings',
    icon: 'settings',
    names: ['AdminSystemSettings']
  },
  {
    label: '标签维护',
    to: '/tags',
    icon: 'label',
    names: ['AdminTags']
  }
]

export const isAdminRouteActive = (route, item) => {
  if (item.names?.includes(route.name)) {
    return true
  }

  if (item.to === '/') {
    return route.path === '/'
  }

  return route.path.startsWith(item.to)
}
