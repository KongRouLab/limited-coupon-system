<script setup lang="ts">
import axios from 'axios'
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { authenticated, describeError } from './session'
import type { Activity } from './types'

type Receipt = { status: 'QUEUED' | 'ISSUED'; eventId: string }
const rows = ref<Activity[]>([])
const page = ref(0)
const busy = ref(false)
const message = ref('')
const claiming = ref<string[]>([])
const states = ref<Record<string, string>>({})
const keys = new Map<string, string>()
const now = ref(Date.now())
const canNext = computed(() => rows.value.length === 20)
let timer: ReturnType<typeof setInterval> | undefined
let stopped = false
let polling = false

async function load(target = page.value) {
  if (busy.value) return
  busy.value = true
  message.value = ''
  try {
    rows.value = await authenticated<Activity[]>({ url: '/activities', params: { page: target } })
    page.value = target
  } catch (error) {
    message.value = describeError(error)
  } finally {
    busy.value = false
  }
}

function phase(activity: Activity) {
  if (now.value < Date.parse(activity.startsAt)) return 'UPCOMING'
  if (now.value >= Date.parse(activity.endsAt)) return 'ENDED'
  return 'ACTIVE'
}

function countdown(activity: Activity) {
  const state = phase(activity)
  if (state === 'ENDED') return '活動已結束'
  const target = Date.parse(state === 'ACTIVE' ? activity.endsAt : activity.startsAt)
  const seconds = Math.max(0, Math.ceil((target - now.value) / 1000))
  return (
    (state === 'ACTIVE' ? '距結束 ' : '距開始 ') +
    (seconds >= 3600 ? Math.floor(seconds / 3600) + ' 小時 ' : '') +
    (Math.floor(seconds / 60) % 60) +
    ' 分 ' +
    (seconds % 60) +
    ' 秒'
  )
}

async function readReceipt(id: string) {
  const receipt = await authenticated<Receipt>({ url: '/activities/' + id + '/claims/me' })
  if (!stopped) states.value[id] = receipt.status
}

async function claim(activity: Activity) {
  const id = activity.id
  if (claiming.value.includes(id)) return
  claiming.value.push(id)
  const key = keys.get(id) ?? crypto.randomUUID()
  keys.set(id, key)
  message.value = ''
  try {
    const receipt = await authenticated<Receipt>({
      url: '/activities/' + id + '/claims',
      method: 'POST',
      headers: { 'Idempotency-Key': key },
    })
    states.value[id] = receipt.status
    await load()
  } catch (error) {
    const state = axios.isAxiosError(error) ? error.response?.data?.status : undefined
    if (state === 'ALREADY_CLAIMED') {
      message.value = '這個活動已領取或已受理過。'
      try {
        await readReceipt(id)
      } catch {
        message.value = '這個活動已受理過領券，請稍後確認。'
      }
    } else {
      if (state === 'SOLD_OUT') await load()
      message.value = state === 'SOLD_OUT' ? '優惠券已發完。' : describeError(error)
    }
  } finally {
    claiming.value = claiming.value.filter(item => item !== id)
  }
}

onMounted(() => {
  void load()
  timer = setInterval(async () => {
    now.value = Date.now()
    if (polling || stopped) return
    polling = true
    try {
      await Promise.all(
        Object.keys(states.value)
          .filter(id => states.value[id] === 'QUEUED')
          .map(async id => {
            try {
              await readReceipt(id)
            } catch {
              /* 暫時查不到時保留排隊狀態。 */
            }
          })
      )
    } finally {
      polling = false
    }
  }, 1500)
})
onUnmounted(() => {
  stopped = true
  clearInterval(timer)
})
</script>

<template>
  <section aria-labelledby="activity-heading">
    <header class="section-head">
      <div>
        <h1 id="activity-heading">限量活動</h1>
        <p>查看活動時間與目前可用的優惠券。</p>
      </div>
      <button class="secondary" type="button" :disabled="busy" @click="load()">重新整理</button>
    </header>
    <p v-if="message" class="notice" role="status">{{ message }}</p>
    <p v-if="busy && !rows.length" role="status">正在讀取活動…</p>
    <p v-else-if="!rows.length" class="empty">目前沒有活動。</p>
    <ul v-else class="list">
      <li v-for="activity in rows" :key="activity.id" class="list-item">
        <div>
          <h2>{{ activity.title }}</h2>
          <p>{{ countdown(activity) }}</p>
          <p>{{ activity.stockKnown ? '剩餘 ' + activity.remaining + ' 張' : '庫存暫不可用' }}</p>
        </div>
        <div class="item-end">
          <strong>NT$ {{ activity.faceValueTwd }}</strong>
          <span v-if="states[activity.id] === 'ISSUED'" class="tag">已領取</span>
          <span v-else-if="states[activity.id] === 'QUEUED'" class="tag">排隊中</span>
          <button
            v-else
            type="button"
            :disabled="
              phase(activity) !== 'ACTIVE' ||
              !activity.stockKnown ||
              !activity.remaining ||
              claiming.includes(activity.id)
            "
            @click="claim(activity)"
          >
            {{ claiming.includes(activity.id) ? '送出中…' : '領取' }}
          </button>
        </div>
      </li>
    </ul>
    <div class="pagination">
      <button class="secondary" :disabled="busy || page === 0" @click="load(page - 1)">
        上一頁
      </button>
      <span>第 {{ page + 1 }} 頁</span>
      <button class="secondary" :disabled="busy || !canNext" @click="load(page + 1)">下一頁</button>
    </div>
  </section>
</template>
