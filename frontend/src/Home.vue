<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElButton } from 'element-plus'
import axios from 'axios'

const status = ref('')
const checking = ref(false)
async function check() {
  checking.value = true
  status.value = '正在連線…'
  try {
    const result = await axios.get('/api/ready', { timeout: 5000 })
    status.value = result.data === true ? '服務已就緒' : '服務尚未就緒'
  } catch {
    status.value = '無法連線，請稍後再試'
  } finally {
    checking.value = false
  }
}
onMounted(check)
</script>

<template>
  <main>
    <small>COUPON LAB</small>
    <h1>限量優惠券</h1>
    <p role="status">{{ status }}</p>
    <ElButton :loading="checking" @click="check">重新檢查</ElButton>
  </main>
</template>

<style scoped>
main {
  max-width: 36rem;
  margin: 14vh auto;
  padding: 2rem;
  color: #143636;
  font-family: system-ui, sans-serif;
}
small {
  color: #087468;
  font-weight: bold;
  letter-spacing: 0.2em;
}
h1 {
  font-size: clamp(2rem, 7vw, 4rem);
  margin: 0.3em 0;
}
</style>
