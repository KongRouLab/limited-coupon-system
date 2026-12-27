// @vitest-environment jsdom
import { flushPromises, mount } from '@vue/test-utils'
import { expect, test, vi } from 'vitest'
import CheckoutPanel from './CheckoutPanel.vue'
import { authenticated } from './session'

vi.mock('./session', () => ({
  authenticated: vi.fn(),
  activeAccount: () => 'account',
  describeError: () => '請重試',
}))

test('送出商品識別、預期單價、數量和券，顯示後端結帳金額', async () => {
  const product = { sku: 'tea', name: '紅茶', unitPriceTwd: 80 }
  const coupon = { id: 'coupon', title: '週末折抵', faceValueTwd: 100, status: 'UNUSED' }
  vi.mocked(authenticated)
    .mockResolvedValueOnce({ items: [product], hasNext: false })
    .mockResolvedValueOnce({ items: [coupon], hasNext: false })
    .mockResolvedValueOnce({ id: 'order', totalTwd: 12 })
    .mockResolvedValueOnce({ items: [], hasNext: false })
  const wrapper = mount(CheckoutPanel)
  await flushPromises()
  await wrapper.get('input').setValue('1')
  await wrapper.get('select').setValue('coupon')
  await wrapper.get('form').trigger('submit')
  await flushPromises()
  expect(vi.mocked(authenticated).mock.calls[2]?.[0].data).toEqual({
    items: [{ sku: 'tea', quantity: 1, expectedUnitPriceTwd: 80 }],
    couponId: 'coupon',
  })
  expect(wrapper.get('.success').text()).toContain('NT$ 12')
  wrapper.unmount()
})
