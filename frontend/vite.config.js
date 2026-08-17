import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    // vue3-datepicker-next 的语言包仍引用升级前包名，统一别名到当前 Vue 3 包。
    alias: { 'vue-datepicker-next': 'vue3-datepicker-next' }
  },
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true
      }
    }
  }
})
