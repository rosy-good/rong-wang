import { createApp } from 'vue'
import { ElLoading, provideGlobalConfig } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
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
// 程序化调用的 ElMessageBox/ElMessage 脱离组件树，取不到模板里的 ConfigProvider，
// 只有写入全局配置才会用中文语言包，否则确认框按钮仍是英文 Cancel/OK。
// 第三个参数 true 同时把配置挂到 app 上，模板组件（分页、日期选择等）一并生效。
provideGlobalConfig({ locale: zhCn }, app, true)
// 组件按需注册见 vite.config.ts；v-loading 指令为显式使用，单独注册。
app.directive('loading', ElLoading.directive)
app.use(pinia)
app.use(router)
app.mount('#app')
