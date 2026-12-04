<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { errorMessage } from '../api/http'
import { useAuth } from '../stores/auth'
import StudyDoodle from '../components/StudyDoodle.vue'
import type { Role } from '../api/types'

const username = ref('')
const displayName = ref('')
const role = ref<Role | ''>('')
const password = ref('')
const confirmPassword = ref('')
const pending = ref(false)
const registerError = ref('')
const auth = useAuth()
const route = useRoute()
const router = useRouter()

async function submit() {
  if (pending.value) return
  registerError.value = ''
  if (!username.value.trim() || !displayName.value.trim()) { registerError.value = '请填写账号和显示名'; return }
  if (!role.value) { registerError.value = '请选择角色'; return }
  if (password.value.length < 6) { registerError.value = '密码至少需要 6 位'; return }
  if (password.value !== confirmPassword.value) { registerError.value = '两次输入的密码不一致'; return }
  pending.value = true
  try {
    const user = await auth.register({
      username: username.value.trim(),
      displayName: displayName.value.trim(),
      password: password.value,
      role: role.value,
    })
    const home = user.role === 'TEACHER' ? '/teacher/courses' : '/student/courses'
    const redirect = typeof route.query.redirect === 'string' && route.query.redirect.startsWith(user.role === 'TEACHER' ? '/teacher/' : '/student/') ? route.query.redirect : home
    await router.replace(redirect)
  } catch (error) { registerError.value = errorMessage(error); ElMessage.error(registerError.value) }
  finally { pending.value = false }
}
</script>

<template>
  <div class="login-page"><div class="login-layout">
    <aside class="login-aside">
      <StudyDoodle name="pencil" class="login-doodle d1" />
      <StudyDoodle name="star" class="login-doodle d2" />
      <StudyDoodle name="sun" class="login-doodle d3" />
      <div class="login-brand"><span class="logo">融</span><span>融网学习平台<small>RONGWANG LEARNING</small></span></div>
      <h2>创建账号，立即开始<br />教学与练习</h2>
      <p>注册后自动登录并进入对应工作台：教师管理课程与任务，学生加入课程在线作答。</p>
      <ul class="login-points">
        <li><StudyDoodle name="pencil" :size="18" />注册时选择身份：教师或学生，注册后不可更改</li>
        <li><StudyDoodle name="sprout" :size="18" />邀请码直接入课，无需教师审批</li>
        <li><StudyDoodle name="star" :size="18" />错题自动归档，支持反复练习巩固</li>
      </ul>
    </aside>
    <div class="login-card">
      <p class="eyebrow">自助注册</p>
      <h1>创建账号</h1><p class="muted">填写以下信息完成注册，成功后自动登录</p>
      <el-alert v-if="registerError" :title="registerError" type="error" show-icon :closable="false" />
      <el-form class="login-form" @submit.prevent="submit">
        <el-form-item label="账号"><el-input v-model="username" autocomplete="username" placeholder="请输入账号" /></el-form-item>
        <el-form-item label="显示名"><el-input v-model="displayName" placeholder="请输入显示名" /></el-form-item>
        <el-form-item label="角色">
          <el-select v-model="role" placeholder="请选择角色" class="full">
            <el-option label="教师" value="TEACHER" />
            <el-option label="学生" value="STUDENT" />
          </el-select>
        </el-form-item>
        <el-form-item label="密码"><el-input v-model="password" type="password" autocomplete="new-password" show-password placeholder="至少 6 位" /></el-form-item>
        <el-form-item label="确认密码"><el-input v-model="confirmPassword" type="password" autocomplete="new-password" show-password placeholder="请再次输入密码" /></el-form-item>
        <el-button type="primary" size="large" native-type="submit" :loading="pending" class="full">注册并登录</el-button>
      </el-form><p class="muted footnote">已有账号？<RouterLink :to="{ path: '/login', query: route.query }">返回登录</RouterLink></p>
    </div>
  </div></div>
</template>
