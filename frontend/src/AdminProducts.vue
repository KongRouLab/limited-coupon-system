<script setup lang="ts">
import { ref } from 'vue'
import type { Product } from './types'
import { adminList } from './adminList'
import AdminPager from './AdminPager.vue'

type Row = Product & { listed: boolean; version: number }
const url = '/admin/products'
const q = ref('')
const status = ref('')
const form = ref<Row>()
const { rows, page, hasNext, busy, error, load } = adminList<Row>(url, () => ({
  q: q.value,
  listed: status.value || undefined,
}))

function save(item: Row) {
  const { sku, name, unitPriceTwd, listed, version } = item
  const creating = version < 0
  const request = creating
    ? { method: 'POST', url, data: { sku, name, unitPriceTwd } }
    : { method: 'PUT', url: url + '/' + sku, data: { name, unitPriceTwd, listed, version } }
  load(creating ? 0 : page.value, request, () => {
    form.value = undefined
    if (creating) {
      q.value = sku
      status.value = ''
    }
  })
}
</script>

<template>
  <header class="section-head">
    <h1>商品管理</h1>
    <button
      :disabled="busy"
      @click="form = { sku: '', name: '', unitPriceTwd: 1, listed: false, version: -1 }"
    >
      新增商品
    </button>
  </header>
  <form class="tools filters" @submit.prevent="load()">
    <input v-model="q" type="search" aria-label="搜尋商品" placeholder="SKU 或商品名稱" />
    <select v-model="status" aria-label="上架狀態">
      <option value="">全部狀態</option>
      <option value="true">已上架</option>
      <option value="false">已下架</option>
    </select>
    <button class="secondary" :disabled="busy">搜尋</button>
  </form>
  <form v-if="form" class="summary" @submit.prevent="save(form)">
    <label>
      SKU
      <input
        v-model="form.sku"
        required
        pattern="[A-Za-z0-9][A-Za-z0-9_\-]{0,39}"
        :disabled="form.version >= 0"
      />
    </label>
    <label>商品名稱<input v-model.trim="form.name" required maxlength="120" /></label>
    <label>
      單價（NT$）
      <input
        v-model.number="form.unitPriceTwd"
        required
        type="number"
        min="1"
        max="2147483647"
      />
    </label>
    <div class="tools">
      <button :disabled="busy">{{ form.version < 0 ? '建立為下架商品' : '儲存' }}</button>
      <button type="button" class="secondary" @click="form = undefined">取消</button>
    </div>
  </form>
  <p v-if="error" class="notice" role="alert">{{ error }}</p>
  <ul class="list">
    <li v-for="item in rows" :key="item.sku" class="list-item">
      <div>
        <h2>
          {{ item.name }} <span class="tag">{{ item.listed ? '已上架' : '已下架' }}</span>
        </h2>
        <p>{{ item.sku }} · NT$ {{ item.unitPriceTwd }}</p>
      </div>
      <div class="tools">
        <button class="secondary" :disabled="busy" @click="form = { ...item }">編輯</button>
        <button :disabled="busy || !!form" @click="save({ ...item, listed: !item.listed })">
          {{ item.listed ? '下架' : '上架' }}
        </button>
      </div>
    </li>
  </ul>
  <p v-if="!busy && !rows.length && !error" class="empty">沒有符合條件的商品。</p>
  <AdminPager :page="page" :has-next="hasNext" :busy="busy" @change="load" />
</template>
