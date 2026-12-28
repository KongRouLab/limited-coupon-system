// @vitest-environment jsdom
import { mount, flushPromises } from '@vue/test-utils'
import { expect, test, vi } from 'vitest'
import AdminReset from './AdminReset.vue'
import { authenticated } from './session'
vi.mock('./session', () => ({ authenticated: vi.fn() }))

test('取消清除確認文字，精確確認後只送一次，待處理時不顯示成功', async () => {
  const wrapper = mount(AdminReset)
  await wrapper.get('button').trigger('click')
  await wrapper.get('input').setValue('RESET')
  await wrapper.get('.secondary').trigger('click')
  await wrapper.get('button').trigger('click')
  expect(wrapper.get('input').element.value).toBe('')
  await wrapper.get('input').setValue('reset')
  await wrapper.get('form').trigger('submit')
  expect(authenticated).not.toHaveBeenCalled()
  vi.mocked(authenticated).mockResolvedValueOnce({ status: 'pending' })
  await wrapper.get('input').setValue('RESET')
  const form = wrapper.get('form')
  await Promise.all([form.trigger('submit'), form.trigger('submit')])
  await flushPromises()
  expect(authenticated).toHaveBeenCalledTimes(1)
  expect(authenticated).toHaveBeenCalledWith(expect.objectContaining({
    url: '/admin/demo/reset', headers: { 'X-Demo': 'reset', 'X-Confirm-Reset': 'RESET' },
  }))
  expect(wrapper.text()).toContain('未刪除資料')
})

test('新活動已建立但庫存未確認時提示重新查詢，不重送重置', async () => {
  vi.mocked(authenticated).mockClear().mockResolvedValueOnce({ status: 'stock_unknown' })
  const wrapper = mount(AdminReset)
  await wrapper.get('button').trigger('click')
  await wrapper.get('input').setValue('RESET')
  await wrapper.get('form').trigger('submit')
  await flushPromises()
  expect(wrapper.text()).toContain('勿再次重置')
  expect(authenticated).toHaveBeenCalledTimes(1)
})
