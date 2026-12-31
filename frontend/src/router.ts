import { createRouter, createWebHashHistory } from 'vue-router'
import { authState, bootstrap, homeFor } from './auth'
import type { Role } from './types'

const router = createRouter({
  history: createWebHashHistory(),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    { path: '/login', name: 'login', component: () => import('./views/LoginView.vue'), meta: { public: true, title: '登录' } },
    {
      path: '/student',
      component: () => import('./components/AppShell.vue'),
      meta: { roles: ['STUDENT'] },
      children: [
        { path: '', redirect: '/student/recommend' },
        { path: 'recommend', name: 'student-recommend', component: () => import('./views/StudentRecommendView.vue'), meta: { roles: ['STUDENT'], title: '为你推荐' } },
        { path: 'participations', name: 'student-participations', component: () => import('./views/StudentParticipationsView.vue'), meta: { roles: ['STUDENT'], title: '我的参与' } },
        { path: 'preferences', name: 'student-preferences', component: () => import('./views/StudentPreferencesView.vue'), meta: { roles: ['STUDENT'], title: '兴趣与空闲时间' } },
      ],
    },
    {
      path: '/organizer',
      component: () => import('./components/AppShell.vue'),
      meta: { roles: ['ORGANIZER'] },
      children: [
        { path: '', redirect: '/organizer/activities' },
        { path: 'activities', name: 'organizer-activities', component: () => import('./views/OrganizerActivitiesView.vue'), meta: { roles: ['ORGANIZER'], title: '我的活动' } },
        { path: 'activities/new', name: 'organizer-activity-new', component: () => import('./views/OrganizerActivityEditView.vue'), meta: { roles: ['ORGANIZER'], title: '发布新活动' } },
        { path: 'activities/:id/edit', name: 'organizer-activity-edit', component: () => import('./views/OrganizerActivityEditView.vue'), meta: { roles: ['ORGANIZER'], title: '修改活动' } },
      ],
    },
    {
      path: '/admin',
      component: () => import('./components/AppShell.vue'),
      meta: { roles: ['CAMPUS_ADMIN'] },
      children: [
        { path: '', redirect: '/admin/review' },
        { path: 'review', name: 'admin-review', component: () => import('./views/AdminReviewView.vue'), meta: { roles: ['CAMPUS_ADMIN'], title: '活动审核' } },
        { path: 'users', name: 'admin-users', component: () => import('./views/AdminUsersView.vue'), meta: { roles: ['CAMPUS_ADMIN'], title: '用户管理' } },
        { path: 'stats', name: 'admin-stats', component: () => import('./views/AdminStatsView.vue'), meta: { roles: ['CAMPUS_ADMIN'], title: '数据统计' } },
      ],
    },
    {
      path: '/notifications',
      component: () => import('./components/AppShell.vue'),
      meta: { roles: ['STUDENT', 'ORGANIZER', 'CAMPUS_ADMIN'] },
      children: [
        {
          path: '',
          name: 'notifications',
          component: () => import('./views/NotificationsView.vue'),
          meta: { roles: ['STUDENT', 'ORGANIZER', 'CAMPUS_ADMIN'], title: '消息中心' },
        },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/' },
    {
      path: '/',
      name: 'home',
      beforeEnter: () => {
        const u = authState.user
        return u ? homeFor(u.role) : { name: 'login' }
      },
      component: { template: '<div></div>' },
    },
  ],
})

router.beforeEach(async (to) => {
  if (!authState.ready) await bootstrap()
  if (to.meta.public) {
    if (to.name === 'login' && authState.user) return homeFor(authState.user.role)
    return true
  }
  if (!authState.user) return { name: 'login', query: { redirect: to.fullPath } }
  const allowed = to.matched.flatMap((record) => (record.meta.roles || []) as Role[])
  if (allowed.length && !allowed.includes(authState.user.role)) return homeFor(authState.user.role)
  return true
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · CampusFlow` : 'CampusFlow · 校园活动平台'
})

export default router
