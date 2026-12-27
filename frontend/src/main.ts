import { createApp } from 'vue'
import ElementPlus, { ElMessage } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/dist/index.css'
import './styles.css'
import App from './App.vue'
import router from './router'
import { clearSession } from './auth'

const app = createApp(App)
app.use(ElementPlus, { locale: zhCn })
app.use(router)
app.mount('#app')

window.addEventListener('auth-expired', () => {
  clearSession()
  if (router.currentRoute.value.name !== 'login') {
    ElMessage.warning('登录状态已失效，请重新登录')
    router.replace({ name: 'login' })
  }
})
