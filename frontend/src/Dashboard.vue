<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import ActivityPanel from './ActivityPanel.vue'
import CheckoutPanel from './CheckoutPanel.vue'
import MyCouponsPanel from './MyCouponsPanel.vue'
import { authenticated, describeError, refreshSession, signIn, signedIn, signOut } from './session'
import './dashboard.css'

type Tab = 'activities' | 'coupons' | 'checkout'
const tabs: { id: Tab; label: string }[] = [
  { id: 'activities', label: '活動' },
  { id: 'coupons', label: '我的優惠券' },
  { id: 'checkout', label: '結帳' },
]
const tab = ref<Tab>('activities')
const restoring = ref(true)
const email = ref('')
const password = ref('')
const registering = ref(false)
const busy = ref(false)
const message = ref('')

const router = useRouter()
const member = ref(false)
async function identify() {
  member.value = false
  if (signedIn.value) {
    const account = await authenticated<{ role: string }>({ url: '/me' })
    if (account.role === 'ADMIN') await router.replace('/admin')
    else member.value = account.role === 'MEMBER'
  }
}

onMounted(async () => {
  if (!signedIn.value) await refreshSession()
  await retryIdentity()
})

async function retryIdentity() {
  restoring.value = true
  message.value = ''
  try {
    await identify()
  } catch (error) {
    message.value = describeError(error)
  }
  restoring.value = false
}

async function submit() {
  if (busy.value) return
  busy.value = true
  message.value = ''
  try {
    member.value = false
    await signIn(email.value, password.value, registering.value)
    password.value = ''
    await identify()
    tab.value = 'activities'
  } catch (error) {
    message.value = describeError(error)
  } finally {
    busy.value = false
  }
}

async function logout() {
  busy.value = true
  message.value = ''
  try {
    member.value = false
    await signOut()
  } catch {
    message.value = '伺服器未確認登出，請重試登出。'
  } finally {
    busy.value = false
  }
}

function toggleRegistration() {
  registering.value = !registering.value
  message.value = ''
}
</script>

<template>
  <div class="lab">
    <header class="topbar">
      <RouterLink class="brand" to="/">限量優惠券</RouterLink>
      <nav v-if="signedIn && member" aria-label="主要功能">
        <button
          v-for="entry in tabs"
          :key="entry.id"
          type="button"
          :aria-current="tab === entry.id ? 'page' : undefined"
          @click="tab = entry.id"
        >
          {{ entry.label }}
        </button>
      </nav>
      <button v-if="signedIn" class="secondary" :disabled="busy" @click="logout">登出</button>
    </header>
    <main class="content">
      <p v-if="restoring" class="empty" role="status">正在確認登入狀態…</p>
      <div v-else-if="!signedIn" class="signin">
        <h1>{{ registering ? '建立帳號' : '登入' }}</h1>
        <p>登入後查看限量活動、領券或結帳。</p>
        <form @submit.prevent="submit">
          <label>
            Email
            <input v-model="email" type="email" required maxlength="254" autocomplete="email" />
          </label>
          <label>
            密碼
            <input
              v-model="password"
              type="password"
              required
              maxlength="256"
              :minlength="registering ? 15 : undefined"
              :autocomplete="registering ? 'new-password' : 'current-password'"
            />
          </label>
          <p v-if="registering" class="hint">密碼至少 15 個字元。</p>
          <p v-if="message" class="notice" role="status">{{ message }}</p>
          <button type="submit" :disabled="busy">
            {{ busy ? '處理中…' : registering ? '註冊並登入' : '登入' }}
          </button>
        </form>
        <button
          class="text-button"
          :disabled="busy"
          @click="toggleRegistration"
        >
          {{ registering ? '已有帳號，返回登入' : '建立帳號' }}
        </button>
        <button
          v-if="message === '伺服器未確認登出，請重試登出。'"
          class="secondary"
          :disabled="busy"
          @click="logout"
        >
          重試登出
        </button>
      </div>
      <p v-else-if="!member" class="notice" role="status">
        {{ message || '正在確認帳號權限…' }}
        <button v-if="!busy" class="secondary" @click="retryIdentity">重新確認</button>
      </p>
      <ActivityPanel v-else-if="tab === 'activities'" />
      <MyCouponsPanel v-else-if="tab === 'coupons'" />
      <CheckoutPanel v-else />
    </main>
    <footer class="footer"><RouterLink to="/health">服務狀態</RouterLink></footer>
  </div>
</template>
