import { createApp } from 'vue'
import { ElLoading } from 'element-plus'
// 模板组件的样式由 vite.config.ts 的 ElementPlusResolver(importStyle: 'css') 按需引入；
// 以下三项为程序化调用，不经模板解析，必须显式引入样式（各自已包含 base 与依赖组件样式）。
import 'element-plus/es/components/loading/style/css'
import 'element-plus/es/components/message/style/css'
import 'element-plus/es/components/message-box/style/css'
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
