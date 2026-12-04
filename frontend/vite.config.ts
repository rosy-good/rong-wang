import vue from '@vitejs/plugin-vue'
import Components from 'unplugin-vue-components/vite'
import { ElementPlusResolver } from 'unplugin-vue-components/resolvers'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [
    vue(),
    // 按需注册模板中使用的 Element Plus 组件与指令，避免把整库打进首屏包。
    // importStyle: 'css' 让每个被解析到的组件同时引入自身样式（含 base 与依赖组件样式），
    // 因此 main.ts 不再引入全量 element-plus/dist/index.css；
    // 程序化调用（ElMessage/ElMessageBox/v-loading）不经模板解析，样式在 main.ts 显式引入。
    Components({ resolvers: [ElementPlusResolver({ importStyle: 'css' })], dts: false }),
  ],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
})
