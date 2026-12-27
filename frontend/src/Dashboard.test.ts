// @vitest-environment jsdom
import { flushPromises, mount } from '@vue/test-utils'
import { expect, test, vi } from 'vitest'
import Dashboard from './Dashboard.vue'

vi.mock('./session', async () => ({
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
