<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { authenticated, describeError } from './session'
import { init, use } from 'echarts/core'
import { LineChart } from 'echarts/charts'
import { GridComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

use([LineChart, GridComponent, TooltipComponent, CanvasRenderer])
const modes = [
  ['small','40 人搶 10 張'], ['peak','300 人搶 10 張'],
  ['repeat','同帳號重送 4 次'], ['steady','每秒 5 人 × 60 秒'],
]
type Snapshot = {
  readyToRun:boolean; phase:string; mode:string; busy:boolean; samples:number[][]; nodes:number[]
  accounts:number; stock:number; replicas:number; progress:number; queued:number; sold:number
  error:number; replay:number; badReplay:number; ready:number; unacked:number; missing:boolean
  p95:number; p99:number; rps:number; issued:number; unique:number; redis:number; db:number; drained:number; events:number
}
const data = ref<Snapshot>()
const selected = ref('small')
const online = ref(false)
const pending = ref(false)
const message = ref('')
const plot = ref<HTMLDivElement>()
const controller = new AbortController()
let reconnect: number
let chart: ReturnType<typeof init>
const resize = () => chart.resize()
const stats = computed(() => {
  const s = data.value
  return [['首送請求',s && s.queued+s.sold+s.error],['排隊受理',s?.queued],['已發完',s?.sold],
    ['正式發券',s?.issued ?? s?.samples.at(-1)?.[2]]]
})
const checks = computed(() => {
  const s = data.value
  if (!s || s.issued == null) return []
  return [
    ['無超發',s.issued <= s.stock], ['每人最多一張',s.unique === s.issued],
    ['庫存一致',s.redis === s.db && s.db === s.stock-s.issued],
    ['訊息處理完成',s.drained === 1], ['發券數符合預期',s.issued === Math.min(s.stock,s.accounts) && s.events === s.issued],
  ] as const
})
async function start() {
  pending.value = true
  message.value = ''
  try {
    await authenticated({url:'/admin/demo/run/'+selected.value,method:'POST',headers:{'X-Demo':'start'}})
  } catch (error) { message.value = describeError(error) }
  finally { pending.value = false }
}
async function connect() {
  try {
    const stream = await authenticated<ReadableStream<Uint8Array>>({
      url:'/admin/demo/events', adapter:'fetch', responseType:'stream', timeout:0, signal:controller.signal,
    })
    const reader = stream.getReader()
    const decoder = new TextDecoder()
    let buffer = ''
    while (!controller.signal.aborted) {
      const { done, value } = await reader.read()
      if (done) break
      const frames = (buffer+decoder.decode(value,{stream:true})).split('\n\n')
      buffer = frames.pop()!
      for (const frame of frames) {
        if (frame.startsWith('data: ')) render(JSON.parse(frame.slice(6)))
      }
    }
  } catch { online.value = false }
  if (!controller.signal.aborted) reconnect = window.setTimeout(connect, online.value ? 0 : 3000)
}
function render(s: Snapshot) {
  if (s.mode !== 'warm' && s.mode && (s.busy || !data.value)) selected.value = s.mode
  data.value = s
  online.value = true
  chart.setOption({
    grid:{left:42,right:28,top:20,bottom:32}, tooltip:{trigger:'axis'},
    xAxis:{type:'value',min:0,axisLabel:{formatter:'{value}s',color:'#9eafc6'}},
    yAxis:{type:'value',min:0,minInterval:1,axisLabel:{color:'#9eafc6'},splitLine:{lineStyle:{color:'#263447'}}},
    series:['Redis 剩餘','正式發券'].map((name,i)=>({
      name,type:'line',animation:false,color:i ? '#9bafff':'#54e3c1',symbolSize:6,
      data:s.samples.map(row=>[row[0]/1000,row[i+1]]),
    })),
  })
}
onMounted(() => {
  chart = init(plot.value)
  window.addEventListener('resize',resize)
  connect()
})
onUnmounted(() => {
  controller.abort()
  window.clearTimeout(reconnect)
  window.removeEventListener('resize',resize)
  chart.dispose()
})
</script>

<template>
  <div class="monitor">
    <header><div><small>COUPON LAB　 /　 LIVE</small><h1>搶券壓力測試</h1></div>
      <strong role="status">{{ online ? data?.phase : '連線中，請確認已使用 start-demo.sh 啟動' }}
        <template v-if="data?.phase === '準備帳號'"> {{ data.progress ?? 0 }} / {{ data.accounts }}</template>
      </strong>
    </header>
    <nav>
      <button v-for="[key,title] in modes" :key="key" :aria-pressed="selected===key"
        :disabled="pending || data?.busy" @click="selected=key">{{ title }}</button>
      <button class="start" :disabled="pending || !online || !data?.readyToRun || data?.busy" @click="start">{{ data?.busy ? (data.mode === 'warm' ? '預熱中…' : '執行中…') : '開始壓測 →' }}</button>
    </nav>
    <p v-if="message" role="alert">{{ message }}</p>
    <p v-if="data?.mode && data.mode !== 'warm'">本次結果 · {{ modes.find(m=>m[0]===data?.mode)?.[1] }}　初始庫存 {{ data.stock ?? '—' }}　後端副本 {{ data.replicas ?? '—' }}</p>
    <section class="stats"><article v-for="[label,value] in stats" :key="label">{{ label }}<b>{{ value ?? '—' }}</b></article></section>
    <section class="grid">
      <article><h2>庫存與發券趨勢 <small>● Redis 剩餘　<span>● 正式發券</span></small></h2>
        <div ref="plot" class="plot"></div>
        <p>橫軸為啟動 k6 後的秒數，僅呈現實際採樣點。{{ data?.missing ? '部分採樣失敗。' : '' }}</p>
      </article>
      <article><h2>首送效能</h2>
        <div class="line">平均 RPS（估算）<strong>{{ data?.rps?.toFixed(1) ?? '—' }}</strong></div>
        <div class="line">P95 / P99 (ms)<strong>{{ data?.p95?.toFixed(1) ?? '—' }} / {{ data?.p99?.toFixed(1) ?? '—' }}</strong></div>
        <div class="line">異常回應<strong>{{ data?.error ?? '—' }}</strong></div>
        <div class="line">重送 / 未通過<strong>{{ data?.replay ?? '—' }} / {{ data?.badReplay ?? '—' }}</strong></div>
        <div class="line">RabbitMQ 待處理 / 未確認<strong>{{ data?.ready ?? '—' }} / {{ data?.unacked ?? '—' }}</strong></div>
      </article>
      <article><h2>最終核對</h2>
        <p v-if="!checks.length">等待發券與佇列核對結果</p>
        <div v-for="[name,ok] in checks" :key="name" class="line">{{ name }}<strong :class="{fail:!ok}">{{ ok ? '通過' : '未通過' }}</strong></div>
      </article>
      <article><h2>資料與副本</h2>
        <div class="line">Redis / DB 最終餘量<strong>{{ data?.redis ?? '—' }} / {{ data?.db ?? '—' }}</strong></div>
        <div class="line">唯一領券人數<strong>{{ data?.unique ?? '—' }}</strong></div>
        <p>各副本 QUEUED 日誌含同鍵重送，壓測期間定期更新。</p>
        <div v-for="(n,i) in data?.nodes" :key="i" class="line">副本 {{ i+1 }}<strong>{{ n }}</strong></div>
      </article>
    </section>
  </div>
</template>

<style scoped>
:global(body){margin:0}
.monitor{background:#09111d;color:#afbed1;font:15px/1.55 system-ui,sans-serif;border-radius:16px;padding:clamp(12px,3vw,30px);font-variant-numeric:tabular-nums}
header,nav,.line,h2{display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap}
h1,h2,b{color:#f3f7ff;margin:4px 0}h1{font-size:30px}h2{font-size:17px;margin-bottom:15px}
strong,small{color:#54e3c1}small{letter-spacing:1px;font-size:12px}span{color:#9bafff}.fail{color:#ff918c}
nav{justify-content:flex-start;margin:24px 0}button,article{background:#111e2f;border:1px solid #29394f;border-radius:14px}
.monitor nav button{background:#111e2f;border:1px solid #29394f;padding:11px 16px;font:inherit;color:inherit;cursor:pointer;border-radius:8px}
.monitor nav button[aria-pressed=true]{border-color:#54e3c1;color:#54e3c1;background:#103333}
.monitor nav .start{background:#54e3c1;color:#071e1a;font-weight:bold;margin-left:auto}button:disabled{cursor:default}.start:disabled{opacity:.6}
section{display:grid;gap:14px;margin-bottom:14px}.stats{grid-template-columns:repeat(4,1fr)}.grid{grid-template-columns:1.5fr 1fr}
article{padding:20px;min-width:0}b{display:block;font-size:34px}.plot{height:202px}.monitor p{color:#afbed1;font-size:13px;margin:12px 0}.line{padding:10px 0;border-top:1px solid #263447}
@media(max-width:760px){.stats{grid-template-columns:1fr 1fr}.grid{grid-template-columns:1fr}.start{margin:0}article{padding:14px}}
</style>
