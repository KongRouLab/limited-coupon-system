import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { createRouter, createWebHistory, RouterView } from 'vue-router'
import 'element-plus/dist/index.css'
import Home from './Home.vue'
import Dashboard from './Dashboard.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', component: Dashboard },
    { path: '/health', component: Home },
  ]
})
createApp(RouterView).use(createPinia()).use(router).mount('#app')
