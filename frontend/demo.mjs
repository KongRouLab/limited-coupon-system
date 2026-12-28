import { createServer, request } from 'node:http'
import { execFile, spawn } from 'node:child_process'
import { createInterface } from 'node:readline'
import { fileURLToPath } from 'node:url'

const web = process.env.DEMO_WEB
const scenarios = new Map([
  ['small', {}], ['peak', { LOAD_ACCOUNTS: '300' }],
  ['repeat', { LOAD_REPLAY: '1' }], ['steady', { LOAD_RATE: '5' }],
])

export function initial(mode = '') {
  return { mode, busy: Boolean(mode), phase: mode ? '啟動隔離環境' : '等待開始',
    queued: 0, sold: 0, error: 0, replay: 0, badReplay: 0, samples: [], nodes: [] }
}

export function record(state, line, timings) {
  if (!line.startsWith('@demo ')) return
  const [, key, ...args] = line.split(/\s+/)
  const values = args.map(Number)
  const [a,b,c,d,e,f] = values
  if (['sample','queue','final'].includes(key) &&
      (values.length !== (key === 'final' ? 6 : 2) || !values.every(Number.isSafeInteger))) {
    state.missing = true
    return
  }
  switch (key) {
    case 'prepare':
      Object.assign(state, { accounts:a, stock:b, replicas:c, phase:'準備帳號' })
      break
    case 'progress': state.progress = a; break
    case 'run': state.phase = '壓測中'; state.started = Date.now(); break
    case 'claim': {
      if (!['queued','sold','error'].includes(args[0]) || !Number.isFinite(b+c)) return
      state[args[0]]++
      timings.push(b)
      timings.sort((x,y) => x-y)
      const percentile = p => {
        const i = (timings.length-1)*p
        return timings[Math.floor(i)] + (i%1)*(timings[Math.ceil(i)]-timings[Math.floor(i)])
      }
      state.p95 = percentile(.95)
      state.p99 = percentile(.99)
      state.first = Math.min(state.first ?? Infinity, c-b)
      state.last = Math.max(state.last ?? 0, c)
      state.rps = timings.length * 1000 / Math.max(1, state.last-state.first)
      break
    }
    case 'replay': state.replay++; if (!a) state.badReplay++; break
    case 'drain': state.phase = '核對發券與佇列'; break
    case 'node': state.nodes[a] = b; break
    case 'missing': state.missing = true; break
    case 'queue': state.ready = a; state.unacked = b; break
    case 'sample':
      state.samples.push([Date.now()-state.started,a,b])
      break
    case 'final':
      Object.assign(state, { issued:a, unique:b, redis:c, db:d, events:e, drained:f, phase:'彙整結果' })
      if (f) state.ready = state.unacked = 0
      state.samples.push([Date.now()-state.started,c,a])
  }
}

export function passed(s) {
  const expected = Math.min(s.accounts,s.stock)
  return s.drained === 1 && s.issued === expected && s.unique === expected && s.events === expected &&
    s.redis === s.stock-expected && s.db === s.redis && s.queued === expected &&
    s.sold === s.accounts-expected && !s.error && !s.badReplay &&
    s.replay === (s.mode === 'steady' ? 0 : 4*expected)
}

let state = initial()
const clients = new Set()
function send(client) { client.write('data: '+JSON.stringify(state)+'\n\n') }
function publish() { clients.forEach(send) }
let ready = false
function start(mode) {
  const warming = mode === 'warm'
  state = initial(mode)
  if (!warming) state.phase = '建立活動'
  publish()
  const env = { ...process.env }
  for (const key in env) if (key.startsWith('LOAD_')) delete env[key]
  const child = spawn('bash', ['scripts/load-test.sh'], {
    cwd:new URL('../',import.meta.url), env:{ ...env, LOAD_DEMO:'1', DEMO_WARM:warming ? '1' : '0', ...scenarios.get(mode) },
    stdio:['ignore','pipe','pipe'],
  })
  const timings = []
  for (const input of [child.stdout,child.stderr]) {
    createInterface({ input }).on('line', line => {
      record(state,line,timings)
      if (!line.startsWith('@demo ')) console.log(line)
    })
  }
  const timer = setInterval(publish, 300)
  child.on('error', error => console.error(error.message))
  child.on('close', code => {
    clearInterval(timer)
    state.busy = false
    if (warming) {
      ready = code === 0
      state.phase = ready ? '預熱完成，可開始壓測' : '預熱失敗，請查看終端機並重新啟動'
      console.log(state.phase)
    } else {
      state.phase = code === 0 && passed(state) ? '驗證通過' : '未通過，請查看 Runner 終端機'
    }
    state.readyToRun = ready
    publish()
  })
}

