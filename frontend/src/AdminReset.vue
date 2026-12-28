<script setup lang="ts">
import axios from 'axios'
import { ref } from 'vue'
import { authenticated } from './session'

const confirming = ref(false)
const phrase = ref('')
const busy = ref(false)
const message = ref('')

function cancel() {
  confirming.value = false
  phrase.value = ''
}

async function reset() {
  if (!confirming.value || phrase.value !== 'RESET' || busy.value) return
  busy.value = true
  message.value = ''
  try {
    const result = await authenticated<{ status: string }>({
      method: 'POST', url: '/admin/demo/reset', timeout: 0,
      headers: { 'X-Demo': 'reset', 'X-Confirm-Reset': phrase.value },
    })
    if (result.status === 'done') message.value = '重置完成，請到活動管理確認新活動。'
    else if (result.status === 'stock_unknown') message.value = '新活動已建立，但庫存尚未確認。請另開無痕視窗，用會員帳號開啟「活動」，再回管理員視窗重新整理活動管理，勿再次重置。'
    else if (result.status === 'pending') message.value = '發券尚未完成或帳務不一致，未刪除資料。請檢查佇列與發券紀錄。'
    else if (result.status === 'partial') message.value = '資料庫已重置，但清理或恢復服務失敗。請檢查啟動終端機，勿重複送出。'
    else message.value = '重置未確認，請檢查啟動終端機與操作紀錄。'
  } catch (error) {
    if (axios.isAxiosError(error) && error.response?.status === 409) {
      message.value = '預熱、壓測或重置正在進行，本次未執行。'
    } else message.value = '無法確認重置結果。請檢查整合服務與操作紀錄，勿直接重試。'
  } finally {
    busy.value = false
    cancel()
  }
}
</script>

<template>
  <section class="reset">
    <h1>重置 Demo 資料</h1>
    <p>僅適用於 start-demo.sh 啟動的一般展示站。壓測環境不受影響。</p>
    <ul>
      <li>永久刪除所有活動（含草稿）、優惠券、訂單、訂單明細與對應的 Redis 資料。</li>
      <li>保留帳號、管理員權限、商品和操作紀錄。</li>
      <li>建立「本機展示優惠券」，限量 10 張、面額 100 元，開放領取 1 小時。</li>
    </ul>
    <p>一般站會暫停服務直到後端重新就緒。請先結束其他操作，確認發券已完成。</p>
    <p v-if="busy" role="status">正在檢查訊息、重置資料並恢復服務，請勿關閉或重新整理。</p>
    <form v-else-if="confirming" @submit.prevent="reset">
      <label>此操作無法復原。請輸入 RESET 確認
        <input v-model="phrase" autocomplete="off" />
      </label>
      <button class="secondary" type="button" @click="cancel">取消</button>
      <button class="danger" :disabled="phrase !== 'RESET'">確定刪除並重建</button>
    </form>
    <button v-else class="danger" @click="confirming = true; message = ''">重置 Demo 資料</button>
    <p v-if="message" role="status">{{ message }}</p>
  </section>
</template>

<style scoped>
.reset { max-width: 44rem; line-height: 1.8; }
.reset p, .reset form { margin: 1rem 0; }
.reset input { display: block; margin: .5rem 0 1rem; }
.reset .danger { background: #a32a24; border-color: #a32a24; }
.reset .secondary { margin-right: .6rem; }
</style>
