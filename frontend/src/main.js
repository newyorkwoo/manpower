import { createApp } from 'vue'
import { createPinia } from 'pinia'
import './style.css'
import App from './App.vue'
import router from './router'
import { reportFatalError } from './shared/errorBoundary'

const app = createApp(App)
app.config.errorHandler = (err) => reportFatalError(err)
app.use(createPinia()).use(router).mount('#app')
