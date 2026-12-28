// @vitest-environment jsdom
import { mount, flushPromises } from '@vue/test-utils'
import { expect, test, vi } from 'vitest'
import Demo from './Demo.vue'
import { authenticated } from './session'
vi.mock('./session', () => ({ authenticated:vi.fn(), describeError:vi.fn() }))

vi.mock('echarts/core', () => ({ use:vi.fn(), init:()=>({ setOption:vi.fn(), dispose:vi.fn() }) }))
test('切換情境、啟動、鎖定與顯示核對失敗', async () => {
  let controller: ReadableStreamDefaultController<Uint8Array>
  const stream = new ReadableStream<Uint8Array>({start(c){ controller = c }})
  vi.mocked(authenticated).mockResolvedValueOnce(stream)
  const wrapper = mount(Demo)
  const send = async (snapshot:object) => {
    const bytes = new TextEncoder().encode('data: '+JSON.stringify({nodes:[],samples:[],...snapshot})+'\n\n')
    controller.enqueue(bytes.slice(0,4))
    controller.enqueue(bytes.slice(4))
    await flushPromises()
  }
  try {
    await send({mode:'warm',busy:true,phase:'準備帳號',accounts:300,progress:120})
    expect(wrapper.text()).toContain('120 / 300')
    expect(wrapper.get('.start').attributes('disabled')).toBeDefined()
    await send({mode:'warm',busy:false,readyToRun:true})
    await wrapper.findAll('button')[1].trigger('click')
    await wrapper.get('.start').trigger('click')
    expect(authenticated).toHaveBeenCalledWith(expect.objectContaining({url:'/admin/demo/run/peak',method:'POST'}))
    await send({mode:'peak',busy:true})
    expect(wrapper.get('.start').attributes('disabled')).toBeDefined()
    await send({mode:'peak',readyToRun:true,busy:false,issued:11,unique:10,stock:10,accounts:300,db:0,redis:0,drained:1})
    expect(wrapper.findAll('.fail')).toHaveLength(4)
    expect(wrapper.get('.start').attributes('disabled')).toBeUndefined()
  } finally {
    wrapper.unmount()
    controller!.close()
  }
})
