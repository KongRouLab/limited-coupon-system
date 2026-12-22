// @vitest-environment jsdom
import { mount, flushPromises } from '@vue/test-utils'
import { expect, test, vi } from 'vitest'
import axios from 'axios'
import Home from './Home.vue'

vi.mock('axios', () => ({ default: { get: vi.fn() } }))

test('連線失敗後能重試', async () => {
  vi.mocked(axios.get).mockRejectedValueOnce(new Error()).mockResolvedValueOnce({ data: true })
  const wrapper = mount(Home)
  await flushPromises()
  expect(wrapper.text()).toContain('無法連線')
  await wrapper.get('button').trigger('click')
  await flushPromises()
  expect(wrapper.text()).toContain('服務已就緒')
})

test('未就緒時不顯示成功', async () => {
  vi.mocked(axios.get).mockResolvedValueOnce({ data: false })
  const wrapper = mount(Home)
  await flushPromises()
  expect(wrapper.text()).toContain('服務尚未就緒')
})
