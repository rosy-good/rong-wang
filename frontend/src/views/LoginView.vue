<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { errorMessage } from '../api/http'
import { useAuth } from '../stores/auth'
import StudyDoodle from '../components/StudyDoodle.vue'

const username = ref('')
const password = ref('')
const pending = ref(false)
const loginError = ref('')
const auth = useAuth()
const route = useRoute()
const router = useRouter()
async function submit() {
  if (pending.value) return
  loginError.value = ''
  if (!username.value.trim() || !password.value) { loginError.value = '请输入账号和密码'; return }
  pending.value = true
  try {
    const user = await auth.login(username.value.trim(), password.value)
    const home = user.role === 'TEACHER' ? '/teacher/courses' : '/student/courses'
    const redirect = typeof route.query.redirect === 'string' && route.query.redirect.startsWith(user.role === 'TEACHER' ? '/teacher/' : '/student/') ? route.query.redirect : home
    await router.replace(redirect)
  } catch (error) { loginError.value = errorMessage(error); ElMessage.error(loginError.value) }
  finally { pending.value = false }
}
</script>

<template>
  <div class="login-page"><div class="login-layout">
    <aside class="login-aside">
      <StudyDoodle name="star" class="login-doodle d1" />
      <StudyDoodle name="plane" class="login-doodle d2" />
      <StudyDoodle name="star" class="login-doodle d3" />
      <div class="login-brand"><span class="logo">融</span><span>融网学习平台<small>RONGWANG LEARNING</small></span></div>
      <h2>课程教学与客观题练习<br />一站式学习平台</h2>
      <p>教师创建课程、发布练习任务；学生在线作答，系统自动判分并沉淀错题，成绩按最高分统计。</p>
      <ul class="login-points">
        <li><StudyDoodle name="sprout" :size="18" />邀请码直接入课，无需教师审批</li>
        <li><StudyDoodle name="sun" :size="18" />截止前不限次提交，取最高分计入成绩</li>
        <li><StudyDoodle name="star" :size="18" />错题自动归档，支持反复练习巩固</li>
      </ul>
    </aside>
    <div class="login-card">
      <p class="eyebrow">账号登录</p>
      <h1>欢迎回来</h1><p class="muted">登录您的教师或学生账号</p>
      <el-alert v-if="loginError" :title="loginError" type="error" show-icon :closable="false" />
      <el-form class="login-form" @submit.prevent="submit">
        <el-form-item label="账号"><el-input v-model="username" autocomplete="username" placeholder="请输入账号" /></el-form-item>
        <el-form-item label="密码"><el-input v-model="password" type="password" autocomplete="current-password" show-password placeholder="请输入密码" /></el-form-item>
        <el-button type="primary" size="large" native-type="submit" :loading="pending" class="full">登录</el-button>
      </el-form><p class="muted footnote">还没有账号？<RouterLink :to="{ path: '/register', query: route.query }">立即注册</RouterLink></p>
    </div>
  </div></div>
</template>
