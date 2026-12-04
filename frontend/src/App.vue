<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuth } from './stores/auth'
import StudyDoodle from './components/StudyDoodle.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuth()
const isAuthPage = computed(() => route.name === 'login' || route.name === 'register')
async function signOut() { await auth.logout(); await router.replace('/login') }
</script>

<template>
  <RouterView v-if="isAuthPage" />
  <div v-else class="shell">
    <aside class="sidebar">
      <RouterLink class="brand" :to="auth.user?.role === 'TEACHER' ? '/teacher/courses' : '/student/courses'"><span class="logo">融</span><span>融网学习平台<small>RONGWANG LEARNING</small></span></RouterLink>
      <div class="nav-caption">{{ auth.user?.role === 'TEACHER' ? '教师工作区' : '学生学习区' }}</div>
      <nav v-if="auth.user?.role === 'TEACHER'">
        <RouterLink to="/teacher/courses"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 5.5A1.5 1.5 0 0 1 5.5 4H19v15.5H5.5A1.5 1.5 0 0 1 4 18z" /><path d="M8 4v15.5" /></svg>课程管理</RouterLink>
        <RouterLink to="/teacher/statistics"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 20V10" /><path d="M10 20V4" /><path d="M16 20v-7" /><path d="M22 20H2" /></svg>成绩统计</RouterLink>
      </nav>
      <nav v-else>
        <RouterLink to="/student/courses"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 5.5A1.5 1.5 0 0 1 5.5 4H19v15.5H5.5A1.5 1.5 0 0 1 4 18z" /><path d="M8 4v15.5" /></svg>我的课程</RouterLink>
        <RouterLink to="/student/submissions"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="8" /><path d="M12 8v4l3 2" /></svg>历史成绩</RouterLink>
        <RouterLink to="/student/mistakes"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M6 4h9l3 3v13H6z" /><path d="M9 9h6" /><path d="M9 13h6" /><path d="M9 17h3" /></svg>个人错题本</RouterLink>
      </nav>
      <div class="sidebar-bottom"><div class="sidebar-doodle"><StudyDoodle name="plane" :size="32" /><span>课程 · 练习 · 复习<small>教学版 v1.0</small></span></div></div>
    </aside>
    <div class="workarea">
      <header class="topbar"><span class="topbar-note">在线教学与练习管理</span><div class="row"><span class="user-chip"><span class="avatar">{{ auth.user?.displayName?.slice(0, 1) }}</span><span>{{ auth.user?.displayName }}</span></span><el-button text @click="signOut">退出登录</el-button></div></header>
      <main class="main"><RouterView v-slot="{ Component }"><Transition name="page" mode="out-in"><component :is="Component" /></Transition></RouterView></main>
    </div>
  </div>
</template>
