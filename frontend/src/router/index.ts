import { createRouter, createWebHistory } from 'vue-router'
import { useAuth } from '../stores/auth'
import LoginView from '../views/LoginView.vue'
import RegisterView from '../views/RegisterView.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/teacher/statistics', name: 'teacher-statistics', component: () => import('../views/TeacherGradesView.vue') },
    { path: '/teacher/courses/:id/results', name: 'teacher-course-results', component: () => import('../views/TeacherGradesView.vue') },
    { path: '/', redirect: '/login' },
    { path: '/login', name: 'login', component: LoginView },
    { path: '/register', name: 'register', component: RegisterView },
    { path: '/teacher/courses', name: 'teacher-courses', component: () => import('../views/TeacherView.vue'), props: { mode: 'courses' } },
    { path: '/teacher/courses/:id', name: 'teacher-course', component: () => import('../views/TeacherView.vue'), props: { mode: 'course' } },
    { path: '/teacher/courses/:id/questions', name: 'teacher-questions', component: () => import('../views/TeacherView.vue'), props: { mode: 'questions' } },
    { path: '/teacher/courses/:id/questions/new', name: 'teacher-question-new', component: () => import('../views/TeacherView.vue'), props: { mode: 'question-edit' } },
    { path: '/teacher/courses/:id/questions/import', name: 'teacher-question-import', component: () => import('../views/TeacherView.vue'), props: { mode: 'question-import' } },
    { path: '/teacher/questions/:questionId/edit', name: 'teacher-question-edit', component: () => import('../views/TeacherView.vue'), props: { mode: 'question-edit' } },
    { path: '/teacher/courses/:id/tasks', name: 'teacher-tasks', component: () => import('../views/TeacherView.vue'), props: { mode: 'tasks' } },
    { path: '/teacher/courses/:id/tasks/new', name: 'teacher-task-new', component: () => import('../views/TeacherView.vue'), props: { mode: 'task-edit' } },
    { path: '/teacher/tasks/:taskId/edit', name: 'teacher-task-edit', component: () => import('../views/TeacherView.vue'), props: { mode: 'task-edit' } },
    { path: '/teacher/tasks/:taskId', name: 'teacher-task', component: () => import('../views/TeacherView.vue'), props: { mode: 'task' } },
    { path: '/teacher/tasks/:taskId/results', name: 'teacher-results', component: () => import('../views/TeacherView.vue'), props: { mode: 'results' } },
    { path: '/teacher/submissions/:submissionId', name: 'teacher-submission', component: () => import('../views/TeacherView.vue'), props: { mode: 'submission' } },
    { path: '/student/courses', name: 'student-courses', component: () => import('../views/StudentView.vue'), props: { mode: 'courses' } },
    { path: '/student/courses/:id', name: 'student-course', component: () => import('../views/StudentView.vue'), props: { mode: 'course' } },
    { path: '/student/tasks/:taskId', name: 'student-task', component: () => import('../views/StudentView.vue'), props: { mode: 'task' } },
    { path: '/student/tasks/:taskId/answer', name: 'student-answer', component: () => import('../views/StudentView.vue'), props: { mode: 'answer' } },
    { path: '/student/submissions', name: 'student-history', component: () => import('../views/StudentView.vue'), props: { mode: 'history' } },
    { path: '/student/submissions/:submissionId', name: 'student-submission', component: () => import('../views/StudentView.vue'), props: { mode: 'submission' } },
    { path: '/student/mistakes', name: 'student-mistakes', component: () => import('../views/StudentView.vue'), props: { mode: 'mistakes' } },
    { path: '/student/mistakes/:mistakeId', name: 'student-mistake', component: () => import('../views/StudentView.vue'), props: { mode: 'mistake' } },
    { path: '/student/mistakes/:mistakeId/practice', name: 'student-practice', component: () => import('../views/StudentView.vue'), props: { mode: 'practice' } },
    { path: '/:pathMatch(.*)*', name: 'not-found', component: () => import('../views/NotFoundView.vue') },
  ],
})

router.beforeEach(async (to) => {
  const auth = useAuth()
  if (!auth.user) await auth.restore()
  if (to.name === 'login' || to.name === 'register') return auth.user ? (auth.user.role === 'TEACHER' ? '/teacher/courses' : '/student/courses') : true
  if (!auth.user) return { path: '/login', query: { redirect: to.fullPath } }
  if (to.path.startsWith('/teacher/') && auth.user.role !== 'TEACHER') return '/student/courses'
  if (to.path.startsWith('/student/') && auth.user.role !== 'STUDENT') return '/teacher/courses'
  return true
})

export default router
