// src/main.js
import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import router from './router'
// 组件按需引入（unplugin-vue-components）；这里只保留 API/指令类样式
import 'element-plus/es/components/message/style/css'
import 'element-plus/es/components/message-box/style/css'
import 'element-plus/es/components/notification/style/css'
import 'element-plus/es/components/loading/style/css'

const pinia = createPinia()
const app = createApp(App)

app.config.errorHandler = (err) => {
  console.error('Global error:', err)
  return false // 阻止错误传播
}

// ✅ 关键：Pinia 必须在 app.use(router) 之前安装
app.use(pinia)
app.use(router)
app.mount('#app')

// Element Plus 分页器的每页条数/跳转输入框不暴露 aria-label 透传，统一补齐无障碍标签
const markPaginationLabels = () => {
  document
    .querySelectorAll<HTMLInputElement>('.el-pagination__sizes input:not([aria-label])')
    .forEach((input) => input.setAttribute('aria-label', '每页条数'))
  document
    .querySelectorAll<HTMLInputElement>('.el-pagination__jump input:not([aria-label])')
    .forEach((input) => input.setAttribute('aria-label', '跳转页码'))
}
new MutationObserver(markPaginationLabels).observe(document.body, { childList: true, subtree: true })
markPaginationLabels()