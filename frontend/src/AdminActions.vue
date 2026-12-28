<script setup lang="ts">
import { adminList } from './adminList'
import AdminPager from './AdminPager.vue'

interface Action {
  id: string
  actor: string
  action: string
  target: string
  occurredAt: string
}
const labels: Record<string, string> = {
  RESET_DEMO: '重置 Demo 資料',
  CREATE_PRODUCT: '新增商品',
  EDIT_PRODUCT: '更新商品',
  CREATE_ACTIVITY: '建立草稿',
  EDIT_ACTIVITY: '編輯草稿',
  PUBLISH_ACTIVITY: '發布活動',
}
const { rows, page, hasNext, busy, error, load } = adminList<Action>('/admin/actions')
</script>

<template>
  <header class="section-head">
    <h1>操作紀錄</h1>
    <button :disabled="busy" @click="load()">重新整理</button>
  </header>
  <p v-if="error" class="notice" role="alert">{{ error }}</p>
  <p v-if="!busy && !rows.length && !error" class="empty">尚無操作紀錄。</p>
  <ul class="list">
    <li v-for="row in rows" :key="row.id" class="list-item">
      <div>
        <h2>{{ labels[row.action] }} · {{ row.target }}</h2>
        <p>管理員 {{ row.actor }}</p>
      </div>
      <time>{{ new Date(row.occurredAt).toLocaleString('zh-TW') }}</time>
    </li>
  </ul>
  <AdminPager :page="page" :has-next="hasNext" :busy="busy" @change="load" />
</template>
