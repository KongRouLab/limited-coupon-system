// @vitest-environment jsdom
import { flushPromises, mount } from '@vue/test-utils'
import { expect, test, vi } from 'vitest'
import Dashboard from './Dashboard.vue'
import { authenticated, signedIn, signIn } from './session'

const replace = vi.hoisted(() => vi.fn())
vi.mock('vue-router', () => ({ useRouter: () => ({ replace }) }))

vi.mock('./session', async () => ({
  authenticated: vi.fn(),
  signedIn: (await import('vue')).ref(false),
  refreshSession: vi.fn().mockResolvedValue(false),
  signIn: vi.fn().mockRejectedValue(new Error()),
  describeError: () => '登入失敗',
}))

test('切換註冊模式時清除登入錯誤，返回登入時取消註冊密碼長度限制', async () => {
  const wrapper = mount(Dashboard, { global: { stubs: { RouterLink: true } } })
  await flushPromises()
  await wrapper.get('form').trigger('submit')
  await flushPromises()
  expect(wrapper.text()).toContain('登入失敗')

  const toggle = wrapper.get('.text-button')
  await toggle.trigger('click')
  expect(wrapper.text()).not.toContain('登入失敗')
  expect(wrapper.get('input[type=password]').attributes('minlength')).toBe('15')
  await toggle.trigger('click')
  expect(wrapper.get('input[type=password]').attributes('minlength')).toBeUndefined()
  wrapper.unmount()
})

test('管理員登入直接跳轉後台，沒有會員導覽或領券畫面', async () => {
  const wrapper = mount(Dashboard, { global: { stubs: { RouterLink: true, ActivityPanel: true } } })
  await flushPromises()
  vi.mocked(signIn).mockImplementationOnce(async () => { signedIn.value = true })
  vi.mocked(authenticated).mockResolvedValueOnce({ role: 'ADMIN' })
  await wrapper.get('form').trigger('submit')
  await flushPromises()
  expect(replace).toHaveBeenCalledWith('/admin')
  expect(wrapper.find('nav').exists()).toBe(false)
  expect(wrapper.find('activity-panel-stub').exists()).toBe(false)
  wrapper.unmount()
  signedIn.value = false
})

test('身分查詢失敗時不開放會員功能，重試確認會員才顯示', async () => {
  signedIn.value = true
  vi.mocked(authenticated).mockRejectedValueOnce(new Error()).mockResolvedValueOnce({ role: 'MEMBER' })
  const wrapper = mount(Dashboard, { global: { stubs: { RouterLink: true, ActivityPanel: true } } })
  await flushPromises()
  expect(wrapper.find('nav').exists()).toBe(false)
  await wrapper.get('.notice button').trigger('click')
  await flushPromises()
  expect(wrapper.get('nav').text()).toContain('我的優惠券')
  expect(wrapper.get('nav').text()).toContain('結帳')
  expect(wrapper.find('activity-panel-stub').exists()).toBe(true)
  wrapper.unmount()
  signedIn.value = false
})