function resetSite(actor) {
  return new Promise(resolve => {
    execFile('python3', ['scripts/reset-demo.py', actor], {
      cwd:new URL('../',import.meta.url), env:{ ...process.env, DEMO_RESET_CONFIRM:'RESET' },
    }, (error, stdout, stderr) => {
      if (stderr) console.error(stderr)
      resolve(error ? 'unknown' : stdout.trim())
    })
  })
}

export function demoServer(upstream, reset = resetSite) {
  let resetting = false
  return createServer(async (req,res) => {
    const fail = code => res.writeHead(code).end()
    const host = req.headers.host
    if (!['127.0.0.1:8088','localhost:8088'].includes(host)) return fail(403)
    res.setHeader('X-Frame-Options','DENY')
    if (!req.url.startsWith('/api/admin/demo/')) {
      const proxy = request({
        hostname:'127.0.0.1', port:upstream.port, method:req.method, path:req.url, headers:req.headers,
      }, response => {
        res.writeHead(response.statusCode,response.headers)
        response.pipe(res)
      })
      proxy.on('error', () => res.headersSent ? res.destroy() : fail(502))
      req.pipe(proxy)
      return
    }
    res.setHeader('Cache-Control','no-store')
    const mode = req.url.match(/^\/api\/admin\/demo\/run\/(\w+)$/)?.[1]
    const resettingSite = req.url === '/api/admin/demo/reset'
    if (req.method === 'POST') {
      if (req.headers.origin !== 'http://'+host) return fail(403)
      if (resettingSite) {
        if (req.headers['x-demo'] !== 'reset' || req.headers['x-confirm-reset'] !== 'RESET') return fail(403)
      } else {
        if (req.headers['x-demo'] !== 'start') return fail(403)
        if (!scenarios.has(mode)) return fail(400)
      }
    } else if (req.method !== 'GET' || req.url !== '/api/admin/demo/events') return fail(404)
    if (resetting) return fail(409)
    let account
    const authorization = req.headers.authorization
    if (!authorization?.startsWith('Bearer ')) return fail(401)
    try {
      const me = await fetch(new URL('/api/me',upstream), {
        headers:{ authorization }, redirect:'error', signal:AbortSignal.timeout(5000),
      })
      if (!me.ok) return fail(me.status)
      account = await me.json()
      if (account.role !== 'ADMIN') return fail(403)
    } catch { return fail(503) }
    if (res.destroyed) return
    if (resetting) return fail(409)
    if (resettingSite) {
      if (state.busy) return fail(409)
      resetting = true
      try {
        const result = await reset(account.id)
        let status = result
        // 透過活動明細觸發既有 NEW → READY 流程，絕不直接補寫 Redis。
        if (/^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/.test(result)) {
          status = 'stock_unknown'
          try {
            const detail = await fetch(new URL('/api/activities/'+result, upstream), {
              headers:{ authorization }, redirect:'error', signal:AbortSignal.timeout(10000),
            })
            if (detail.ok) {
              const activity = await detail.json()
              if (activity.id === result && activity.stockKnown === true && Number.isInteger(activity.remaining))
                status = 'done'
            }
          } catch { console.error('新活動庫存未確認，請檢查活動明細') }
        }
        res.writeHead(200, { 'Content-Type':'application/json' })
        return res.end(JSON.stringify({ status }))
      } finally { resetting = false }
    }
    if (mode) {
      if (state.busy) return fail(409)
      if (!ready) return fail(503)
      start(mode)
      return res.writeHead(202).end()
    }
    res.writeHead(200, { 'Content-Type':'text/event-stream' })
    clients.add(res)
    // 定期重新連線，讓後端重新核對權限與登入期限。
    const timeout = setTimeout(() => res.end(), 30000)
    res.on('close', () => { clearTimeout(timeout); clients.delete(res) })
    send(res)
  })
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  if (!process.env.DEMO_DIR || !/^127\.0\.0\.1:\d+$/.test(web)) throw Error('請使用 bash scripts/start-demo.sh')
  demoServer(new URL('http://'+web)).listen(8088,'127.0.0.1', () => {
    console.log('http://127.0.0.1:8088/　登入管理員後前往壓力測試')
    start('warm')
  })
}
