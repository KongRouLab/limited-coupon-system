<script setup lang="ts">
import axios from 'axios'
import { computed, onMounted, ref } from 'vue'
import { activeAccount, authenticated, describeError } from './session'
import { checkoutRetry } from './checkoutRetry'
import type { Coupon, Order, Page, Product } from './types'

const products = ref<Product[]>([])
const productPage = ref(0)
const productHasNext = ref(false)
const selected = ref<Record<string, { product: Product; quantity: number }>>({})
const coupons = ref<Coupon[]>([])
const couponId = ref('')
const loading = ref(false)
const busy = ref(false)
const error = ref('')
const result = ref<Order | null>(null)
const cart = computed(() => Object.values(selected.value))
const subtotal = computed(() =>
  cart.value.reduce((sum, item) => sum + item.product.unitPriceTwd * item.quantity, 0)
)
const discount = computed(() => {
  const coupon = coupons.value.find(item => item.id === couponId.value)
  return Math.min(subtotal.value, coupon?.faceValueTwd ?? 0)
})

async function loadProducts(page = 0) {
  loading.value = true
  try {
    const data = await authenticated<Page<Product>>({ url: '/products', params: { page } })
    products.value = data.items
    productPage.value = page
    productHasNext.value = data.hasNext
  } catch (failure) {
    error.value = describeError(failure)
  } finally {
    loading.value = false
  }
}

async function loadCoupons() {
  const available: Coupon[] = []
  let page = 0
  let hasNext = true
  while (hasNext) {
    const data = await authenticated<Page<Coupon>>({ url: '/coupons/me', params: { page } })
    available.push(...data.items.filter(coupon => coupon.status === 'UNUSED'))
    hasNext = data.hasNext
    page++
  }
  coupons.value = available
}

function quantity(product: Product, event: Event) {
  const input = event.target as HTMLInputElement
  const count = Math.min(99, Math.max(0, Math.trunc(Number(input.value) || 0)))
  input.value = String(count)
  if (count) selected.value[product.sku] = { product, quantity: count }
  else delete selected.value[product.sku]
}

async function checkout() {
  if (busy.value || !cart.value.length) return
  busy.value = true
  result.value = null
  error.value = ''
  try {
    const payload = {
      items: cart.value.map(item => ({
        sku: item.product.sku,
        quantity: item.quantity,
        expectedUnitPriceTwd: item.product.unitPriceTwd,
      })),
      couponId: couponId.value || null,
    }
    const retry = checkoutRetry(activeAccount(), payload)
    result.value = await authenticated<Order>({
      url: '/orders',
      method: 'POST',
      headers: { 'Idempotency-Key': retry.key },
      data: payload,
    })
    retry.confirm()
    selected.value = {}
    couponId.value = ''
    try {
      await loadCoupons()
    } catch {
      error.value = '訂單已成立，暫時無法更新票券清單。'
    }
  } catch (failure) {
    if (axios.isAxiosError(failure) && failure.response?.data?.code === 'CATALOG_CHANGED') {
      selected.value = {}
      error.value = '商品已改價或下架，請依最新價格重新選擇商品並確認結帳。'
      await loadProducts()
    } else {
      error.value = describeError(failure)
    }
  } finally {
    busy.value = false
  }
}

onMounted(async () => {
  await Promise.all([
    loadProducts(),
    loadCoupons().catch(failure => {
      error.value = describeError(failure)
    }),
  ])
})
</script>

<template>
  <section aria-labelledby="checkout-heading">
    <header class="section-head">
      <div>
        <h1 id="checkout-heading">結帳</h1>
        <p>選擇商品與要使用的優惠券。</p>
      </div>
    </header>
    <p v-if="error" class="notice" role="status">{{ error }}</p>
    <div v-if="result" class="success" role="status">
      <strong>訂單成立 · NT$ {{ result.totalTwd }}</strong>
      <p>訂單編號 {{ result.id }}</p>
    </div>
    <div class="checkout-layout">
      <div>
        <p v-if="loading && !products.length" role="status">正在讀取商品…</p>
        <ul v-else class="list">
          <li v-for="item in products" :key="item.sku" class="list-item">
            <div>
              <h2>{{ item.name }}</h2>
              <p>NT$ {{ item.unitPriceTwd }}</p>
            </div>
            <label class="quantity">
              數量
              <input
                type="number"
                min="0"
                max="99"
                step="1"
                :aria-label="item.name + '數量'"
                :disabled="busy"
                :value="selected[item.sku]?.quantity ?? 0"
                @input="quantity(item, $event)"
              />
            </label>
          </li>
        </ul>
        <div v-if="productPage || productHasNext" class="pagination">
          <button
            class="secondary"
            :disabled="loading || !productPage"
            @click="loadProducts(productPage - 1)"
          >
            上一頁
          </button>
          <button
            class="secondary"
            :disabled="loading || !productHasNext"
            @click="loadProducts(productPage + 1)"
          >
            下一頁
          </button>
        </div>
      </div>
      <form class="summary" @submit.prevent="checkout">
        <h2>訂單摘要</h2>
        <label>
          優惠券
          <select v-model="couponId" :disabled="busy">
            <option value="">不使用優惠券</option>
            <option v-for="coupon in coupons" :key="coupon.id" :value="coupon.id">
              {{ coupon.title }} · NT$ {{ coupon.faceValueTwd }}
            </option>
          </select>
        </label>
        <dl>
          <div>
            <dt>商品小計</dt>
            <dd>NT$ {{ subtotal }}</dd>
          </div>
          <div>
            <dt>預估折抵</dt>
            <dd>− NT$ {{ discount }}</dd>
          </div>
          <div class="total">
            <dt>預估應付</dt>
            <dd>NT$ {{ subtotal - discount }}</dd>
          </div>
        </dl>
        <button type="submit" :disabled="busy || !cart.length">
          {{ busy ? '處理中…' : '確認結帳' }}
        </button>
      </form>
    </div>
  </section>
</template>
