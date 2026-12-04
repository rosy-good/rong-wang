import { createApp } from 'vue'
import { ElLoading } from 'element-plus'
import 'element-plus/dist/index.css'
import './style.css'
import App from './App.vue'
import router from './router'
import { pinia } from './stores'

const app = createApp(App)
// 组件按需注册见 vite.config.ts；v-loading 指令为显式使用，单独注册。
app.directive('loading', ElLoading.directive)
app.use(pinia)
app.use(router)
app.mount('#app')
