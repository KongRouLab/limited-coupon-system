<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { authenticated, describeError } from './session'
import type { Coupon, Page } from './types'

const data = ref<Page<Coupon>>({ items: [], page: 0, hasNext: false })
const busy = ref(false)
const error = ref('')
const label = { UNUSED: '可使用', USED: '已使用', EXPIRED: '已過期' }
const format = new Intl.DateTimeFormat('zh-TW', { dateStyle: 'medium', timeStyle: 'short' })

async function load(page = data.value.page) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    data.value = await authenticated<Page<Coupon>>({ url: '/coupons/me', params: { page } })
  } catch (failure) {
    error.value = describeError(failure)
  } finally {
    busy.value = false
  }
}
onMounted(() => load())
</script>

<template>
  <section aria-labelledby="coupon-heading">
    <header class="section-head">
      <div>
        <h1 id="coupon-heading">我的優惠券</h1>
        <p>查詢正式發放的券與使用期限。</p>
      </div>
      <button class="secondary" type="button" :disabled="busy" @click="load()">重新整理</button>
    </header>
    <p v-if="error" class="notice" role="status">{{ error }}</p>
    <p v-if="busy && !data.items.length" role="status">正在讀取優惠券…</p>
    <p v-else-if="!data.items.length" class="empty">這一頁沒有優惠券。</p>
    <ul v-else class="list">
      <li v-for="coupon in data.items" :key="coupon.id" class="list-item">
        <div>
          <h2>{{ coupon.title }}</h2>
          <p>到期 {{ format.format(new Date(coupon.expiresAt)) }}</p>
        </div>
        <div class="item-end">
          <strong>NT$ {{ coupon.faceValueTwd }}</strong>
          <span class="tag">{{ label[coupon.status] }}</span>
        </div>
      </li>
    </ul>
    <div class="pagination">
      <button class="secondary" :disabled="busy || !data.page" @click="load(data.page - 1)">
        上一頁
      </button>
      <span>第 {{ data.page + 1 }} 頁</span>
      <button class="secondary" :disabled="busy || !data.hasNext" @click="load(data.page + 1)">
        下一頁
      </button>
    </div>
  </section>
</template>
