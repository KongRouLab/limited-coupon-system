import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { createRouter, createWebHistory, RouterView } from 'vue-router'
import 'element-plus/dist/index.css'
import { authenticated } from './session'
import Home from './Home.vue'
import Dashboard from './Dashboard.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', component: Dashboard },
    {
      path: '/admin',
      component: () => import('./Admin.vue'),
      children: [
        { path: '', redirect: '/admin/activities' },
        { path: 'activities', component: () => import('./AdminActivities.vue') },
        { path: 'products', component: () => import('./AdminProducts.vue') },
        { path: 'reset', component: () => import('./AdminReset.vue') },
        { path: 'demo', component: () => import('./Demo.vue') },
        { path: 'actions', component: () => import('./AdminActions.vue') },
      ],
    },
    { path: '/health', component: Home },
  ],
})
router.beforeEach(async to => {
  if (to.path.startsWith('/admin')) {
    try {
      if ((await authenticated<{ role: string }>({ url: '/me' })).role === 'ADMIN') return true
    } catch {
      return '/'
    }
    return '/'
  }
})
const app = createApp(RouterView)
app.config.errorHandler = (_error, _instance, info) => {
  console.error('Vue error', { phase: info })
}
app.use(createPinia()).use(router).mount('#app')
