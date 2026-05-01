import { createRouter, createWebHistory } from 'vue-router'
import UserLayout from '../layouts/UserLayout.vue'
import AuthPortalView from '../views/user/auth/AuthPortalView.vue'
import CommunityHomeView from '../views/user/community/CommunityHomeView.vue'
import DailyNewsDigestView from '../views/user/community/DailyNewsDigestView.vue'
import FollowingFeedView from '../views/user/community/FollowingFeedView.vue'
import ArticleDetailView from '../views/user/content/ArticleDetailView.vue'
import ArticleEditorWorkbenchView from '../views/user/creator/ArticleEditorWorkbenchView.vue'
import CreatorDraftBoxView from '../views/user/creator/CreatorDraftBoxView.vue'
import VideoPublishStudioView from '../views/user/creator/VideoPublishStudioView.vue'
import EmotionAnalysisView from '../views/user/emotion/EmotionAnalysisView.vue'
import EmotionJournalView from '../views/user/emotion/EmotionJournalView.vue'
import MessagesCenterView from '../views/user/messaging/MessagesCenterView.vue'
import MySpaceView from '../views/user/profile/MySpaceView.vue'
import ProfileBlocklistView from '../views/user/profile/ProfileBlocklistView.vue'
import UserShowcaseView from '../views/user/profile/UserShowcaseView.vue'
import ProfileSettingsView from '../views/user/profile/ProfileSettingsView.vue'
import StudyGroupDetailView from '../views/user/study-group/StudyGroupDetailView.vue'
import StudyGroupsView from '../views/user/study-group/StudyGroupsView.vue'
import AiToolkitWorkbenchView from '../views/user/tools/AiToolkitWorkbenchView.vue'

const routes = [
  {
    path: '/',
    component: UserLayout,
    children: [
      {
        path: '',
        name: 'CommunityHomePage',
        component: CommunityHomeView,
        meta: { pageTitle: '社区首页', keepAlive: true }
      },
      {
        path: 'login',
        name: 'AuthPortalPage',
        component: AuthPortalView,
        meta: { pageTitle: '登录与注册', hideUserChrome: true }
      },
      {
        path: 'creator/article',
        name: 'AiArticleStudioPage',
        component: ArticleEditorWorkbenchView,
        meta: { requiresAuth: true, pageTitle: 'AI写作' }
      },
      {
        path: 'creator/video',
        name: 'VideoPublishStudioPage',
        component: VideoPublishStudioView,
        meta: { requiresAuth: true, pageTitle: '发布视频' }
      },
      {
        path: 'creator/drafts',
        name: 'CreatorDraftBoxPage',
        component: CreatorDraftBoxView,
        meta: { requiresAuth: true, pageTitle: '草稿箱' }
      },
      {
        path: 'emotion/analyze',
        name: 'EmotionAnalysisPage',
        component: EmotionAnalysisView,
        meta: { requiresAuth: true, pageTitle: '情绪分析' }
      },
      {
        path: 'emotion/journal',
        name: 'EmotionJournalPage',
        component: EmotionJournalView,
        meta: { requiresAuth: true, pageTitle: '情绪记录' }
      },
      {
        path: 'messages',
        name: 'MessagesCenterPage',
        component: MessagesCenterView,
        meta: { requiresAuth: true, pageTitle: '消息中心' }
      },
      {
        path: 'groups',
        name: 'StudyGroupsPage',
        component: StudyGroupsView,
        meta: { requiresAuth: true, pageTitle: '学习小组' }
      },
      {
        path: 'groups/:groupId',
        name: 'StudyGroupDetailPage',
        component: StudyGroupDetailView,
        meta: { requiresAuth: true, pageTitle: '学习小组详情' }
      },
      {
        path: 'me',
        name: 'MySpacePage',
        component: MySpaceView,
        meta: { requiresAuth: true, pageTitle: '我的主页' }
      },
      {
        path: 'users/:userId',
        name: 'UserShowcasePage',
        component: UserShowcaseView,
        meta: { pageTitle: '用户主页' }
      },
      {
        path: 'user/:id',
        redirect: (to) => ({
          name: 'UserShowcasePage',
          params: { userId: to.params.id }
        })
      },
      {
        path: 'daily-news/:index?',
        name: 'DailyNewsDigestPage',
        component: DailyNewsDigestView,
        meta: { pageTitle: '今日热议' }
      },
      {
        path: 'learning-plan',
        redirect: () => ({
          path: '/ai-tools',
          query: {
            tool: 'learning-plan',
            open: '1'
          }
        })
      },
      {
        path: 'follow',
        name: 'FollowingFeedPage',
        component: FollowingFeedView,
        meta: { requiresAuth: true, pageTitle: '关注动态', keepAlive: true }
      },
      {
        path: 'profile',
        redirect: '/me'
      },
      {
        path: 'article/:id',
        name: 'ArticleDetailPage',
        component: ArticleDetailView,
        meta: { pageTitle: '文章详情' }
      },
      {
        path: 'editor',
        name: 'ArticleEditorWorkbenchPage',
        component: ArticleEditorWorkbenchView,
        meta: { requiresAuth: true, pageTitle: '高级编辑器' }
      },
      {
        path: 'ai-tools',
        name: 'AiToolkitWorkbenchPage',
        component: AiToolkitWorkbenchView,
        meta: { requiresAuth: true, pageTitle: 'AI工具箱' }
      },
      {
        path: 'settings/profile',
        name: 'ProfileSettingsPage',
        component: ProfileSettingsView,
        meta: { requiresAuth: true, pageTitle: '个人资料设置' }
      },
      {
        path: 'settings/blocks',
        name: 'ProfileBlocklistPage',
        component: ProfileBlocklistView,
        meta: { requiresAuth: true, pageTitle: '黑名单管理' }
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
  routes,
  scrollBehavior: (to, from, savedPosition) => {
    if (savedPosition) {
      return savedPosition
    }

    if (to.hash === '#comments') {
      return { left: 0, top: 0 }
    }

    return { left: 0, top: 0 }
  }
})

router.beforeEach((to) => {
  const token = localStorage.getItem('token')
  if (to.meta?.requiresAuth && !token) {
    return '/login'
  }
})

export default router
