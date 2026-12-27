<script setup lang="ts">
import { ref } from 'vue'
import { adminList } from './adminList'
import AdminPager from './AdminPager.vue'

interface Draft {
  id: string
  title: string
  total: number
  faceValueTwd: number
  startsAt: string
  endsAt: string
  version: number
}
interface Row extends Draft {
  published: boolean
  issued: number
  remaining: number | null
  databaseAt: string
  redisAt: string
}
const url = '/admin/activities'
const { rows, page, hasNext, busy, error, load } = adminList<Row>(url)
const form = ref<Draft>()
function local(value: string) {
  const date = new Date(value)
  return new Date(date.getTime() - date.getTimezoneOffset() * 60000).toISOString().slice(0, 19)
}
function display(value: string) {
  return new Date(value).toLocaleString('zh-TW')
}

function save(item: Draft) {
  const { id, title, total, faceValueTwd, version } = item
  const startsAt = new Date(item.startsAt).toISOString()
  const endsAt = new Date(item.endsAt).toISOString()
  if (endsAt <= startsAt) {
    error.value = '結束時間須晚於開始時間。'
    return
  }
  load(
    id ? page.value : 0,
    {
      url: id ? url + '/' + id : url,
      method: id ? 'PUT' : 'POST',
      data: { title, total, faceValueTwd, startsAt, endsAt, version },
    },
    () => {
      form.value = undefined
    }
  )
}

function publish(row: Row) {
  if (confirm('發布後將固定活動規則。確定發布「' + row.title + '」？')) {
    load(page.value, {
      url: url + '/' + row.id + '/publish',
      method: 'POST',
      params: { version: row.version },
    })
  }
}

function createDraft() {
  form.value = {
    id: '',
    title: '',
    total: 1,
    faceValueTwd: 1,
    startsAt: '',
    endsAt: '',
    version: 0,
  }
}
</script>

<template>
  <header class="section-head">
    <h1>活動管理</h1>
    <div class="tools">
      <button class="secondary" :disabled="busy" @click="load(page)">更新概況</button>
      <button
        :disabled="busy"
        @click="createDraft"
      >
        新增草稿
      </button>
    </div>
  </header>
  <form v-if="form" class="summary" @submit.prevent="save(form)">
    <label>活動名稱<input v-model.trim="form.title" maxlength="120" required /></label>
    <label>
      總張數
      <input v-model.number="form.total" type="number" min="1" max="2147483647" required />
    </label>
    <label>
      面額（NT$）
      <input
        v-model.number="form.faceValueTwd"
        type="number"
        min="1"
        max="2147483647"
        required
      />
    </label>
    <label>開始時間<input v-model="form.startsAt" type="datetime-local" step="1" required /></label>
    <label>結束時間<input v-model="form.endsAt" type="datetime-local" step="1" required /></label>
    <div class="tools">
      <button :disabled="busy">儲存草稿</button>
      <button class="secondary" type="button" @click="form = undefined">取消</button>
    </div>
  </form>
  <p v-if="error" class="notice" role="alert">{{ error }}</p>
  <p v-if="!rows.length && !busy && !error" class="empty">尚無活動。</p>
  <ul class="list">
    <li v-for="row in rows" :key="row.id" class="list-item">
      <div>
        <h2>
          {{ row.title }} <span class="tag">{{ row.published ? '已發布' : '草稿' }}</span>
        </h2>
        <p>{{ display(row.startsAt) }} 至 {{ display(row.endsAt) }}</p>
        <p>面額 NT$ {{ row.faceValueTwd }} · 共 {{ row.total }} 張</p>
        <template v-if="row.published">
          <p>
            正式發券 {{ row.issued }} 張 <small>PostgreSQL · {{ display(row.databaseAt) }}</small>
          </p>
          <p>
            可領餘量 {{ row.remaining ?? '未知' }} <small>Redis · {{ display(row.redisAt) }}</small>
          </p>
        </template>
      </div>
      <div v-if="!row.published" class="tools">
        <button
          class="secondary"
          :disabled="busy"
          @click="form = { ...row, startsAt: local(row.startsAt), endsAt: local(row.endsAt) }"
        >
          編輯
        </button>
        <button :disabled="busy || !!form" @click="publish(row)">發布</button>
      </div>
    </li>
  </ul>
  <AdminPager :page="page" :has-next="hasNext" :busy="busy" @change="load" />
</template>
