<script setup lang="ts">
import { useRouter } from 'vue-router'
import { signedIn, signOut } from './session'
import { ref, watch } from 'vue'

const router = useRouter()
const leaving = ref(false)
const failed = ref(false)
watch(signedIn, value => {
  if (!value && !leaving.value) router.replace('/')
})
async function logout() {
  leaving.value = true
  try {
    await signOut()
    await router.replace('/')
  } catch {
    failed.value = true
  } finally {
    leaving.value = false
  }
}
</script>

<template>
  <div class="lab admin">
    <header class="topbar" :inert="leaving">
      <RouterLink class="brand" to="/admin">限量優惠券</RouterLink>
      <nav aria-label="後台功能">
        <RouterLink to="/admin/activities">活動管理</RouterLink>
        <RouterLink to="/admin/products">商品管理</RouterLink>
        <RouterLink to="/admin/actions">操作紀錄</RouterLink>
        <RouterLink to="/admin/demo">壓力測試</RouterLink>
        <RouterLink to="/admin/reset">重置 Demo</RouterLink>
      </nav>
      <button class="secondary" :disabled="leaving" @click="logout">登出</button>
    </header>
    <main class="content">
      <p v-if="failed" class="notice">伺服器未確認登出，請重試。</p>
      <RouterView v-if="signedIn" />
    </main>
  </div>
</template>

<style>
.admin nav a {
  text-decoration: none;
  padding: 0.6rem;
  border-radius: 0.5rem;
}
.admin nav .router-link-active {
  background: var(--moss);
  font-weight: bold;
}
.admin .summary {
  margin-bottom: 1rem;
  grid-template-columns: repeat(auto-fit, minmax(14rem, 1fr));
  align-items: end;
}
.admin .tools {
  display: flex;
  gap: 0.6rem;
  flex-wrap: wrap;
  align-items: center;
}
.admin .tools input,
.admin .tools select {
  width: auto;
  max-width: 100%;
}
.admin .list-item {
  overflow-wrap: anywhere;
  flex-wrap: wrap;
}
.admin .filters {
  margin-bottom: 1rem;
}
.admin .tag {
  display: inline-block;
  margin-left: 0.5rem;
}
.admin small {
  color: var(--muted);
}
.admin .topbar nav {
  flex-wrap: wrap;
}
</style>
