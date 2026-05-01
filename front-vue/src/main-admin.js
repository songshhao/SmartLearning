/**
 * 文件说明：main-admin 对应的源码或配置文件。
 */

document.title = '管理员'
import { createApp } from 'vue'
import { createPinia } from 'pinia'
import './styles/index.css'
import App from './App.vue'
import AppIcon from './shared/components/AppIcon.vue'
import router from './router/admin'

const pinia = createPinia()
const app = createApp(App)

app.component('AppIcon', AppIcon)
app.use(pinia)
app.use(router)
app.mount('#app')
