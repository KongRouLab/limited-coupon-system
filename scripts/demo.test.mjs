import { createServer, request } from 'node:http'
import test from 'node:test'
import assert from 'node:assert/strict'
import { initial, record, passed, demoServer } from '../frontend/demo.mjs'

test('同鍵重送不增加正式發券，任一核對錯誤都阻擋通過', () => {
  const state = initial('repeat')
  const times = []
  for (const line of ['prepare 1 1 2','run','claim queued 10 100',...Array(4).fill('replay 1'),'final 1 1 0 0 1 1'])
    record(state,'@demo '+line,times)
  assert.equal(state.p99,10)
  assert.equal(passed(state),true)
  for (const diff of [{unique:0},{issued:2},{redis:1},{db:1},{events:2},{drained:0},{badReplay:1},{error:1}])
    assert.equal(passed({...state,...diff}),false)
})
test('固定速率只計首送，缺失採樣不造出零庫存', () => {
  const s = initial('steady')
  const times = []
  for (const line of ['prepare 2 32 2','run','claim queued 10 100','claim queued 20 200','sample  1','final 2 2 30 30 2 1'])
    record(s,'@demo '+line,times)
  assert.equal(s.samples.length,1)
  assert.equal(s.missing,true)
  assert.equal(s.p95,19.5)
  assert.equal(passed(s),true)
})
test('同站代理、管理員驗證與預熱前拒絕啟動', async t => {
  const host = '127.0.0.1:8088'
  const activityId = '12345678-1234-4234-8234-123456789abc'
  let remaining = 10
  let reads = 0
  const backend = createServer((req,res) => {
    if (req.url === '/admin/demo') return res.end('site')
    if (req.url === '/api/activities/'+activityId) {
      assert.equal(req.headers.authorization,'Bearer admin')
      reads++
      return res.end(JSON.stringify({id:activityId, remaining, stockKnown:remaining !== null}))
    }
    assert.equal(req.url,'/api/me')
    const role = req.headers.authorization === 'Bearer admin' ? 'ADMIN' : 'USER'
    res.end(JSON.stringify({ role, id:'actor' }))
  })
  const listen = async server => {
    await new Promise(resolve => server.listen(0,'127.0.0.1',resolve))
    t.after(() => server.close())
    return server.address().port
  }
  const actors = []
  const started = Promise.withResolvers()
  const finish = Promise.withResolvers()
  const port = await listen(demoServer(new URL('http://127.0.0.1:'+await listen(backend)), actor => {
    actors.push(actor)
    started.resolve()
    return finish.promise
  }))
  const call = (path,headers={},method='GET') => new Promise((resolve,reject) => {
    request({host:'127.0.0.1',port,path,headers:{host,...headers},method}, res => {
      res.once('data', data => {
        resolve([res.statusCode,data.toString()])
        res.destroy()
      })
      res.on('end', () => resolve([res.statusCode]))
    }).on('error',reject).end()
  })
  const events = '/api/admin/demo/events'
  const run = '/api/admin/demo/run/peak'
  const admin = {authorization:'Bearer admin', origin:'http://'+host, 'x-demo':'start'}
  assert.deepEqual(await call('/admin/demo'),[200,'site'])
  assert.deepEqual(await call(events),[401])
  assert.deepEqual(await call(events,{authorization:'Bearer user'}),[403])
  assert.match((await call(events,admin))[1],/^data: /)
  for (const [change,code] of [[{host:'other'},403],[{origin:'https://other'},403],
      [{'x-demo':''},403],[{authorization:'Bearer user'},403],[{},503]]) {
    assert.deepEqual(await call(run,{...admin,...change},'POST'),[code])
  }
  assert.deepEqual(await call(run+'other',admin,'POST'),[400])
  const reset = '/api/admin/demo/reset'
  const confirmed = {...admin,'x-demo':'reset','x-confirm-reset':'RESET'}
  for (const change of [{'x-confirm-reset':''},{'x-demo':'start'},{origin:'https://other'},{authorization:'Bearer user'}])
    assert.deepEqual(await call(reset,{...confirmed,...change},'POST'),[403])
  assert.deepEqual(actors,[])
  const first = call(reset,confirmed,'POST')
  await started.promise
  assert.deepEqual(await call(reset,confirmed,'POST'),[409])
  assert.deepEqual(await call(run,admin,'POST'),[409])
  finish.resolve(activityId)
  assert.deepEqual(await first,[200,'{"status":"done"}'])
  assert.deepEqual(actors,['actor'])
  assert.equal(reads,1)
  remaining = null
  assert.deepEqual(await call(reset,confirmed,'POST'),[200,'{"status":"stock_unknown"}'])
  assert.equal(reads,2)
  assert.equal(actors.length,2)
})
test('尖峰與持續情境分開核對首送、售罄和重送，副本採樣覆蓋前值', () => {
  for (const [mode,accounts,stock] of [['small',40,10],['peak',300,10],['steady',300,330]]) {
    const state = initial(mode)
    const timings = []
    const send = text => record(state,'@demo '+text,timings)
    send('prepare '+accounts+' '+stock+' 2')
    send('run')
    const issued = Math.min(accounts,stock)
    for (let i=0; i<accounts; i++) {
      send('claim '+(i<issued ? 'queued' : 'sold')+' 10 '+(100+i))
      if (i<issued && mode !== 'steady') for(let j=0;j<4;j++) send('replay 1')
    }
    send('node 0 0')
    send('node 0 4')
    send('node 1 6')
    assert.deepEqual(state.nodes,[4,6])
    send('final '+[issued,issued,stock-issued,stock-issued,issued,1].join(' '))
    assert.equal(passed(state),true)
    assert.equal(passed({...state,queued:issued+1}),false)
  }
})
