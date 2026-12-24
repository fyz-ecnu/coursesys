import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'Login',
      component: () => import('@/views/auth/LoginView.vue'),
    },
    {
      path: '/',
      redirect: '/login',
    },
    {
      path: '/student',
      component: () => import('@/layouts/StudentLayout.vue'),
      meta: { roles: ['STUDENT'] },
      children: [
        { path: '', redirect: '/student/selection' },
        { path: 'selection', component: () => import('@/views/student/SelectionView.vue') },
        { path: 'bids', component: () => import('@/views/student/MyBidsView.vue') },
        { path: 'results', redirect: '/student/bids' },
        { path: 'enrollments', component: () => import('@/views/student/EnrollmentsView.vue') },
        { path: 'timetable', component: () => import('@/views/student/TimetableView.vue') },
      ],
    },
    {
      path: '/admin',
      component: () => import('@/layouts/AdminLayout.vue'),
      meta: { roles: ['ADMIN'] },
      children: [
        { path: '', redirect: '/admin/dashboard' },
        { path: 'dashboard', component: () => import('@/views/admin/AdminDashboard.vue') },
        { path: 'rounds', component: () => import('@/views/admin/RoundTimelineView.vue') },
        { path: 'courses', component: () => import('@/views/admin/AdminCoursesView.vue') },
        { path: 'import', component: () => import('@/views/admin/CourseImportView.vue') },
        { path: 'stats', component: () => import('@/views/admin/AdminStatsView.vue') },
        { path: 'audit', component: () => import('@/views/admin/AdminAuditView.vue') },
      ],
    },
    {
      path: '/403',
      name: 'Forbidden',
      component: () => import('@/views/auth/LoginView.vue'),
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: '/login',
    },
  ],
})

router.beforeEach((to) => {
  const auth = useAuthStore()

  if (to.path === '/login') {
    if (auth.isLoggedIn && auth.role) {
      return auth.role === 'ADMIN' ? '/admin/dashboard' : '/student/selection'
    }
    return true
  }

  if (!auth.isLoggedIn) {
    return '/login'
  }

  const required = to.meta.roles as string[] | undefined
  if (required && auth.role && !required.includes(auth.role)) {
    return auth.role === 'ADMIN' ? '/admin/dashboard' : '/student/selection'
  }

  return true
})

export default router