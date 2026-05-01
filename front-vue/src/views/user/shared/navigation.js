export const topNavItems = [
  {
    label: '社区首页',
    to: '/',
    names: ['CommunityHomePage', 'DailyNewsDigestPage']
  },
  {
    label: '文章创作',
    to: '/creator/article',
    requiresAuth: true,
    names: ['AiArticleStudioPage', 'CreatorDraftBoxPage']
  },
  {
    label: 'AI工具箱',
    to: '/ai-tools',
    requiresAuth: true,
    names: ['AiToolkitWorkbenchPage', 'ArticleEditorWorkbenchPage']
  },
  {
    label: '情绪档案',
    to: '/emotion/journal',
    requiresAuth: true,
    names: ['EmotionAnalysisPage', 'EmotionJournalPage']
  },
  {
    label: '学习小组',
    to: '/groups',
    requiresAuth: true,
    names: ['StudyGroupsPage', 'StudyGroupDetailPage']
  }
]

export const sideNavItems = [
  {
    label: '文章创作',
    to: '/creator/article',
    icon: 'edit_note',
    requiresAuth: true,
    names: ['AiArticleStudioPage', 'ArticleEditorWorkbenchPage', 'CreatorDraftBoxPage']
  },
  {
    label: 'AI工具箱',
    to: '/ai-tools',
    icon: 'dashboard_customize',
    requiresAuth: true,
    names: ['AiToolkitWorkbenchPage']
  },
  {
    label: '情绪档案',
    to: '/emotion/journal',
    icon: 'psychology',
    requiresAuth: true,
    names: ['EmotionAnalysisPage', 'EmotionJournalPage']
  },
  {
    label: '学习小组',
    to: '/groups',
    icon: 'groups',
    requiresAuth: true,
    names: ['StudyGroupsPage', 'StudyGroupDetailPage']
  },
  {
    label: '关注动态',
    to: '/follow',
    icon: 'rss_feed',
    requiresAuth: true,
    names: ['FollowingFeedPage']
  }
]

export const sideNavSections = [
  {
    title: '浏览社区',
    items: [
      {
        label: '社区首页',
        to: '/',
        icon: 'home',
        names: ['CommunityHomePage', 'DailyNewsDigestPage']
      },
      {
        label: '关注动态',
        to: '/follow',
        icon: 'trending_up',
        requiresAuth: true,
        names: ['FollowingFeedPage']
      }
    ]
  },
  {
    title: '创作与工具',
    items: [
      {
        label: '文章创作',
        to: '/creator/article',
        icon: 'edit_note',
        requiresAuth: true,
        names: ['AiArticleStudioPage', 'ArticleEditorWorkbenchPage', 'CreatorDraftBoxPage']
      },
      {
        label: 'AI工具箱',
        to: '/ai-tools',
        icon: 'dashboard_customize',
        requiresAuth: true,
        names: ['AiToolkitWorkbenchPage']
      },
      {
        label: '情绪档案',
        to: '/emotion/journal',
        icon: 'psychology',
        requiresAuth: true,
        names: ['EmotionAnalysisPage', 'EmotionJournalPage']
      }
    ]
  },
  {
    title: '协作与消息',
    items: [
      {
        label: '学习小组',
        to: '/groups',
        icon: 'groups',
        requiresAuth: true,
        names: ['StudyGroupsPage', 'StudyGroupDetailPage']
      },
      {
        label: '消息中心',
        to: '/messages',
        icon: 'chat_bubble',
        requiresAuth: true,
        names: ['MessagesCenterPage']
      }
    ]
  }
]

export const mobileNavItems = [
  {
    label: '发现',
    to: '/',
    icon: 'explore',
    names: ['CommunityHomePage', 'DailyNewsDigestPage', 'FollowingFeedPage', 'ArticleDetailPage']
  },
  {
    label: '创作',
    to: '/creator/video',
    icon: 'auto_awesome',
    requiresAuth: true,
    names: [
      'AiArticleStudioPage',
      'ArticleEditorWorkbenchPage',
      'CreatorDraftBoxPage',
      'AiToolkitWorkbenchPage',
      'VideoPublishStudioPage',
      'EmotionAnalysisPage'
    ]
  },
  {
    label: '消息',
    to: '/messages',
    icon: 'chat_bubble',
    requiresAuth: true,
    names: ['MessagesCenterPage']
  },
  {
    label: '我的',
    to: '/me',
    icon: 'person',
    requiresAuth: true,
    names: ['MySpacePage', 'ProfileSettingsPage', 'ProfileBlocklistPage', 'EmotionJournalPage']
  }
]

export const resolveNavigationItems = (items = [], isAuthenticated = false) => items.map((item) => ({
  ...item,
  to: !isAuthenticated && item.requiresAuth ? '/login' : item.to
}))

export const isRouteActive = (route, item) => {
  if (item.names?.includes(route.name)) {
    return true
  }

  if (item.to === '/') {
    return route.path === '/'
  }

  return route.path.startsWith(item.to)
}
